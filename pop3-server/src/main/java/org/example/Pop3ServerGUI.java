package org.example;

import javax.swing.*;
import javax.swing.text.*;
import java.awt.*;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;
import org.example.rest.RestApiClient;
import org.json.JSONArray;
import org.json.JSONObject;

public class Pop3ServerGUI extends JFrame {

    private static final int PORT = 110;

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
            jsonWriter = new PrintWriter(new FileWriter(new File(dir, "pop3_log.json"), true), true);
            writeJson("INFO","0.0.0.0","","=== Nouvelle session POP3 démarrée ===");
        } catch (Exception e) { System.err.println("Erreur log : " + e.getMessage()); }
    }

    void writeJson(String level, String ip, String user, String msg) {
        if (jsonWriter == null) return;
        String ts = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
        msg  = msg.replace("\"","'").replace("\n","").replace("\r","");
        user = user == null ? "" : user.replace("\"","'");
        jsonWriter.println("{\"timestamp\":\""+ts+"\",\"level\":\""+level+"\",\"server\":\"POP3\",\"client_ip\":\""+ip+"\",\"username\":\""+user+"\",\"message\":\""+msg+"\"}");
        jsonWriter.flush();
    }

    public Pop3ServerGUI() {
        setTitle("Serveur POP3 - Supervision (REST)");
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

        JLabel title = new JLabel("  Serveur POP3  |  Port "+PORT, JLabel.LEFT);
        title.setFont(new Font("Monospaced", Font.BOLD, 16));
        title.setForeground(new Color(255,180,50));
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
        styleServer = logArea.addStyle("server", null); StyleConstants.setForeground(styleServer, new Color(255,180,50));
        styleInfo   = logArea.addStyle("info",   null); StyleConstants.setForeground(styleInfo,   new Color(200,200,100));
        styleError  = logArea.addStyle("error",  null); StyleConstants.setForeground(styleError,  new Color(255,100,100));
    }

    private void startServer() {
        running = true;
        startButton.setEnabled(false); stopButton.setEnabled(true);
        statusLabel.setText("● En marche"); statusLabel.setForeground(new Color(80,200,80));
        log("Serveur POP3 démarré sur le port "+PORT, styleInfo);
        writeJson("INFO","0.0.0.0","","Serveur POP3 démarré sur le port "+PORT);
        serverThread = new Thread(() -> {
            try {
                serverSocket = new ServerSocket(PORT);
                while (running) {
                    Socket client = serverSocket.accept();
                    String ip = client.getInetAddress().getHostAddress();
                    clientCount++; updateClientCount();
                    log("Connexion de "+ip, styleInfo);
                    writeJson("INFO",ip,"","Nouvelle connexion");
                    new Pop3SessionGUI(client, this).start();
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
        log("Serveur POP3 arrêté.", styleError);
        writeJson("INFO","0.0.0.0","","Serveur POP3 arrêté");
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
        SwingUtilities.invokeLater(() -> new Pop3ServerGUI().setVisible(true));
    }
}

class Pop3SessionGUI extends Thread {

    private final Socket        socket;
    private final Pop3ServerGUI gui;
    private BufferedReader in;
    private PrintWriter    out;
    private String clientIp, username;
    private java.util.List<JSONObject> emails = new ArrayList<>();
    private java.util.List<Boolean> deletionFlags = new ArrayList<>();
    private boolean authenticated = false;

    public Pop3SessionGUI(Socket socket, Pop3ServerGUI gui) {
        this.socket   = socket;
        this.gui      = gui;
        this.clientIp = socket.getInetAddress().getHostAddress();
    }

    @Override
    public void run() {
        try {
            in  = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new PrintWriter(socket.getOutputStream(), true);
            send("+OK POP3 server ready");
            String line;
            while ((line = in.readLine()) != null) {
                gui.log("Client ["+clientIp+"] → "+line, gui.styleClient);
                gui.writeJson("CLIENT", clientIp, username!=null?username:"", line);
                String[] parts  = line.split(" ", 2);
                String command  = parts[0].toUpperCase();
                String argument = parts.length > 1 ? parts[1] : "";
                switch (command) {
                    case "USER": handleUser(argument); break;
                    case "PASS": handlePass(argument); break;
                    case "STAT": handleStat(); break;
                    case "LIST": handleList(argument); break;
                    case "UIDL": handleUidl(argument); break;
                    case "RETR": handleRetr(argument); break;
                    case "DELE": handleDele(argument); break;
                    case "RSET": handleRset(); break;
                    case "QUIT": handleQuit(); return;
                    default: send("-ERR Unknown command"); break;
                }
            }
        } catch (IOException e) {
            gui.log("Erreur ["+clientIp+"] : "+e.getMessage(), gui.styleError);
            gui.writeJson("ERROR", clientIp, username!=null?username:"", e.getMessage());
        } finally {
            try { socket.close(); } catch (IOException ignored) {}
            gui.log("Déconnexion de "+clientIp, gui.styleInfo);
            gui.writeJson("INFO", clientIp, username!=null?username:"", "Déconnexion");
            gui.clientDisconnected();
        }
    }

    private void handleUser(String arg) {
        username = arg;
        send("+OK User accepted");
    }

    private void handlePass(String arg) {
        if (username == null) { send("-ERR USER required first"); return; }
        try {
            if (RestApiClient.authenticate(username, arg)) {
                authenticated = true;
                JSONArray arr = RestApiClient.fetchEmails(username);
                emails = new ArrayList<>();
                deletionFlags = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    emails.add(arr.getJSONObject(i));
                    deletionFlags.add(false);
                }
                gui.writeJson("AUTH", clientIp, username, "AUTH OK (REST)");
                send("+OK Password accepted");
            } else {
                gui.writeJson("AUTH", clientIp, username, "AUTH FAIL (REST)");
                send("-ERR Authentication failed");
            }
        } catch (Exception e) {
            gui.log("Erreur API : " + e.getMessage(), gui.styleError);
            send("-ERR Authentication server unavailable");
        }
    }

    private void handleStat() {
        if (!authenticated) { send("-ERR Authentication required"); return; }
        long size = 0; int count = 0;
        for (int i = 0; i < emails.size(); i++) {
            if (!deletionFlags.get(i)) {
                count++;
                size += emails.get(i).getString("body").length();
            }
        }
        send("+OK " + count + " " + size);
    }

    private void handleList(String arg) {
        if (!authenticated) { send("-ERR Authentication required"); return; }
        if (arg.isEmpty()) {
            int count = 0;
            for (int i = 0; i < emails.size(); i++) if (!deletionFlags.get(i)) count++;
            send("+OK " + count + " messages");
            for (int i = 0; i < emails.size(); i++) {
                if (!deletionFlags.get(i)) sendRaw((i+1) + " " + emails.get(i).getString("body").length());
            }
            sendRaw(".");
        } else {
            try {
                int idx = Integer.parseInt(arg.trim()) - 1;
                if (idx < 0 || idx >= emails.size() || deletionFlags.get(idx)) {
                    send("-ERR No such message"); return;
                }
                send("+OK " + (idx+1) + " " + emails.get(idx).getString("body").length());
            } catch (Exception e) { send("-ERR Invalid message number"); }
        }
    }

    private void handleUidl(String arg) {
        if (!authenticated) { send("-ERR Authentication required"); return; }
        if (arg.isEmpty()) {
            send("+OK");
            for (int i = 0; i < emails.size(); i++) {
                if (!deletionFlags.get(i)) sendRaw((i+1) + " msg_" + emails.get(i).getInt("id"));
            }
            sendRaw(".");
        } else {
            try {
                int idx = Integer.parseInt(arg.trim()) - 1;
                if (idx < 0 || idx >= emails.size() || deletionFlags.get(idx)) {
                    send("-ERR No such message"); return;
                }
                send("+OK " + (idx+1) + " msg_" + emails.get(idx).getInt("id"));
            } catch (Exception e) { send("-ERR Invalid message number"); }
        }
    }

    private void handleRetr(String arg) {
        if (!authenticated) { send("-ERR Authentication required"); return; }
        try {
            int idx = Integer.parseInt(arg.trim()) - 1;
            if (idx < 0 || idx >= emails.size() || deletionFlags.get(idx)) {
                send("-ERR No such message"); return;
            }
            JSONObject mail = emails.get(idx);
            String content = "From: " + mail.getString("sender") + "\r\n" +
                             "To: " + username + "\r\n" +
                             "Subject: " + mail.optString("subject", "(no subject)") + "\r\n" +
                             "Date: " + mail.optString("date", "") + "\r\n\r\n" +
                             mail.getString("body");
            send("+OK " + content.length() + " octets");
            for (String l : content.split("\r\n")) {
                if (l.startsWith(".")) sendRaw("." + l);
                else sendRaw(l);
            }
            sendRaw(".");
            RestApiClient.markSeen(mail.getInt("id"), username);
            gui.writeJson("RETR", clientIp, username, "RETR msg_" + mail.getInt("id"));
        } catch (Exception e) { send("-ERR Invalid message number"); }
    }

    private void handleDele(String arg) {
        if (!authenticated) { send("-ERR Authentication required"); return; }
        try {
            int idx = Integer.parseInt(arg.trim()) - 1;
            if (idx < 0 || idx >= emails.size()) { send("-ERR No such message"); return; }
            if (deletionFlags.get(idx)) { send("-ERR Message already marked for deletion"); return; }
            deletionFlags.set(idx, true);
            gui.writeJson("DELE", clientIp, username, "DELE msg_" + emails.get(idx).getInt("id"));
            send("+OK Message marked for deletion");
        } catch (Exception e) { send("-ERR Invalid message number"); }
    }

    private void handleRset() {
        if (!authenticated) { send("-ERR Authentication required"); return; }
        for (int i = 0; i < deletionFlags.size(); i++) deletionFlags.set(i, false);
        send("+OK Deletion marks reset");
    }

    private void handleQuit() {
        if (authenticated) {
            for (int i = 0; i < emails.size(); i++) {
                if (deletionFlags.get(i)) {
                    RestApiClient.deleteEmail(emails.get(i).getInt("id"), username);
                }
            }
        }
        send("+OK POP3 server signing off");
        gui.writeJson("INFO", clientIp, username!=null?username:"", "QUIT");
    }

    private void send(String msg) {
        out.println(msg);
        gui.log("Serveur → "+msg, gui.styleServer);
        gui.writeJson("SERVER", clientIp, username!=null?username:"", msg);
    }

    private void sendRaw(String msg) { out.println(msg); }
}