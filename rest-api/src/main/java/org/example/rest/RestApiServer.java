package org.example.rest;

import com.sun.net.httpserver.*;
import org.json.*;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.Executors;

/**
 * Serveur REST API — port 8080
 * Remplace le serveur RMI pour l'authentification et la gestion des emails.
 *
 *  Routes :
 *   POST   /api/auth/login
 *   GET    /api/users
 *   POST   /api/users
 *   GET    /api/users/{username}/exists
 *   PUT    /api/users/{username}
 *   DELETE /api/users/{username}
 *   POST   /api/emails
 *   GET    /api/emails?recipient={username}
 *   PUT    /api/emails/{id}/seen?recipient={username}
 *   DELETE /api/emails/{id}?recipient={username}
 */
public class RestApiServer {

    public static final int PORT = 8080;

    private HttpServer server;
    private final DBManager db = new DBManager();

    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(PORT), 0);
        server.createContext("/api", new ApiDispatcher());
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        System.out.println("[REST] Serveur REST démarré sur le port " + PORT);
    }

    public void stop() {
        if (server != null) { server.stop(0); System.out.println("[REST] Serveur arrêté."); }
    }

    // ──────────────────────────────────────────────────────────────────────────
    //  Dispatcher principal
    // ──────────────────────────────────────────────────────────────────────────
    class ApiDispatcher implements HttpHandler {

        @Override
        public void handle(HttpExchange ex) throws IOException {
            String path   = ex.getRequestURI().getPath();
            String method = ex.getRequestMethod();
            // CORS permissive for dev
            ex.getResponseHeaders().add("Access-Control-Allow-Origin", "*");

            String response;
            int status = 200;
            try {
                response = dispatch(ex, path, method);
            } catch (Exception e) {
                response = new JSONObject().put("error", e.getMessage()).toString();
                status   = 500;
                System.err.println("[REST] Erreur " + method + " " + path + " : " + e.getMessage());
            }

            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            ex.sendResponseHeaders(status, bytes.length);
            try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
        }

        private String dispatch(HttpExchange ex, String path, String method) throws Exception {

            // ── Auth ────────────────────────────────────────────────────────
            if (path.equals("/api/auth/login") && method.equals("POST"))
                return authLogin(ex);

            // ── Users ───────────────────────────────────────────────────────
            if (path.equals("/api/users")) {
                if (method.equals("GET"))  return listUsers();
                if (method.equals("POST")) return createUser(ex);
            }
            if (path.matches("/api/users/[^/]+/exists") && method.equals("GET"))
                return userExists(seg(path, 3));

            if (path.matches("/api/users/[^/]+")) {
                String username = decode(seg(path, 3));
                if (method.equals("PUT"))    return updateUser(ex, username);
                if (method.equals("DELETE")) return deleteUser(username);
            }

            // ── Emails ──────────────────────────────────────────────────────
            if (path.equals("/api/emails")) {
                if (method.equals("POST")) return storeEmail(ex);
                if (method.equals("GET"))  return fetchEmails(qp(ex, "recipient"));
            }
            if (path.matches("/api/emails/\\d+/seen") && method.equals("PUT"))
                return markSeen(Integer.parseInt(seg(path, 3)), qp(ex, "recipient"));

            if (path.matches("/api/emails/\\d+") && method.equals("DELETE"))
                return deleteEmail(Integer.parseInt(seg(path, 3)), qp(ex, "recipient"));

            return new JSONObject().put("error", "Route inconnue : " + method + " " + path).toString();
        }

        // ── Helpers ─────────────────────────────────────────────────────────

        private String body(HttpExchange ex) throws IOException {
            return new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        }

        /** Renvoie le segment[index] d'un path splitté sur '/'. */
        private String seg(String path, int index) {
            return path.split("/")[index];
        }

        private String decode(String s) {
            return URLDecoder.decode(s, StandardCharsets.UTF_8);
        }

        /** Lit un query-param. Exemple: /api/emails?recipient=alice → "alice" */
        private String qp(HttpExchange ex, String key) {
            String query = ex.getRequestURI().getQuery();
            if (query == null) return null;
            for (String part : query.split("&")) {
                String[] kv = part.split("=", 2);
                if (kv.length == 2 && kv[0].equals(key))
                    return URLDecoder.decode(kv[1], StandardCharsets.UTF_8);
            }
            return null;
        }

        private String ok(boolean v) { return new JSONObject().put("success", v).toString(); }

        // ── Handlers Auth ────────────────────────────────────────────────────

        private String authLogin(HttpExchange ex) throws Exception {
            JSONObject req = new JSONObject(body(ex));
            boolean ok = db.authenticate(req.getString("username"), req.getString("password"));
            System.out.println("[REST] LOGIN " + req.optString("username") + " → " + (ok ? "OK" : "FAIL"));
            return ok(ok);
        }

        // ── Handlers Users ───────────────────────────────────────────────────

        private String listUsers() throws Exception {
            return db.listUsers().toString();
        }

        private String createUser(HttpExchange ex) throws Exception {
            JSONObject req = new JSONObject(body(ex));
            String username = req.getString("username");
            boolean exists = db.userExists(username);
            if (exists) {
                System.out.println("[REST] CREATE USER '" + username + "' → FAILED: Already exists");
                return ok(false);
            }
            boolean ok = db.createUser(username, req.getString("password"));
            System.out.println("[REST] CREATE USER '" + username + "' → SUCCESS: " + ok);
            return ok(ok);
        }

        private String userExists(String username) throws Exception {
            return new JSONObject().put("exists", db.userExists(decode(username))).toString();
        }

        private String updateUser(HttpExchange ex, String username) throws Exception {
            JSONObject req = new JSONObject(body(ex));
            boolean ok = db.updateUser(username, req.getString("password"));
            return ok(ok);
        }

        private String deleteUser(String username) throws Exception {
            return ok(db.deleteUser(username));
        }

        // ── Handlers Emails ──────────────────────────────────────────────────

        private String storeEmail(HttpExchange ex) throws Exception {
            JSONObject req   = new JSONObject(body(ex));
            String sender    = req.getString("sender");
            JSONArray rArray = req.getJSONArray("recipients");
            String subject   = req.optString("subject", "(no subject)");
            String emailBody = req.optString("body", "");

            List<String> recipients = new ArrayList<>();
            for (int i = 0; i < rArray.length(); i++) recipients.add(rArray.getString(i));

            boolean ok = db.storeEmail(sender, recipients, subject, emailBody);
            System.out.println("[REST] STORE EMAIL from=" + sender + " to=" + recipients + " → " + ok);
            return ok(ok);
        }

        private String fetchEmails(String recipient) throws Exception {
            if (recipient == null) return new JSONArray().toString();
            return db.fetchEmails(recipient).toString();
        }

        private String markSeen(int emailId, String recipient) throws Exception {
            if (recipient == null) return ok(false);
            return ok(db.markSeen(emailId, recipient));
        }

        private String deleteEmail(int emailId, String recipient) throws Exception {
            if (recipient == null) return ok(false);
            return ok(db.deleteEmail(emailId, recipient));
        }
    }

    public static void main(String[] args) throws IOException {
        new RestApiServer().start();
    }
}
