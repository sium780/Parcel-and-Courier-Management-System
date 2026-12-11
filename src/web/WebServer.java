package web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import main.AppController;
import model.branch.Branch;
import model.parcel.Parcel;
import model.parcel.ParcelCategory;
import model.parcel.ParcelStatus;
import model.parcel.TrackingRecord;
import model.payment.Payment;
import model.user.Customer;
import model.user.DeliveryAgent;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class WebServer {
    private final AppController app;
    private final int port;

    public WebServer(AppController app, int port) {
        this.app = app;
        this.port = port;
    }

    public void start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
            server.createContext("/", this::handle);
            server.setExecutor(null);
            server.start();
            System.out.println("Courier web application started on port " + port);
        } catch (IOException exception) {
            throw new RuntimeException(exception);
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        try {
            if (path.equals("/") || path.equals("/index.html")) {
                serveIndex(exchange);
            } else if (path.equals("/api/login") && exchange.getRequestMethod().equalsIgnoreCase("POST")) {
                login(exchange);
            } else if (path.equals("/api/register") && exchange.getRequestMethod().equalsIgnoreCase("POST")) {
                register(exchange);
            } else if (path.equals("/api/branches") && exchange.getRequestMethod().equalsIgnoreCase("GET")) {
                branches(exchange);
            } else if (path.equals("/api/book") && exchange.getRequestMethod().equalsIgnoreCase("POST")) {
                book(exchange);
            } else if (path.equals("/api/parcels") && exchange.getRequestMethod().equalsIgnoreCase("GET")) {
                parcels(exchange);
            } else if (path.equals("/api/tracking") && exchange.getRequestMethod().equalsIgnoreCase("GET")) {
                tracking(exchange);
            } else if (path.equals("/api/cancel") && exchange.getRequestMethod().equalsIgnoreCase("POST")) {
                cancel(exchange);
            } else if (path.equals("/api/assign") && exchange.getRequestMethod().equalsIgnoreCase("POST")) {
                assign(exchange);
            } else if (path.equals("/api/status") && exchange.getRequestMethod().equalsIgnoreCase("POST")) {
                status(exchange);
            } else if (path.equals("/api/agents") && exchange.getRequestMethod().equalsIgnoreCase("GET")) {
                agents(exchange);
            } else if (path.equals("/api/agent-register") && exchange.getRequestMethod().equalsIgnoreCase("POST")) {
                registerAgent(exchange);
            } else if (path.equals("/api/branch-register") && exchange.getRequestMethod().equalsIgnoreCase("POST")) {
                registerBranch(exchange);
            } else if (path.equals("/api/report") && exchange.getRequestMethod().equalsIgnoreCase("GET")) {
                report(exchange);
            } else if (path.equals("/api/save") && exchange.getRequestMethod().equalsIgnoreCase("POST")) {
                app.saveData(); sendJson(exchange, 200, "{\"ok\":true}");
            } else {
                sendText(exchange, 404, "Not found");
            }
        } catch (Exception exception) {
            sendJson(exchange, 400, "{\"ok\":false,\"error\":" + quote(exception.getMessage()) + "}");
        }
    }

    private void serveIndex(HttpExchange exchange) throws IOException {
        Path file = Path.of("src/web/index.html");
        if (!Files.exists(file)) file = Path.of("index.html");
        if (Files.exists(file)) {
            byte[] bytes = Files.readAllBytes(file);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) { out.write(bytes); }
        } else {
            sendText(exchange, 404, "index.html not found");
        }
    }

    private void login(HttpExchange exchange) throws Exception {
        Map<String, String> form = form(exchange);
        String role = form.getOrDefault("role", "CUSTOMER");
        if (role.equalsIgnoreCase("ADMIN")) {
            if (app.getUserService().loginAdmin(app.getAdmin(), form.get("username"), form.get("password"))) {
                sendJson(exchange, 200, "{\"ok\":true,\"role\":\"ADMIN\",\"name\":\"Administrator\"}");
            } else throw new Exception("Invalid administrator credentials.");
        } else if (role.equalsIgnoreCase("AGENT")) {
            DeliveryAgent agent = app.getUserService().loginAgent(form.get("username"), form.get("password"));
            sendJson(exchange, 200, "{\"ok\":true,\"role\":\"AGENT\",\"id\":" + quote(agent.getId()) + ",\"name\":" + quote(agent.getName()) + "}");
        } else {
            Customer customer = app.getUserService().loginCustomer(form.get("username"), form.get("password"));
            sendJson(exchange, 200, "{\"ok\":true,\"role\":\"CUSTOMER\",\"id\":" + quote(customer.getId()) + ",\"name\":" + quote(customer.getName()) + "}");
        }
    }

    private void register(HttpExchange exchange) throws Exception {
        Map<String, String> f = form(exchange);
        Customer c = app.getUserService().registerCustomer(f.get("name"), f.get("phone"), f.get("email"), f.get("username"), f.get("password"), f.get("address"));
        app.saveData(); sendJson(exchange, 200, "{\"ok\":true,\"id\":" + quote(c.getId()) + "}");
    }

    private void branches(HttpExchange exchange) throws IOException {
        StringBuilder json = new StringBuilder("["); boolean first = true;
        for (Branch branch : app.getBranchService().getAllBranches()) {
            if (!branch.isActive()) continue;
            if (!first) json.append(','); first = false;
            json.append('{').append("\"id\":").append(quote(branch.getId())).append(",\"name\":").append(quote(branch.getName())).append(",\"city\":").append(quote(branch.getCity())).append('}');
        }
        sendJson(exchange, 200, json.append(']').toString());
    }

    private void book(HttpExchange exchange) throws Exception {
        Map<String, String> f = form(exchange);
        Parcel parcel = app.getParcelService().createParcel(f.get("senderId"), f.get("receiverName"), f.get("receiverPhone"), f.get("receiverAddress"), Double.parseDouble(f.get("weight")), Integer.parseInt(f.get("zone")), f.get("originBranchId"), f.get("destinationBranchId"), f.get("category").equalsIgnoreCase("EXPRESS") ? ParcelCategory.EXPRESS : ParcelCategory.STANDARD);
        Payment payment = app.getPaymentService().createPayment(parcel.getTrackingId(), f.get("payment"));
        if (f.get("payment").equalsIgnoreCase("PREPAID")) app.getPaymentService().processPrepaidPayment(parcel.getTrackingId());
        app.saveData(); sendJson(exchange, 200, "{\"ok\":true,\"trackingId\":" + quote(parcel.getTrackingId()) + ",\"charge\":" + parcel.calculateCharge() + ",\"receipt\":" + quote(payment.getReceiptNumber()) + "}");
    }

    private void parcels(HttpExchange exchange) throws IOException {
        List<Parcel> parcels;
        Map<String, String> q = query(exchange);
        if (q.containsKey("senderId") && !q.get("senderId").isBlank()) parcels = app.getParcelService().getCustomerParcels(q.get("senderId"));
        else if (q.containsKey("agentId") && !q.get("agentId").isBlank()) parcels = app.getDeliveryService().getAssignedParcels(q.get("agentId"));
        else parcels = app.getParcelManager().getParcels();
        StringBuilder json = new StringBuilder("["); boolean first = true;
        for (Parcel p : parcels) {
            if (!first) json.append(','); first = false;
            json.append('{').append("\"trackingId\":").append(quote(p.getTrackingId())).append(",\"senderId\":").append(quote(p.getSenderId())).append(",\"receiverName\":").append(quote(p.getReceiverName())).append(",\"status\":").append(quote(p.getStatus().name())).append(",\"category\":").append(quote(p.getCategory().name())).append(",\"weight\":").append(p.getWeight()).append(",\"zone\":").append(p.getZone()).append(",\"charge\":").append(p.calculateCharge()).append(",\"agentId\":").append(quote(p.getAgentId())).append('}');
        }
        sendJson(exchange, 200, json.append(']').toString());
    }

    private void tracking(HttpExchange exchange) throws Exception {
        Map<String, String> q = query(exchange);
        Parcel p = app.getParcelService().getParcelByTrackingId(q.get("trackingId"));
        StringBuilder json = new StringBuilder("{\"trackingId\":").append(quote(p.getTrackingId())).append(",\"status\":").append(quote(p.getStatus().name())).append(",\"history\":[");
        boolean first = true;
        for (TrackingRecord r : p.getTrackingHistory()) {
            if (!first) json.append(','); first=false;
            json.append('{').append("\"oldStatus\":").append(quote(r.getOldStatus()==null?"":r.getOldStatus().name())).append(",\"newStatus\":").append(quote(r.getNewStatus().name())).append(",\"dateTime\":").append(quote(r.getDateTime().toString())).append(",\"comment\":").append(quote(r.getComment())).append('}');
        }
        json.append(']');
        try { json.append(",\"receipt\":").append(quote(app.getPaymentService().generateReceipt(p.getTrackingId()))); } catch (Exception ignored) {}
        sendJson(exchange, 200, json.append('}').toString());
    }

    private void cancel(HttpExchange exchange) throws Exception {
        Map<String, String> f=form(exchange); app.getParcelService().cancelParcel(f.get("trackingId"), f.get("senderId")); app.getPaymentService().cancelPayment(f.get("trackingId")); app.saveData(); sendJson(exchange,200,"{\"ok\":true}");
    }

    private void assign(HttpExchange exchange) throws Exception {
        Map<String,String> f=form(exchange); app.getDeliveryService().assignParcel(f.get("trackingId"), f.get("agentId")); app.saveData(); sendJson(exchange,200,"{\"ok\":true}");
    }

    private void status(HttpExchange exchange) throws Exception {
        Map<String,String> f=form(exchange); DeliveryAgent agent=app.getUserManager().findAgentById(f.get("agentId")); app.getDeliveryService().updateParcelStatus(f.get("trackingId"), ParcelStatus.valueOf(f.get("status")), agent.getId(), agent.getBranchId(), f.getOrDefault("comment", "")); app.saveData(); sendJson(exchange,200,"{\"ok\":true}");
    }

    private void agents(HttpExchange exchange) throws IOException {
        StringBuilder json=new StringBuilder("["); boolean first=true; for(DeliveryAgent a:app.getUserManager().getAgents()){if(!a.isActive())continue;if(!first)json.append(',');first=false;json.append('{').append("\"id\":").append(quote(a.getId())).append(",\"name\":").append(quote(a.getName())).append(",\"branchId\":").append(quote(a.getBranchId())).append('}');}sendJson(exchange,200,json.append(']').toString());
    }

    private void registerAgent(HttpExchange exchange) throws Exception {Map<String,String> f=form(exchange);DeliveryAgent a=app.getUserService().registerAgent(f.get("name"),f.get("phone"),f.get("email"),f.get("username"),f.get("password"),f.get("branchId"));app.saveData();sendJson(exchange,200,"{\"ok\":true,\"id\":"+quote(a.getId())+"}");}
    private void registerBranch(HttpExchange exchange) throws Exception {Map<String,String> f=form(exchange);Branch b=app.getBranchService().registerBranch(f.get("name"),f.get("address"),f.get("city"),f.get("phone"));app.saveData();sendJson(exchange,200,"{\"ok\":true,\"id\":"+quote(b.getId())+"}");}

    private void report(HttpExchange exchange) throws IOException {
        String json="{\"total\":"+app.getReportManager().getTotalParcelCount()+",\"delivered\":"+app.getReportManager().getDeliveredParcelCount()+",\"pending\":"+app.getReportManager().getPendingParcelCount()+",\"cancelled\":"+app.getReportManager().getCancelledParcelCount()+",\"revenue\":"+app.getReportManager().getTotalRevenue()+"}";
        sendJson(exchange,200,json);
    }

    private Map<String,String> form(HttpExchange exchange) throws IOException {return parseBody(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));}
    private Map<String,String> query(HttpExchange exchange) {Map<String,String> result=new HashMap<>();String raw=exchange.getRequestURI().getRawQuery();if(raw==null)return result;try{for(String pair:raw.split("&")){String[] item=pair.split("=",2);if(item.length==2)result.put(URLDecoder.decode(item[0],StandardCharsets.UTF_8),URLDecoder.decode(item[1],StandardCharsets.UTF_8));}}catch(Exception ignored){}return result;}
    private Map<String,String> parseBody(String body){Map<String,String> result=new HashMap<>();if(body==null||body.isBlank())return result;for(String pair:body.split("&")){String[] item=pair.split("=",2);if(item.length==2)try{result.put(URLDecoder.decode(item[0],StandardCharsets.UTF_8),URLDecoder.decode(item[1],StandardCharsets.UTF_8));}catch(Exception ignored){}}return result;}

    private void sendJson(HttpExchange exchange,int status,String json) throws IOException {exchange.getResponseHeaders().set("Content-Type","application/json; charset=UTF-8");byte[] bytes=json.getBytes(StandardCharsets.UTF_8);exchange.sendResponseHeaders(status,bytes.length);try(OutputStream out=exchange.getResponseBody()){out.write(bytes);}}
    private void sendText(HttpExchange exchange,int status,String text) throws IOException {byte[] bytes=text.getBytes(StandardCharsets.UTF_8);exchange.sendResponseHeaders(status,bytes.length);try(OutputStream out=exchange.getResponseBody()){out.write(bytes);}}
    private String quote(String value){if(value==null)return "null";return '"'+value.replace("\\","\\\\").replace("\"","\\\"").replace("\n","\\n").replace("\r","\\r")+'"';}
}
