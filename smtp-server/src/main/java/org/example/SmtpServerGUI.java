package org.example;

import javax.swing.*;
import javax.swing.text.*;
import java.awt.*;
import java.io.*;
import java.net.*;
import java.rmi.registry.LocateRegistry;
import java.text.SimpleDateFormat;
import java.util.*;

public class SmtpServerGUI extends JFrame {

    private static final int PORT = 25;

    JTextPane logArea;
    Style styleClient, styleServer, styleInfo, styleError;

    private JButton startButton, stopButton;
    private JLabel statusLabel, clientCountLabel;
    private ServerSocket serverSocket;
    private Thread serverThread;
    private boolean running = false;
    private int clientCount = 0;
    private StyledDocument doc;
    private PrintWriter jsonWriter;

    private void initJsonLogger() {
        try {
            File dir = new File("logs");
            if (!dir.exists()) dir.mkdirs();
            jsonWriter = new PrintWriter(new FileWriter(new File(dir, "smtp_log.json"), true), true);
            writeJson("INFO","0.0.0.0","","=== Nouvelle session SMTP démarrée ===");
        } catch (Exception e) { System.err.println("Erreur log : " + e.getMessage()); }
    }

    void writeJson(String level, String ip, String user, String msg) {
        if (jsonWriter == null) return;
        String ts = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
        msg  = msg.replace("\"","'").replace("\n","").replace("\r","");
        user = user == null ? "" : user.replace("\"","'");
        jsonWriter.println("{\"timestamp\":\""+ts+"\",\"level\":\""+level+"\",\"server\":\"SMTP\",\"client_ip\":\""+ip+"\",\"username\":\""+user+"\",\"message\":\""+msg+"\"}");
        jsonWriter.flush();
    }

    public SmtpServerGUI() {
        setTitle("Serveur SMTP - Supervision");
        setSize(700, 500);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        initJsonLogger();
        initComponents();
        initStyles();
    }

