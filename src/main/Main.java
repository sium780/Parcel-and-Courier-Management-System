package main;

public class Main {
    public static void main(String[] args) {
        boolean webMode = args.length > 0 && args[0].equalsIgnoreCase("web");
        if (!webMode) {
            String port = System.getenv("PORT");
            webMode = port != null && !port.isBlank();
        }
        if (webMode) {
            int port = 8080;
            String configured = System.getenv("PORT");
            if (args.length > 0) {
                try { port = Integer.parseInt(args[0]); } catch (Exception ignored) {}
            }
            if (configured != null) {
                try { port = Integer.parseInt(configured); } catch (Exception ignored) {}
            }
            new AppController().startWeb(port);
        } else {
            new AppController().startGui();
        }
    }
}
