package org.example;
import org.example.rest.DBManager;
import org.json.JSONArray;
import org.json.JSONObject;
import java.sql.SQLException;
import java.io.*;
import java.net.*;
import java.util.*;

public class ImapServer {
    private static final int PORT = 1430;
    private ServerSocket serverSocket;
    private boolean running = false;

    public void startServer() {
        running = true;
        Thread t = new Thread(() -> {
            try {
                serverSocket = new ServerSocket(PORT);
                System.out.println("Serveur IMAP démarré sur le port " + PORT);
                while (running) {
                    Socket client = serverSocket.accept();
                    System.out.println("Connexion de " + client.getInetAddress().getHostAddress());
                    new ImapSession(client).start();
                }
            } catch (IOException e) {
                if (running) System.err.println("Erreur IMAP : " + e.getMessage());
            }
        });
        t.setDaemon(true);
        t.start();
    }

    public void stopServer() {
        running = false;
        try { if (serverSocket != null) serverSocket.close(); } catch (IOException ignored) {}
        System.out.println("Serveur IMAP arrêté.");
    }
}

class ImapSession extends Thread {
    private enum State { NON_AUTHENTICATED, AUTHENTICATED, SELECTED, LOGOUT }

    private final Socket socket;
    private BufferedReader in;
    private PrintWriter out;
    private State state = State.NON_AUTHENTICATED;
    private String username;
    private List<JSONObject> emails = new ArrayList<>();
    private final DBManager db = new DBManager();

    public ImapSession(Socket socket) { this.socket = socket; }

    @Override
    public void run() {
        try {
            in  = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new PrintWriter(socket.getOutputStream(), true);
            send("* OK IMAP4rev1 Server Ready");
            String line;
            while (state != State.LOGOUT && (line = in.readLine()) != null) {
                System.out.println("C: " + line);
                processCommand(line);
            }
        } catch (IOException e) {
            System.err.println("Session error: " + e.getMessage());
        } finally {
            try { socket.close(); } catch (IOException ignored) {}
        }
    }

    private void processCommand(String line) {
        String[] parts = line.split(" ", 3);
        if (parts.length < 2) { send("* BAD Invalid command line"); return; }
        String tag = parts[0], cmd = parts[1].toUpperCase(), args = parts.length > 2 ? parts[2] : "";
        try {
            switch (cmd) {
                case "CAPABILITY": send("* CAPABILITY IMAP4rev1"); send(tag + " OK CAPABILITY completed"); break;
                case "LOGOUT":  handleLogout(tag); break;
                case "LOGIN":   handleLogin(tag, args); break;
                case "SELECT":  handleSelect(tag, args); break;
                case "FETCH":   handleFetch(tag, args); break;
                case "STORE":   handleStore(tag, args); break;
                case "SEARCH":  handleSearch(tag, args); break;
                case "LIST":    handleList(tag); break;
                case "CLOSE":   handleClose(tag); break;
                case "NOOP":    send(tag + " OK NOOP completed"); break;
                default:        send(tag + " BAD Unknown command"); break;
            }
        } catch (Exception e) { send(tag + " BAD Error: " + e.getMessage()); }
    }

    private void handleLogin(String tag, String args) {
        if (state != State.NON_AUTHENTICATED) { send(tag + " BAD Command not allowed in this state"); return; }
        String[] p = args.split(" ");
        if (p.length < 2) { send(tag + " BAD LOGIN requires user and password"); return; }
        String user = p[0].replace("\"", "");
        String pass = p[1].replace("\"", "");
        try {
            if (db.authenticate(user, pass)) {
                username = user;
                state = State.AUTHENTICATED;
                send(tag + " OK LOGIN completed");
            } else {
                send(tag + " NO Authentication failed");
            }
        } catch (Exception e) {
            System.err.println("Erreur API : " + e.getMessage());
            send(tag + " NO Authentication server unavailable");
        }
    }

    private void handleLogout(String tag) {
        send("* BYE IMAP4rev1 Server logging out");
        send(tag + " OK LOGOUT completed");
        state = State.LOGOUT;
    }