    private void initComponents() {
        JPanel main = new JPanel(new BorderLayout(10,10));
        main.setBorder(BorderFactory.createEmptyBorder(10,10,10,10));
        main.setBackground(new Color(30,30,30));

        JLabel title = new JLabel("  Serveur SMTP  |  Port "+PORT, JLabel.LEFT);
        title.setFont(new Font("Monospaced", Font.BOLD, 16));
        title.setForeground(new Color(100,200,100));
        title.setBackground(new Color(40,40,40));
        title.setOpaque(true);
        title.setBorder(BorderFactory.createEmptyBorder(8,8,8,8));
        main.add(title, BorderLayout.NORTH);

        logArea = new JTextPane();
        logArea.setEditable(false);
        logArea.setBackground(new Color(20,20,20));
        logArea.setFont(new Font("Monospaced", Font.PLAIN, 13));
        doc = logArea.getStyledDocument();
        JScrollPane scroll = new JScrollPane(logArea);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(80,80,80)));
        main.add(scroll, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(10,0));
        bottom.setBackground(new Color(30,30,30));
        bottom.setBorder(BorderFactory.createEmptyBorder(8,0,0,0));

        JPanel info = new JPanel(new FlowLayout(FlowLayout.LEFT,15,0));
        info.setBackground(new Color(30,30,30));
        statusLabel = new JLabel("● Arrêté");
        statusLabel.setFont(new Font("Monospaced", Font.BOLD, 13));
        statusLabel.setForeground(new Color(200,80,80));
        clientCountLabel = new JLabel("Clients connectés : 0");
        clientCountLabel.setFont(new Font("Monospaced", Font.PLAIN, 13));
        clientCountLabel.setForeground(new Color(180,180,180));
        info.add(statusLabel); info.add(clientCountLabel);
        bottom.add(info, BorderLayout.WEST);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT,10,0));
        btns.setBackground(new Color(30,30,30));
        startButton = makeButton("▶ Démarrer", new Color(50,150,50));
        startButton.addActionListener(e -> startServer());
        stopButton = makeButton("■ Arrêter", new Color(150,50,50));
        stopButton.setEnabled(false);
        stopButton.addActionListener(e -> stopServer());
        JButton clearBtn = makeButton("🗑 Effacer", new Color(80,80,80));
        clearBtn.addActionListener(e -> logArea.setText(""));
        btns.add(clearBtn); btns.add(startButton); btns.add(stopButton);
        bottom.add(btns, BorderLayout.EAST);
        main.add(bottom, BorderLayout.SOUTH);
        add(main);
    }

    private JButton makeButton(String text, Color bg) {
        JButton b = new JButton(text);
        b.setBackground(bg); b.setForeground(Color.WHITE);
        b.setFont(new Font("SansSerif", Font.BOLD, 13));
        b.setFocusPainted(false);
        b.setBorder(BorderFactory.createEmptyBorder(8,16,8,16));
        return b;
    }

    private void initStyles() {
        styleClient = logArea.addStyle("client", null); StyleConstants.setForeground(styleClient, new Color(100,180,255));
        styleServer = logArea.addStyle("server", null); StyleConstants.setForeground(styleServer, new Color(100,220,100));
        styleInfo   = logArea.addStyle("info",   null); StyleConstants.setForeground(styleInfo,   new Color(200,200,100));
        styleError  = logArea.addStyle("error",  null); StyleConstants.setForeground(styleError,  new Color(255,100,100));
    }

    private void startServer() {
        running = true;
        startButton.setEnabled(false); stopButton.setEnabled(true);
        statusLabel.setText("● En marche"); statusLabel.setForeground(new Color(80,200,80));
        log("Serveur SMTP démarré sur le port "+PORT, styleInfo);
        writeJson("INFO","0.0.0.0","","Serveur SMTP démarré sur le port "+PORT);
        serverThread = new Thread(() -> {
            try {
                serverSocket = new ServerSocket(PORT);
                while (running) {
                    Socket client = serverSocket.accept();
                    String ip = client.getInetAddress().getHostAddress();
                    clientCount++; updateClientCount();
                    log("Connexion de "+ip, styleInfo);
                    writeJson("INFO",ip,"","Nouvelle connexion");
                    new SmtpSessionGUI(client, this).start();
                }
            } catch (IOException e) {
                if (running) { log("Erreur : "+e.getMessage(), styleError); writeJson("ERROR","0.0.0.0","",e.getMessage()); }
            }
        });
        serverThread.setDaemon(true); serverThread.start();
    }

    private void stopServer() {
        running = false;
        try { if (serverSocket != null) serverSocket.close(); } catch (IOException ignored) {}
        startButton.setEnabled(true); stopButton.setEnabled(false);
        statusLabel.setText("● Arrêté"); statusLabel.setForeground(new Color(200,80,80));
        clientCount = 0; updateClientCount();
        log("Serveur SMTP arrêté.", styleError);
        writeJson("INFO","0.0.0.0","","Serveur SMTP arrêté");
    }

    public void log(String message, Style style) {
        SwingUtilities.invokeLater(() -> {
            try {
                String time = new SimpleDateFormat("HH:mm:ss").format(new Date());
                doc.insertString(doc.getLength(), "["+time+"] "+message+"\n", style);
                logArea.setCaretPosition(doc.getLength());
            } catch (BadLocationException ignored) {}
        });
    }

    public void clientDisconnected() { clientCount = Math.max(0, clientCount-1); updateClientCount(); }
    private void updateClientCount() { SwingUtilities.invokeLater(() -> clientCountLabel.setText("Clients connectés : "+clientCount)); }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new SmtpServerGUI().setVisible(true));
    }
}

class SmtpSessionGUI extends Thread {
    private enum SmtpState { CONNECTED, HELO_RECEIVED, MAIL_FROM_SET, RCPT_TO_SET, DATA_RECEIVING }
    private SmtpState state;
    private String sender = "";
    private java.util.List<String> recipients;
    private StringBuilder dataBuffer;

    private final Socket socket;
    private final SmtpServerGUI gui;
    private BufferedReader in; private PrintWriter out;
    private String clientIp;

    public SmtpSessionGUI(Socket socket, SmtpServerGUI gui) {
        this.socket = socket; this.gui = gui;
        this.clientIp = socket.getInetAddress().getHostAddress();
        this.state = SmtpState.CONNECTED;
        this.recipients = new ArrayList<>();
        this.dataBuffer = new StringBuilder();
    }

