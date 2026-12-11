package main;

import exception.*;
import model.branch.Branch;
import model.parcel.*;
import model.payment.Payment;
import model.user.*;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class GuiFrame extends JFrame {
    private final AppController app;
    private final CardLayout cards = new CardLayout();
    private final JPanel root = new JPanel(cards);

    public GuiFrame(AppController app) {
        super("Courier & Parcel Tracking Management System");
        this.app = app;
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setSize(1100, 700);
        setLocationRelativeTo(null);
        setContentPane(root);
        root.add(loginPanel(), "LOGIN");
        addWindowListener(new java.awt.event.WindowAdapter() {
            public void windowClosing(java.awt.event.WindowEvent event) {
                app.getDataLoader().saveAll(app.getUserManager(), app.getBranchManager(), app.getParcelManager(), app.getPaymentService());
                dispose(); System.exit(0);
            }
        });
    }

    private JPanel loginPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(new Color(244, 247, 251));
        JPanel card = new JPanel(new GridBagLayout());
        card.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(210,218,230)), BorderFactory.createEmptyBorder(28,38,28,38)));
        card.setBackground(Color.WHITE);
        GridBagConstraints c = new GridBagConstraints(); c.insets=new Insets(8,8,8,8); c.fill=GridBagConstraints.HORIZONTAL;
        JLabel title=new JLabel("Courier Tracking System",SwingConstants.CENTER);title.setFont(title.getFont().deriveFont(Font.BOLD,22f));
        c.gridx=0;c.gridy=0;c.gridwidth=2;card.add(title,c);c.gridwidth=1;
        c.gridy=1;c.gridx=0;card.add(new JLabel("Role"),c);JComboBox<String> role=new JComboBox<>(new String[]{"Customer","Administrator","Delivery Agent"});c.gridx=1;card.add(role,c);
        c.gridy=2;c.gridx=0;card.add(new JLabel("Username"),c);JTextField user=new JTextField(18);c.gridx=1;card.add(user,c);
        c.gridy=3;c.gridx=0;card.add(new JLabel("Password"),c);JPasswordField pass=new JPasswordField(18);c.gridx=1;card.add(pass,c);
        JButton login=new JButton("Sign In");login.setBackground(new Color(37,99,235));login.setForeground(Color.WHITE);c.gridy=4;c.gridx=0;c.gridwidth=2;card.add(login,c);
        JButton register=new JButton("Create Customer Account");c.gridy=5;card.add(register,c);
        register.addActionListener(e->showRegistration());
        login.addActionListener(e->{try{String u=user.getText().trim(),p=new String(pass.getPassword()).trim();if(role.getSelectedIndex()==0)showCustomer(app.getUserService().loginCustomer(u,p));else if(role.getSelectedIndex()==1){if(!app.getUserService().loginAdmin(app.getAdmin(),u,p))throw new RecordNotFoundException("Invalid administrator credentials.");showAdmin();}else showAgent(app.getUserService().loginAgent(u,p));}catch(Exception ex){showError(ex.getMessage());}});
        panel.add(card);return panel;
    }

    private void showRegistration(){
        JPanel f=new JPanel(new GridLayout(0,2,8,8));JTextField n=new JTextField(),ph=new JTextField(),em=new JTextField(),u=new JTextField(),a=new JTextField();JPasswordField pw=new JPasswordField();
        f.add(new JLabel("Name:"));f.add(n);f.add(new JLabel("Phone:"));f.add(ph);f.add(new JLabel("Email:"));f.add(em);f.add(new JLabel("Username:"));f.add(u);f.add(new JLabel("Password:"));f.add(pw);f.add(new JLabel("Address:"));f.add(a);
        if(JOptionPane.showConfirmDialog(this,f,"Register Customer",JOptionPane.OK_CANCEL_OPTION)==JOptionPane.OK_OPTION)try{Customer c=app.getUserService().registerCustomer(n.getText(),ph.getText(),em.getText(),u.getText(),new String(pw.getPassword()),a.getText());showInfo("Account created. Customer ID: "+c.getId());}catch(Exception ex){showError(ex.getMessage());}
    }

    private void showCustomer(Customer customer){
        JPanel panel=new JPanel(new BorderLayout(10,10));panel.setBorder(BorderFactory.createEmptyBorder(12,12,12,12));JLabel header=new JLabel("Customer Dashboard — "+customer.getName());header.setFont(header.getFont().deriveFont(Font.BOLD,18f));
        String[] cols={"Tracking ID","Receiver","Status","Category","Weight","Zone","Charge","Agent"};DefaultTableModel model=new DefaultTableModel(cols,0){public boolean isCellEditable(int r,int c){return false;}};JTable table=new JTable(model);table.setRowHeight(24);
        Runnable refresh=()->{model.setRowCount(0);for(Parcel p:app.getParcelService().getCustomerParcels(customer.getId()))model.addRow(new Object[]{p.getTrackingId(),p.getReceiverName(),p.getStatus(),p.getCategory(),p.getWeight(),p.getZone(),String.format("%.2f",p.calculateCharge()),p.getAgentId().isEmpty()?"Not assigned":p.getAgentId()});};refresh.run();
        JPanel actions=new JPanel(new FlowLayout(FlowLayout.LEFT));JButton book=new JButton("Book Parcel"),track=new JButton("Track / Receipt"),cancel=new JButton("Cancel Parcel"),profile=new JButton("Update Profile"),logout=new JButton("Logout");actions.add(book);actions.add(track);actions.add(cancel);actions.add(profile);actions.add(logout);
        book.addActionListener(e->showBookDialog(customer,refresh));track.addActionListener(e->showTrackingDialog(table));
        cancel.addActionListener(e->{String id=selectedTrackingId(table);if(id==null)return;try{app.getParcelService().cancelParcel(id,customer.getId());app.getPaymentService().cancelPayment(id);refresh.run();showInfo("Parcel cancelled.");}catch(Exception ex){showError(ex.getMessage());}});
        profile.addActionListener(e->showCustomerProfile(customer));logout.addActionListener(e->cards.show(root,"LOGIN"));
        panel.add(header,BorderLayout.NORTH);panel.add(new JScrollPane(table),BorderLayout.CENTER);panel.add(actions,BorderLayout.SOUTH);root.add(panel,"CUSTOMER");cards.show(root,"CUSTOMER");
    }

    private void showBookDialog(Customer customer,Runnable refresh){
        JPanel f=new JPanel(new GridLayout(0,2,8,8));JTextField receiver=new JTextField(),phone=new JTextField(),address=new JTextField(),weight=new JTextField();JComboBox<Integer> zone=new JComboBox<>(new Integer[]{1,2,3,4,5});JComboBox<Branch> origin=new JComboBox<>(activeBranches()),destination=new JComboBox<>(activeBranches());JComboBox<String> category=new JComboBox<>(new String[]{"STANDARD","EXPRESS"}),payment=new JComboBox<>(new String[]{"PREPAID","COD"});
        f.add(new JLabel("Receiver name:"));f.add(receiver);f.add(new JLabel("Receiver phone:"));f.add(phone);f.add(new JLabel("Receiver address:"));f.add(address);f.add(new JLabel("Weight (kg):"));f.add(weight);f.add(new JLabel("Zone:"));f.add(zone);f.add(new JLabel("Origin branch:"));f.add(origin);f.add(new JLabel("Destination branch:"));f.add(destination);f.add(new JLabel("Category:"));f.add(category);f.add(new JLabel("Payment:"));f.add(payment);
        if(JOptionPane.showConfirmDialog(this,f,"Book Parcel",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
        try{Parcel p=app.getParcelService().createParcel(customer.getId(),receiver.getText(),phone.getText(),address.getText(),Double.parseDouble(weight.getText()),(Integer)zone.getSelectedItem(),((Branch)origin.getSelectedItem()).getId(),((Branch)destination.getSelectedItem()).getId(),"EXPRESS".equals(category.getSelectedItem())?ParcelCategory.EXPRESS:ParcelCategory.STANDARD);Payment pay=app.getPaymentService().createPayment(p.getTrackingId(),(String)payment.getSelectedItem());if("PREPAID".equals(payment.getSelectedItem()))app.getPaymentService().processPrepaidPayment(p.getTrackingId());refresh.run();showInfo("Parcel booked!\nTracking ID: "+p.getTrackingId()+"\nCharge: "+String.format("%.2f",p.calculateCharge())+"\nReceipt: "+pay.getReceiptNumber());}catch(Exception ex){showError(ex.getMessage());}
    }

    private void showCustomerProfile(Customer customer){JPanel f=new JPanel(new GridLayout(0,2,8,8));JTextField n=new JTextField(customer.getName()),ph=new JTextField(customer.getPhone()),em=new JTextField(customer.getEmail()),a=new JTextField(customer.getAddress());f.add(new JLabel("Name:"));f.add(n);f.add(new JLabel("Phone:"));f.add(ph);f.add(new JLabel("Email:"));f.add(em);f.add(new JLabel("Address:"));f.add(a);if(JOptionPane.showConfirmDialog(this,f,"Update Profile",JOptionPane.OK_CANCEL_OPTION)==JOptionPane.OK_OPTION)try{app.getUserService().updateCustomerProfile(customer,n.getText(),ph.getText(),em.getText(),a.getText());showInfo("Profile updated.");}catch(Exception ex){showError(ex.getMessage());}}

    private void showTrackingDialog(JTable table){String id=selectedTrackingId(table);if(id==null)return;try{Parcel p=app.getParcelService().getParcelByTrackingId(id);StringBuilder s=new StringBuilder("Tracking ID: "+id+"\nStatus: "+p.getStatus()+"\n\nHistory:\n");DateTimeFormatter fmt=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");for(TrackingRecord r:p.getTrackingHistory())s.append(r.getDateTime().format(fmt)).append(" | ").append(r.getOldStatus()).append(" -> ").append(r.getNewStatus()).append(" | ").append(r.getComment()).append("\n");try{s.append("\n").append(app.getPaymentService().generateReceipt(id));}catch(Exception ignored){}JTextArea area=new JTextArea(s.toString(),18,55);area.setEditable(false);JOptionPane.showMessageDialog(this,new JScrollPane(area),"Parcel Details",JOptionPane.INFORMATION_MESSAGE);}catch(Exception ex){showError(ex.getMessage());}}

    private void showAdmin(){JTabbedPane tabs=new JTabbedPane();tabs.addTab("Branches",adminBranchesPanel());tabs.addTab("Agents",adminAgentsPanel());tabs.addTab("Parcels",adminParcelsPanel());tabs.addTab("Reports",adminReportsPanel());JPanel panel=new JPanel(new BorderLayout());JLabel h=new JLabel("  Administrator Dashboard");h.setFont(h.getFont().deriveFont(Font.BOLD,18f));JButton logout=new JButton("Logout");logout.addActionListener(e->cards.show(root,"LOGIN"));JPanel top=new JPanel(new BorderLayout());top.add(h,BorderLayout.WEST);top.add(logout,BorderLayout.EAST);panel.add(top,BorderLayout.NORTH);panel.add(tabs,BorderLayout.CENTER);root.add(panel,"ADMIN");cards.show(root,"ADMIN");}

    private JPanel adminBranchesPanel(){JPanel p=new JPanel(new BorderLayout(8,8));String[] c={"ID","Name","Address","City","Phone","Active"};DefaultTableModel m=new DefaultTableModel(c,0){public boolean isCellEditable(int r,int c){return false;}};JTable t=new JTable(m);t.setRowHeight(22);Runnable refresh=()->{m.setRowCount(0);for(Branch b:app.getBranchService().getAllBranches())m.addRow(new Object[]{b.getId(),b.getName(),b.getAddress(),b.getCity(),b.getPhone(),b.isActive()});};refresh.run();JButton add=new JButton("Add Branch"),toggle=new JButton("Activate / Deactivate");add.addActionListener(e->{JPanel f=new JPanel(new GridLayout(0,2,6,6));JTextField n=new JTextField(),a=new JTextField(),c1=new JTextField(),ph=new JTextField();f.add(new JLabel("Name:"));f.add(n);f.add(new JLabel("Address:"));f.add(a);f.add(new JLabel("City:"));f.add(c1);f.add(new JLabel("Phone:"));f.add(ph);if(JOptionPane.showConfirmDialog(this,f,"Add Branch",JOptionPane.OK_CANCEL_OPTION)==JOptionPane.OK_OPTION)try{app.getBranchService().registerBranch(n.getText(),a.getText(),c1.getText(),ph.getText());refresh.run();}catch(Exception ex){showError(ex.getMessage());}});toggle.addActionListener(e->{int r=t.getSelectedRow();if(r<0){showError("Select a branch first.");return;}Branch b=app.getBranchManager().findById((String)m.getValueAt(r,0));try{app.getBranchService().setActive(b.getId(),!b.isActive());refresh.run();}catch(Exception ex){showError(ex.getMessage());}});JPanel actions=new JPanel();actions.add(add);actions.add(toggle);p.add(new JScrollPane(t),BorderLayout.CENTER);p.add(actions,BorderLayout.SOUTH);return p;}

    private JPanel adminAgentsPanel(){JPanel p=new JPanel(new BorderLayout(8,8));String[] c={"ID","Name","Username","Branch","Active"};DefaultTableModel m=new DefaultTableModel(c,0){public boolean isCellEditable(int r,int x){return false;}};JTable t=new JTable(m);t.setRowHeight(22);Runnable refresh=()->{m.setRowCount(0);for(DeliveryAgent a:app.getUserManager().getAgents())m.addRow(new Object[]{a.getId(),a.getName(),a.getUsername(),a.getBranchId(),a.isActive()});};refresh.run();JButton add=new JButton("Register Agent"),remove=new JButton("Deactivate Agent");add.addActionListener(e->{JPanel f=new JPanel(new GridLayout(0,2,6,6));JTextField n=new JTextField(),ph=new JTextField(),em=new JTextField(),u=new JTextField();JPasswordField pw=new JPasswordField();JComboBox<Branch> b=new JComboBox<>(activeBranches());f.add(new JLabel("Name:"));f.add(n);f.add(new JLabel("Phone:"));f.add(ph);f.add(new JLabel("Email:"));f.add(em);f.add(new JLabel("Username:"));f.add(u);f.add(new JLabel("Password:"));f.add(pw);f.add(new JLabel("Branch:"));f.add(b);if(JOptionPane.showConfirmDialog(this,f,"Register Agent",JOptionPane.OK_CANCEL_OPTION)==JOptionPane.OK_OPTION)try{app.getUserService().registerAgent(n.getText(),ph.getText(),em.getText(),u.getText(),new String(pw.getPassword()),((Branch)b.getSelectedItem()).getId());refresh.run();}catch(Exception ex){showError(ex.getMessage());}});remove.addActionListener(e->{int r=t.getSelectedRow();if(r<0){showError("Select an agent first.");return;}try{app.getUserService().removeAgent((String)m.getValueAt(r,0));refresh.run();}catch(Exception ex){showError(ex.getMessage());}});JPanel actions=new JPanel();actions.add(add);actions.add(remove);p.add(new JScrollPane(t),BorderLayout.CENTER);p.add(actions,BorderLayout.SOUTH);return p;}

    private JPanel adminParcelsPanel(){JPanel p=new JPanel(new BorderLayout(8,8));String[] c={"Tracking ID","Sender","Receiver","Status","Category","Zone","Agent"};DefaultTableModel m=new DefaultTableModel(c,0){public boolean isCellEditable(int r,int x){return false;}};JTable t=new JTable(m);t.setRowHeight(22);Runnable refresh=()->{m.setRowCount(0);for(Parcel x:app.getParcelManager().getParcels())m.addRow(new Object[]{x.getTrackingId(),x.getSenderId(),x.getReceiverName(),x.getStatus(),x.getCategory(),x.getZone(),x.getAgentId().isEmpty()?"Unassigned":x.getAgentId()});};refresh.run();JButton assign=new JButton("Assign / Reassign Agent"),track=new JButton("View History");assign.addActionListener(e->{int r=t.getSelectedRow();if(r<0){showError("Select a parcel first.");return;}JComboBox<DeliveryAgent> a=new JComboBox<>(app.getUserManager().getAgents().stream().filter(DeliveryAgent::isActive).toArray(DeliveryAgent[]::new));if(a.getItemCount()==0){showError("No active agents available.");return;}if(JOptionPane.showConfirmDialog(this,a,"Select Agent",JOptionPane.OK_CANCEL_OPTION)==JOptionPane.OK_OPTION)try{app.getDeliveryService().assignParcel((String)m.getValueAt(r,0),((DeliveryAgent)a.getSelectedItem()).getId());refresh.run();}catch(Exception ex){showError(ex.getMessage());}});track.addActionListener(e->showTrackingDialog(t));JPanel actions=new JPanel();actions.add(assign);actions.add(track);p.add(new JScrollPane(t),BorderLayout.CENTER);p.add(actions,BorderLayout.SOUTH);return p;}

    private JPanel adminReportsPanel(){JPanel p=new JPanel(new BorderLayout(8,8));JTextArea report=new JTextArea();report.setEditable(false);report.setFont(new Font(Font.MONOSPACED,Font.PLAIN,14));Runnable refresh=()->{StringBuilder s=new StringBuilder("Parcel Report\n----------------\n");s.append("Total parcels: ").append(app.getReportManager().getTotalParcelCount()).append("\nDelivered: ").append(app.getReportManager().getDeliveredParcelCount()).append("\nPending: ").append(app.getReportManager().getPendingParcelCount()).append("\nCancelled: ").append(app.getReportManager().getCancelledParcelCount()).append("\nRevenue total: ").append(String.format("%.2f",app.getReportManager().getTotalRevenue())).append("\nPrepaid revenue: ").append(String.format("%.2f",app.getReportManager().getRevenueByMethod("PREPAID"))).append("\nCOD revenue: ").append(String.format("%.2f",app.getReportManager().getRevenueByMethod("CASH_ON_DELIVERY"))).append("\n\n");for(ParcelStatus st:ParcelStatus.values())s.append(st).append(": ").append(app.getParcelManager().countByStatus(st)).append("\n");report.setText(s.toString());};refresh.run();JButton b=new JButton("Refresh");b.addActionListener(e->refresh.run());p.add(new JScrollPane(report),BorderLayout.CENTER);p.add(b,BorderLayout.SOUTH);return p;}

    private void showAgent(DeliveryAgent agent){JPanel p=new JPanel(new BorderLayout(8,8));p.setBorder(BorderFactory.createEmptyBorder(12,12,12,12));JLabel h=new JLabel("Delivery Agent Dashboard — "+agent.getName());h.setFont(h.getFont().deriveFont(Font.BOLD,18f));String[] c={"Tracking ID","Receiver","Status","Zone","Destination","Branch"};DefaultTableModel m=new DefaultTableModel(c,0){public boolean isCellEditable(int r,int x){return false;}};JTable t=new JTable(m);t.setRowHeight(24);Runnable refresh=()->{m.setRowCount(0);for(Parcel x:app.getDeliveryService().getAssignedParcels(agent.getId()))m.addRow(new Object[]{x.getTrackingId(),x.getReceiverName(),x.getStatus(),x.getZone(),x.getDestinationBranchId(),x.getCurrentBranchId()});};refresh.run();JComboBox<ParcelStatus> status=new JComboBox<>();JTextField comment=new JTextField();JButton update=new JButton("Update Status"),logout=new JButton("Logout");t.getSelectionModel().addListSelectionListener(e->{int r=t.getSelectedRow();if(r<0)return;try{Parcel x=app.getParcelService().getParcelByTrackingId((String)m.getValueAt(r,0));status.removeAllItems();for(ParcelStatus s:ParcelStatus.values())if(app.getTrackingService().isValidTransition(x.getStatus(),s))status.addItem(s);}catch(Exception ignored){}});update.addActionListener(e->{int r=t.getSelectedRow();if(r<0||status.getSelectedItem()==null){showError("Select a parcel and a valid status.");return;}try{app.getDeliveryService().updateParcelStatus((String)m.getValueAt(r,0),(ParcelStatus)status.getSelectedItem(),agent.getId(),agent.getBranchId(),comment.getText());refresh.run();comment.setText("");showInfo("Status updated.");}catch(Exception ex){showError(ex.getMessage());}});logout.addActionListener(e->cards.show(root,"LOGIN"));JPanel controls=new JPanel(new FlowLayout(FlowLayout.LEFT));controls.add(new JLabel("Next status:"));controls.add(status);controls.add(new JLabel("Comment:"));controls.add(comment);comment.setColumns(24);controls.add(update);controls.add(logout);p.add(h,BorderLayout.NORTH);p.add(new JScrollPane(t),BorderLayout.CENTER);p.add(controls,BorderLayout.SOUTH);root.add(p,"AGENT");cards.show(root,"AGENT");}

    private Branch[] activeBranches(){List<Branch> all=app.getBranchService().getAllBranches();return all.stream().filter(Branch::isActive).toArray(Branch[]::new);} 
    private String selectedTrackingId(JTable t){int r=t.getSelectedRow();if(r<0){showError("Select a parcel first.");return null;}return String.valueOf(t.getValueAt(r,0));}
    private void showError(String m){JOptionPane.showMessageDialog(this,m,"Error",JOptionPane.ERROR_MESSAGE);}private void showInfo(String m){JOptionPane.showMessageDialog(this,m,"Information",JOptionPane.INFORMATION_MESSAGE);}
}