    private void handleSelect(String tag, String args) {
        if (state == State.NON_AUTHENTICATED) { send(tag + " BAD Command not allowed in this state"); return; }
        if (!args.replace("\"", "").equalsIgnoreCase("INBOX")) { send(tag + " NO Mailbox does not exist"); return; }
        loadMessages();
        send("* " + emails.size() + " EXISTS");
        send("* 0 RECENT");
        send(tag + " OK [READ-WRITE] SELECT completed");
        state = State.SELECTED;
    }

    private void loadMessages() {
        try {
            JSONArray arr = db.fetchEmails(username);
            emails = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) emails.add(arr.getJSONObject(i));
        } catch (SQLException e) {
            System.err.println("Erreur loadMessages : " + e.getMessage());
        }
    }

    private void handleFetch(String tag, String args) {
        if (state != State.SELECTED) { send(tag + " BAD Command not allowed in this state"); return; }
        String[] parts = args.split(" ", 2);
        List<Integer> targets = parseSequence(parts[0]);
        String items = parts.length > 1 ? parts[1].toUpperCase() : "";
        for (int i : targets) {
            if (i > 0 && i <= emails.size()) {
                JSONObject mail = emails.get(i - 1);
                StringBuilder resp = new StringBuilder("* " + i + " FETCH (");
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
                } else if (items.contains("BODY") || items.contains("RFC822")) {
                    resp.append("BODY[] {").append(content.length()).append("}\r\n").append(content).append(" ");
                }
                send(resp.append(")").toString().trim());
            }
        }
        send(tag + " OK FETCH completed");
    }

    private void handleStore(String tag, String args) {
        if (state != State.SELECTED) { send(tag + " BAD Command not allowed in this state"); return; }
        String[] parts = args.split(" ", 3);
        List<Integer> targets = parseSequence(parts[0]);
        String action = parts[1].toUpperCase(); // e.g. +FLAGS
        String flagStr = parts[2].replace("(","").replace(")","").trim();
        for (int i : targets) {
            if (i > 0 && i <= emails.size()) {
                JSONObject mail = emails.get(i - 1);
                try {
                    if (flagStr.contains("\\Seen")) {
                        db.markSeen(mail.getInt("id"), username);
                    }
                    if (flagStr.contains("\\Deleted")) {
                        db.deleteEmail(mail.getInt("id"), username);
                    }
                } catch (SQLException e) {
                    System.err.println("Erreur STORE (DB) : " + e.getMessage());
                }
                send("* " + i + " FETCH (FLAGS (\\Seen))"); // Simplified
            }
        }
        send(tag + " OK STORE completed");
    }

    private void handleSearch(String tag, String args) {
        if (state != State.SELECTED) { send(tag + " BAD Command not allowed in this state"); return; }
        StringBuilder results = new StringBuilder("* SEARCH");
        String upper = args.toUpperCase();
        for (int i = 1; i <= emails.size(); i++) {
            JSONObject mail = emails.get(i - 1);
            String content = mail.getString("body").toLowerCase();
            if (upper.equals("ALL")) results.append(" ").append(i);
            else if (upper.contains("UNSEEN")) { if (!mail.optBoolean("seen", false)) results.append(" ").append(i); }
        }
        send(results.toString());
        send(tag + " OK SEARCH completed");
    }

    private void handleList(String tag) {
        if (state == State.NON_AUTHENTICATED) { send(tag + " BAD Command not allowed in this state"); return; }
        send("* LIST (\\HasNoChildren) \"/\" \"INBOX\"");
        send(tag + " OK LIST completed");
    }

    private void handleClose(String tag) {
        if (state != State.SELECTED) { send(tag + " BAD Command not allowed in this state"); return; }
        state = State.AUTHENTICATED; emails.clear();
        send(tag + " OK CLOSE completed");
    }

    private List<Integer> parseSequence(String seq) {
        List<Integer> list = new ArrayList<>();
        try {
            for (String part : seq.split(",")) {
                if (part.contains(":")) {
                    String[] r = part.split(":");
                    int s = Integer.parseInt(r[0]), e = r[1].equals("*") ? emails.size() : Integer.parseInt(r[1]);
                    for (int i = s; i <= e; i++) list.add(i);
                } else list.add(Integer.parseInt(part.trim()));
            }
        } catch (Exception ignored) {}
        return list;
    }

    private void send(String msg) {
        out.print(msg + "\r\n"); out.flush();
        System.out.println("S: " + msg);
    }
}