    @Override
    public void run() {
        try {
            in  = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new PrintWriter(socket.getOutputStream(), true);
            send("220 smtp.example.com Service Ready");
            String line;
            while ((line = in.readLine()) != null) {
                gui.log("Client ["+clientIp+"] → "+line, gui.styleClient);
                gui.writeJson("CLIENT", clientIp, "", line);
                if (state == SmtpState.DATA_RECEIVING) {
                    if (line.equals(".")) {
                        storeEmail(dataBuffer.toString());
                        resetTransaction();
                        send("250 OK: Message accepted for delivery");
                    } else {
                        if (line.startsWith(".")) line=line.substring(1);
                        dataBuffer.append(line).append("\r\n");
                    }
                    continue;
                }
                String command  = line.split(" ")[0].toUpperCase();
                String argument = line.indexOf(' ')>0 ? line.substring(line.indexOf(' ')).trim() : "";
                switch (command) {
                    case "HELO": case "EHLO": resetTransaction(); send("250 Hello "+argument); break;
                    case "MAIL": resetTransaction(); handleMailFrom(argument); break;
                    case "RCPT": handleRcptTo(argument); break;
                    case "DATA": handleData(); break;
                    case "RSET": resetTransaction(); send("250 OK"); break;
                    case "NOOP": send("250 OK"); break;
                    case "QUIT":
                        send("221 smtp.example.com Service closing transmission channel");
                        gui.writeJson("INFO",clientIp,"","QUIT");
                        return;
                    default: send("500 Command unrecognized"); break;
                }
            }
        } catch (IOException e) {
            gui.log("Erreur ["+clientIp+"] : "+e.getMessage(), gui.styleError);
            gui.writeJson("ERROR", clientIp, "", e.getMessage());
        } finally {
            try { socket.close(); } catch (IOException ignored) {}
            gui.log("Déconnexion de "+clientIp, gui.styleInfo);
            gui.writeJson("INFO", clientIp, "", "Déconnexion");
            gui.clientDisconnected();
        }
    }

    private void resetTransaction() {
        state=SmtpState.HELO_RECEIVED; sender=""; recipients.clear(); dataBuffer.setLength(0);
    }

    private void handleMailFrom(String arg) {
        if (!arg.toUpperCase().matches("^FROM:\\s*<[^>]+>$")) { send("501 Syntax error"); return; }
        String email = arg.substring(5).trim().replaceAll("[<>]","").trim();
        String user  = email.split("@")[0];
        
        if (!org.example.rest.RestApiClient.userExists(user)) {
            gui.log("SMTP : expéditeur inconnu (REST) : "+user, gui.styleError);
            gui.writeJson("AUTH", clientIp, user, "User unknown");
            send("550 User unknown");
            return;
        }
        gui.writeJson("AUTH", clientIp, user, "SMTP AUTH OK (REST)");
        sender = email;
        state = SmtpState.MAIL_FROM_SET;
        send("250 OK");
    }

    private void handleRcptTo(String arg) {
        if (state!=SmtpState.MAIL_FROM_SET && state!=SmtpState.RCPT_TO_SET) { send("503 Bad sequence"); return; }
        if (!arg.toUpperCase().startsWith("TO:")) { send("501 Syntax error"); return; }
        String email = arg.substring(3).trim().replaceAll("[<>]","").trim();
        recipients.add(email); state=SmtpState.RCPT_TO_SET; send("250 OK");
    }

    private void handleData() {
        if (state!=SmtpState.RCPT_TO_SET) { send("503 Bad sequence"); return; }
        state=SmtpState.DATA_RECEIVING;
        send("354 Start mail input; end with <CRLF>.<CRLF>");
    }

    private void storeEmail(String data) {
        String senderUser = sender.split("@")[0];
        java.util.List<String> destUsers = new ArrayList<>();
        for (String r : recipients) destUsers.add(r.split("@")[0]);

        String subject = "(no subject)";
        if (data.toLowerCase().contains("subject:")) {
            try {
                int start = data.toLowerCase().indexOf("subject:") + 8;
                int end = data.indexOf("\n", start);
                subject = data.substring(start, end).trim();
            } catch (Exception ignored) {}
        }

        boolean ok = org.example.rest.RestApiClient.storeEmail(senderUser, destUsers, subject, data);
        if (ok) {
            gui.log("Email stocké via API REST pour " + recipients, gui.styleInfo);
            gui.writeJson("INFO", clientIp, senderUser, "Email stocké via REST pour " + destUsers);
        } else {
            gui.log("Erreur stockage via API REST", gui.styleError);
            gui.writeJson("ERROR", clientIp, senderUser, "Store email via REST failed");
        }
    }

    private void send(String msg) {
        out.println(msg);
        gui.log("Serveur → "+msg, gui.styleServer);
        gui.writeJson("SERVER", clientIp, "", msg);
    }
}