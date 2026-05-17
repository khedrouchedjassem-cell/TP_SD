package org.example;
import org.example.rest.DBManager;
import org.json.JSONArray;
import org.json.JSONObject;
import java.sql.SQLException;
import java.io.*;
import java.net.*;
import java.util.*;

public class Pop3Server {
    private static final int PORT = 110;
    private ServerSocket serverSocket;
    private boolean running = false;

    public void startServer() {
        running = true;
        Thread t = new Thread(() -> {
            try {
                serverSocket = new ServerSocket(PORT);
                System.out.println("Serveur POP3 démarré sur le port " + PORT);
                while (running) {
                    Socket client = serverSocket.accept();
                    System.out.println("Connexion de " + client.getInetAddress().getHostAddress());
                    new Pop3Session(client).start();
                }
            } catch (IOException e) {
                if (running) System.err.println("Erreur POP3 : " + e.getMessage());
            }
        });
        t.setDaemon(true);
        t.start();
    }

    public void stopServer() {
        running = false;
        try { if (serverSocket != null) serverSocket.close(); } catch (IOException ignored) {}
        System.out.println("Serveur POP3 arrêté.");
    }
}

class Pop3Session extends Thread {
    private final Socket socket;
    private BufferedReader in;
    private PrintWriter out;
    private String username;
    private List<JSONObject> emails = new ArrayList<>();
    private List<Boolean> deletionFlags = new ArrayList<>();
    private boolean authenticated = false;
    private final DBManager db = new DBManager();

    public Pop3Session(Socket socket) {
        this.socket = socket;
    }

    @Override
    public void run() {
        try {
            in  = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new PrintWriter(socket.getOutputStream(), true);
            out.println("+OK POP3 server ready");
            String line;
            while ((line = in.readLine()) != null) {
                System.out.println("Received: " + line);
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
                    default: out.println("-ERR Unknown command"); break;
                }
            }
        } catch (IOException e) {
            System.err.println("Erreur session : " + e.getMessage());
        } finally {
            try { socket.close(); } catch (IOException ignored) {}
        }
    }

    private void handleUser(String arg) {
        username = arg;
        out.println("+OK User accepted");
    }

    private void handlePass(String arg) {
        if (username == null) { out.println("-ERR USER required first"); return; }
        try {
            if (db.authenticate(username, arg)) {
                authenticated = true;
                JSONArray arr = db.fetchEmails(username);
                emails = new ArrayList<>();
                deletionFlags = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    emails.add(arr.getJSONObject(i));
                    deletionFlags.add(false);
                }
                System.out.println("POP3 AUTH OK (DB) : " + username);
                out.println("+OK Password accepted");
            } else {
                System.out.println("POP3 AUTH FAIL (DB) : " + username);
                out.println("-ERR Authentication failed");
            }
        } catch (Exception e) {
            System.err.println("Erreur DB (PASS) : " + e.getMessage());
            out.println("-ERR Authentication server unavailable");
        }
    }

    private void handleStat() {
        if (!authenticated) { out.println("-ERR Authentication required"); return; }
        long size = 0; int count = 0;
        for (int i = 0; i < emails.size(); i++) {
            if (!deletionFlags.get(i)) {
                count++;
                size += emails.get(i).getString("body").length(); // Approximation
            }
        }
        out.println("+OK " + count + " " + size);
    }

    private void handleList(String arg) {
        if (!authenticated) { out.println("-ERR Authentication required"); return; }
        if (arg.isEmpty()) {
            int count = 0;
            for (int i = 0; i < emails.size(); i++) if (!deletionFlags.get(i)) count++;
            out.println("+OK " + count + " messages");
            for (int i = 0; i < emails.size(); i++) {
                if (!deletionFlags.get(i)) out.println((i+1) + " " + emails.get(i).getString("body").length());
            }
            out.println(".");
        } else {
            try {
                int idx = Integer.parseInt(arg.trim()) - 1;
                if (idx < 0 || idx >= emails.size() || deletionFlags.get(idx)) {
                    out.println("-ERR No such message"); return;
                }
                out.println("+OK " + (idx+1) + " " + emails.get(idx).getString("body").length());
            } catch (Exception e) { out.println("-ERR Invalid message number"); }
        }
    }

    private void handleUidl(String arg) {
        if (!authenticated) { out.println("-ERR Authentication required"); return; }
        if (arg.isEmpty()) {
            out.println("+OK");
            for (int i = 0; i < emails.size(); i++) {
                if (!deletionFlags.get(i)) out.println((i+1) + " msg_" + emails.get(i).getInt("id"));
            }
            out.println(".");
        } else {
            try {
                int idx = Integer.parseInt(arg.trim()) - 1;
                if (idx < 0 || idx >= emails.size() || deletionFlags.get(idx)) {
                    out.println("-ERR No such message"); return;
                }
                out.println("+OK " + (idx+1) + " msg_" + emails.get(idx).getInt("id"));
            } catch (Exception e) { out.println("-ERR Invalid message number"); }
        }
    }

    private void handleRetr(String arg) {
        if (!authenticated) { out.println("-ERR Authentication required"); return; }
        try {
            int idx = Integer.parseInt(arg.trim()) - 1;
            if (idx < 0 || idx >= emails.size() || deletionFlags.get(idx)) {
                out.println("-ERR No such message"); return;
            }
            JSONObject mail = emails.get(idx);
            String content = "From: " + mail.getString("sender") + "\r\n" +
                             "To: " + username + "\r\n" +
                             "Subject: " + mail.optString("subject", "(no subject)") + "\r\n" +
                             "Date: " + mail.optString("date", "") + "\r\n\r\n" +
                             mail.getString("body");
            out.println("+OK " + content.length() + " octets");
            for (String l : content.split("\r\n")) {
                if (l.startsWith(".")) out.println("." + l);
                else out.println(l);
            }
            out.println(".");
            // En POP3, RETR marque souvent comme lu
            db.markSeen(mail.getInt("id"), username);
        } catch (Exception e) { out.println("-ERR Invalid message number"); }
    }

    private void handleDele(String arg) {
        if (!authenticated) { out.println("-ERR Authentication required"); return; }
        try {
            int idx = Integer.parseInt(arg.trim()) - 1;
            if (idx < 0 || idx >= emails.size()) { out.println("-ERR No such message"); return; }
            if (deletionFlags.get(idx)) { out.println("-ERR Message already marked for deletion"); return; }
            deletionFlags.set(idx, true);
            out.println("+OK Message marked for deletion");
        } catch (Exception e) { out.println("-ERR Invalid message number"); }
    }

    private void handleRset() {
        if (!authenticated) { out.println("-ERR Authentication required"); return; }
        for (int i = 0; i < deletionFlags.size(); i++) deletionFlags.set(i, false);
        out.println("+OK Deletion marks reset");
    }

    private void handleQuit() {
        if (authenticated) {
            for (int i = 0; i < emails.size(); i++) {
                if (deletionFlags.get(i)) {
                    try {
                        db.deleteEmail(emails.get(i).getInt("id"), username);
                    } catch (SQLException ignored) {}
                }
            }
        }
        out.println("+OK POP3 server signing off");
    }
}