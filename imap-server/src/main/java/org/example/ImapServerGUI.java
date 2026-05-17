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

public class ImapServerGUI extends JFrame {

    private static final int PORT = 1430;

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
            jsonWriter = new PrintWriter(new FileWriter(new File(dir, "imap_log.json"), true), true);
            writeJson("INFO","0.0.0.0","","=== Nouvelle session IMAP démarrée ===");
        } catch (Exception e) { System.err.println("Erreur log : " + e.getMessage()); }
    }

    void writeJson(String level, String ip, String user, String msg) {
        if (jsonWriter == null) return;
        String ts = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
        msg  = msg.replace("\"","'").replace("\n","").replace("\r","");
        user = user == null ? "" : user.replace("\"","'");
        jsonWriter.println("{\"timestamp\":\""+ts+"\",\"level\":\""+level+"\",\"server\":\"IMAP\",\"client_ip\":\""+ip+"\",\"username\":\""+user+"\",\"message\":\""+msg+"\"}");
        jsonWriter.flush();
    }

    public ImapServerGUI() {
        setTitle("Serveur IMAP - Supervision (REST)");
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

        JLabel title = new JLabel("  Serveur IMAP  |  Port "+PORT, JLabel.LEFT);
        title.setFont(new Font("Monospaced", Font.BOLD, 16));
        title.setForeground(new Color(180,100,255));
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
        styleServer = logArea.addStyle("server", null); StyleConstants.setForeground(styleServer, new Color(180,100,255));
        styleInfo   = logArea.addStyle("info",   null); StyleConstants.setForeground(styleInfo,   new Color(200,200,100));
        styleError  = logArea.addStyle("error",  null); StyleConstants.setForeground(styleError,  new Color(255,100,100));
    }

    private void startServer() {
        running = true;
        startButton.setEnabled(false); stopButton.setEnabled(true);
        statusLabel.setText("● En marche"); statusLabel.setForeground(new Color(80,200,80));
        log("Serveur IMAP démarré sur le port "+PORT, styleInfo);
        writeJson("INFO","0.0.0.0","","Serveur IMAP démarré sur le port "+PORT);
        serverThread = new Thread(() -> {
            try {
                serverSocket = new ServerSocket(PORT);
                while (running) {
                    Socket client = serverSocket.accept();
                    String ip = client.getInetAddress().getHostAddress();
                    clientCount++; updateClientCount();
                    log("Connexion de "+ip, styleInfo);
                    writeJson("INFO",ip,"","Nouvelle connexion");
                    new ImapSessionGUI(client, this).start();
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
        log("Serveur IMAP arrêté.", styleError);
        writeJson("INFO","0.0.0.0","","Serveur IMAP arrêté");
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
        SwingUtilities.invokeLater(() -> new ImapServerGUI().setVisible(true));
    }
}

class ImapSessionGUI extends Thread {
    private enum State { NON_AUTHENTICATED, AUTHENTICATED, SELECTED, LOGOUT }
    private final Socket socket;
    private final ImapServerGUI gui;
    private BufferedReader in; private PrintWriter out;
    private State state = State.NON_AUTHENTICATED;
    private String username = "", clientIp;
    private java.util.List<JSONObject> emails = new ArrayList<>();

    public ImapSessionGUI(Socket socket, ImapServerGUI gui) {
        this.socket = socket; this.gui = gui;
        this.clientIp = socket.getInetAddress().getHostAddress();
    }

    @Override
    public void run() {
        try {
            in  = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new PrintWriter(socket.getOutputStream(), true);
            send("* OK IMAP4rev1 Server Ready");
            String line;
            while (state != State.LOGOUT && (line = in.readLine()) != null) {
                gui.log("Client ["+clientIp+"] → "+line, gui.styleClient);
                gui.writeJson("CLIENT", clientIp, username, line);
                processCommand(line);
            }
        } catch (IOException e) {
            gui.log("Erreur ["+clientIp+"] : "+e.getMessage(), gui.styleError);
            gui.writeJson("ERROR", clientIp, username, e.getMessage());
        } finally {
            try { socket.close(); } catch (IOException ignored) {}
            gui.log("Déconnexion de "+clientIp, gui.styleInfo);
            gui.writeJson("INFO", clientIp, username, "Déconnexion");
            gui.clientDisconnected();
        }
    }

    private void processCommand(String line) {
        String[] parts = line.split(" ", 3);
        if (parts.length < 2) { send("* BAD Invalid command line"); return; }
        String tag = parts[0], cmd = parts[1].toUpperCase(), args = parts.length > 2 ? parts[2] : "";
        try {
            switch (cmd) {
                case "CAPABILITY": send("* CAPABILITY IMAP4rev1"); send(tag+" OK CAPABILITY completed"); break;
                case "LOGOUT":  handleLogout(tag); break;
                case "LOGIN":   handleLogin(tag, args); break;
                case "SELECT":  handleSelect(tag, args); break;
                case "FETCH":   handleFetch(tag, args); break;
                case "STORE":   handleStore(tag, args); break;
                case "SEARCH":  handleSearch(tag, args); break;
                case "LIST":    handleList(tag); break;
                case "CLOSE":   handleClose(tag); break;
                case "NOOP":    send(tag+" OK NOOP completed"); break;
                default:        send(tag+" BAD Unknown command"); break;
            }
        } catch (Exception e) { send(tag+" BAD Error: "+e.getMessage()); }
    }

    private void handleLogin(String tag, String args) {
        if (state != State.NON_AUTHENTICATED) { send(tag+" BAD Command not allowed in this state"); return; }
        String[] p = args.split(" ");
        if (p.length < 2) { send(tag+" BAD LOGIN requires user and password"); return; }
        String user = p[0].replace("\"","");
        String pass = p[1].replace("\"","");
        try {
            if (RestApiClient.authenticate(user, pass)) {
                username = user; state = State.AUTHENTICATED;
                gui.writeJson("AUTH", clientIp, username, "AUTH OK (REST)");
                send(tag+" OK LOGIN completed");
            } else {
                gui.writeJson("AUTH", clientIp, user, "AUTH FAIL (REST)");
                send(tag+" NO Authentication failed");
            }
        } catch (Exception e) {
            gui.log("Erreur API : "+e.getMessage(), gui.styleError);
            gui.writeJson("ERROR", clientIp, user, "REST error");
            send(tag+" NO Authentication server unavailable");
        }
    }

    private void handleLogout(String tag) {
        send("* BYE IMAP4rev1 Server logging out");
        send(tag+" OK LOGOUT completed");
        gui.writeJson("INFO", clientIp, username, "LOGOUT");
        state = State.LOGOUT;
    }

    private void handleSelect(String tag, String args) {
        if (state == State.NON_AUTHENTICATED) { send(tag+" BAD Command not allowed in this state"); return; }
        if (!args.replace("\"","").equalsIgnoreCase("INBOX")) { send(tag+" NO Mailbox does not exist"); return; }
        loadMessages();
        send("* "+emails.size()+" EXISTS"); send("* 0 RECENT");
        send(tag+" OK [READ-WRITE] SELECT completed");
        gui.writeJson("INFO", clientIp, username, "SELECT INBOX ("+emails.size()+" messages)");
        state = State.SELECTED;
    }

    private void loadMessages() {
        JSONArray arr = RestApiClient.fetchEmails(username);
        emails = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) emails.add(arr.getJSONObject(i));
    }

    private void handleFetch(String tag, String args) {
        if (state != State.SELECTED) { send(tag+" BAD Command not allowed in this state"); return; }
        String[] parts = args.split(" ",2);
        java.util.List<Integer> targets = parseSequence(parts[0]);
        String items = parts.length > 1 ? parts[1].toUpperCase() : "";
        for (int i : targets) {
            if (i > 0 && i <= emails.size()) {
                JSONObject mail = emails.get(i-1);
                StringBuilder resp = new StringBuilder("* "+i+" FETCH (");
                if (items.contains("FLAGS")) {
                    String f = mail.optBoolean("seen", false) ? "\\Seen" : "";
                    resp.append("FLAGS (").append(f).append(") ");
                }
                String content = "From: " + mail.getString("sender") + "\r\n" +
                                 "To: " + username + "\r\n" +
                                 "Subject: " + mail.optString("subject", "(no subject)") + "\r\n" +
                                 "Date: " + mail.optString("date", "") + "\r\n\r\n" +
                                 mail.getString("body");
                if (items.contains("BODY[HEADER]")) {
                    String h = content.substring(0, content.indexOf("\r\n\r\n") + 2);
                    resp.append("BODY[HEADER] {").append(h.length()).append("}\r\n").append(h).append(" ");
                } else if (items.contains("BODY")||items.contains("RFC822")) {
                    resp.append("BODY[] {").append(content.length()).append("}\r\n").append(content).append(" ");
                }
                send(resp.append(")").toString().trim());
                gui.writeJson("FETCH", clientIp, username, "FETCH "+i);
            }
        }
        send(tag+" OK FETCH completed");
    }

    private void handleStore(String tag, String args) {
        if (state != State.SELECTED) { send(tag+" BAD Command not allowed in this state"); return; }
        String[] parts = args.split(" ",3);
        java.util.List<Integer> targets = parseSequence(parts[0]);
        String action = parts[1].toUpperCase(), flagStr = parts[2].replace("(","").replace(")","").trim();
        for (int i : targets) {
            if (i > 0 && i <= emails.size()) {
                JSONObject mail = emails.get(i-1);
                if (flagStr.contains("\\Seen")) {
                    RestApiClient.markSeen(mail.getInt("id"), username);
                }
                if (flagStr.contains("\\Deleted")) {
                    RestApiClient.deleteEmail(mail.getInt("id"), username);
                }
                send("* "+i+" FETCH (FLAGS (\\Seen))");
                gui.writeJson("STORE", clientIp, username, "STORE "+i+" flags="+flagStr);
            }
        }
        send(tag+" OK STORE completed");
    }

    private void handleSearch(String tag, String args) {
        if (state != State.SELECTED) { send(tag+" BAD Command not allowed in this state"); return; }
        StringBuilder results = new StringBuilder("* SEARCH");
        String upper = args.toUpperCase();
        for (int i = 1; i <= emails.size(); i++) {
            JSONObject mail = emails.get(i-1);
            if (upper.equals("ALL")) results.append(" ").append(i);
            else if (upper.contains("UNSEEN")) { if(!mail.optBoolean("seen", false)) results.append(" ").append(i); }
        }
        send(results.toString()); send(tag+" OK SEARCH completed");
        gui.writeJson("SEARCH", clientIp, username, args+" → "+results);
    }

    private void handleList(String tag) {
        if (state == State.NON_AUTHENTICATED) { send(tag+" BAD Command not allowed in this state"); return; }
        send("* LIST (\\HasNoChildren) \"/\" \"INBOX\""); send(tag+" OK LIST completed");
    }

    private void handleClose(String tag) {
        if (state != State.SELECTED) { send(tag+" BAD Command not allowed in this state"); return; }
        state = State.AUTHENTICATED; emails.clear();
        gui.writeJson("INFO", clientIp, username, "CLOSE");
        send(tag+" OK CLOSE completed");
    }

    private java.util.List<Integer> parseSequence(String seq) {
        java.util.List<Integer> list = new ArrayList<>();
        try {
            for (String part : seq.split(",")) {
                if (part.contains(":")) {
                    String[] r=part.split(":");
                    int s=Integer.parseInt(r[0]);
                    int e=r[1].equals("*")?emails.size():Integer.parseInt(r[1]);
                    for(int i=s;i<=e;i++) list.add(i);
                }
                else list.add(Integer.parseInt(part.trim()));
            }
        } catch (Exception ignored) {}
        return list;
    }

    private void send(String msg) {
        out.print(msg+"\r\n"); out.flush();
        gui.log("Serveur → "+msg, gui.styleServer);
        gui.writeJson("SERVER", clientIp, username, msg);
    }
}