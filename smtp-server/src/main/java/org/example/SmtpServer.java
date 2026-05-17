package org.example;
import org.example.rest.DBManager;
import java.sql.SQLException;
import java.io.*;
import java.net.*;
import java.util.*;

public class SmtpServer {
    private static final int PORT = 25;
    private ServerSocket serverSocket;
    private boolean running = false;

    public void startServer() {
        running = true;
        Thread t = new Thread(() -> {
            try {
                serverSocket = new ServerSocket(PORT);
                System.out.println("Serveur SMTP démarré sur le port " + PORT);
                while (running) {
                    Socket client = serverSocket.accept();
                    System.out.println("Connexion de " + client.getInetAddress().getHostAddress());
                    new SmtpSession(client).start();
                }
            } catch (IOException e) {
                if (running) System.err.println("Erreur SMTP : " + e.getMessage());
            }
        });
        t.setDaemon(true);
        t.start();
    }

    public void stopServer() {
        running = false;
        try { if (serverSocket != null) serverSocket.close(); } catch (IOException ignored) {}
        System.out.println("Serveur SMTP arrêté.");
    }
}

class SmtpSession extends Thread {
    private enum SmtpState { CONNECTED, HELO_RECEIVED, MAIL_FROM_SET, RCPT_TO_SET, DATA_RECEIVING }
    private SmtpState state;
    private String sender = "";
    private List<String> recipients;
    private StringBuilder dataBuffer;
    private final DBManager db = new DBManager();

    private final Socket socket;
    private BufferedReader in;
    private PrintWriter out;

    public SmtpSession(Socket socket) {
        this.socket     = socket;
        this.state      = SmtpState.CONNECTED;
        this.recipients = new ArrayList<>();
        this.dataBuffer = new StringBuilder();
    }

    @Override
    public void run() {
        try {
            in  = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new PrintWriter(socket.getOutputStream(), true);
            out.println("220 smtp.example.com Service Ready");
            String line;
            while ((line = in.readLine()) != null) {
                System.out.println("Received: " + line);
                if (state == SmtpState.DATA_RECEIVING) {
                    if (line.equals(".")) {
                        storeEmailInDb(dataBuffer.toString());
                        resetTransaction();
                        out.println("250 OK: Message accepted for delivery");
                    } else {
                        if (line.startsWith(".")) line = line.substring(1);
                        dataBuffer.append(line).append("\r\n");
                    }
                    continue;
                }
                String command  = line.split(" ")[0].toUpperCase();
                String argument = line.indexOf(' ') > 0 ? line.substring(line.indexOf(' ')).trim() : "";
                switch (command) {
                    case "HELO": case "EHLO": resetTransaction(); out.println("250 Hello " + argument); break;
                    case "MAIL": resetTransaction(); handleMailFrom(argument); break;
                    case "RCPT": handleRcptTo(argument); break;
                    case "DATA": handleData(); break;
                    case "RSET": resetTransaction(); out.println("250 OK"); break;
                    case "NOOP": out.println("250 OK"); break;
                    case "QUIT": out.println("221 smtp.example.com Service closing transmission channel"); return;
                    default: out.println("500 Command unrecognized"); break;
                }
            }
        } catch (IOException e) { e.printStackTrace(); }
        finally { try { socket.close(); } catch (IOException ignored) {} }
    }

    private void resetTransaction() {
        state = SmtpState.HELO_RECEIVED;
        sender = "";
        recipients.clear();
        dataBuffer.setLength(0);
    }

    private void handleMailFrom(String arg) {
        if (!arg.toUpperCase().matches("^FROM:\\s*<[^>]+>$")) {
            out.println("501 Syntax error"); return;
        }
        String email = arg.substring(5).trim().replaceAll("[<>]", "").trim();
        String user  = email.split("@")[0];
        
        try {
            if (!db.userExists(user)) {
                System.out.println("SMTP : expéditeur inconnu (DB) : " + user);
                out.println("550 User unknown");
                return;
            }
        } catch (SQLException e) {
            out.println("451 Internal server error");
            return;
        }
        System.out.println("SMTP AUTH OK (DB) : " + user);
        
        sender = email;
        state  = SmtpState.MAIL_FROM_SET;
        out.println("250 OK");
    }

    private void handleRcptTo(String arg) {
        if (state != SmtpState.MAIL_FROM_SET && state != SmtpState.RCPT_TO_SET) {
            out.println("503 Bad sequence"); return;
        }
        if (!arg.toUpperCase().startsWith("TO:")) {
            out.println("501 Syntax error"); return;
        }
        String email = arg.substring(3).trim().replaceAll("[<>]", "").trim();
        recipients.add(email);
        state = SmtpState.RCPT_TO_SET;
        out.println("250 OK");
    }

    private void handleData() {
        if (state != SmtpState.RCPT_TO_SET) {
            out.println("503 Bad sequence"); return;
        }
        state = SmtpState.DATA_RECEIVING;
        out.println("354 Start mail input; end with <CRLF>.<CRLF>");
    }

    private void storeEmailInDb(String data) {
        String senderUser = sender.split("@")[0];
        List<String> destUsers = new ArrayList<>();
        for (String r : recipients) destUsers.add(r.split("@")[0]);

        // Simple subject extraction or default
        String subject = "(no subject)";
        if (data.toLowerCase().contains("subject:")) {
            try {
                int start = data.toLowerCase().indexOf("subject:") + 8;
                int end = data.indexOf("\n", start);
                subject = data.substring(start, end).trim();
            } catch (Exception ignored) {}
        }

        try {
            boolean ok = db.storeEmail(senderUser, destUsers, subject, data);
            if (ok) {
                System.out.println("Email stocké via DBManager pour " + recipients);
            } else {
                System.err.println("Erreur stockage via DBManager");
            }
        } catch (SQLException e) {
            System.err.println("Erreur SQL stockage : " + e.getMessage());
        }
    }
}