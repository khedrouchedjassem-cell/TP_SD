package org.example.rest;

import org.json.*;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Client HTTP léger pour appeler le serveur REST API.
 * Utilisé par SMTP, POP3, IMAP et le GUI admin.
 */
public class RestApiClient {

    private static String BASE_URL = "http://localhost:8080/api";
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    public static void setBaseUrl(String url) { BASE_URL = url; }

    // ── HTTP helpers ──────────────────────────────────────────

    private static String get(String path) throws Exception {
        return HTTP.send(
            HttpRequest.newBuilder(URI.create(BASE_URL + path)).GET().build(),
            BodyHandlers.ofString()
        ).body();
    }

    private static String post(String path, String json) throws Exception {
        return HTTP.send(
            HttpRequest.newBuilder(URI.create(BASE_URL + path))
                .POST(BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                .header("Content-Type", "application/json").build(),
            BodyHandlers.ofString()
        ).body();
    }

    private static String put(String path, String json) throws Exception {
        HttpRequest.BodyPublisher bp = (json == null)
            ? BodyPublishers.noBody()
            : BodyPublishers.ofString(json, StandardCharsets.UTF_8);
        return HTTP.send(
            HttpRequest.newBuilder(URI.create(BASE_URL + path))
                .PUT(bp).header("Content-Type", "application/json").build(),
            BodyHandlers.ofString()
        ).body();
    }

    private static String delete(String path) throws Exception {
        return HTTP.send(
            HttpRequest.newBuilder(URI.create(BASE_URL + path)).DELETE().build(),
            BodyHandlers.ofString()
        ).body();
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    // ── Authentification ──────────────────────────────────────

    public static boolean authenticate(String user, String pass) {
        try {
            JSONObject b = new JSONObject().put("username", user).put("password", pass);
            return new JSONObject(post("/auth/login", b.toString())).optBoolean("success");
        } catch (Exception e) { System.err.println("[API] authenticate: " + e.getMessage()); return false; }
    }

    // ── Utilisateurs ─────────────────────────────────────────

    public static boolean userExists(String username) {
        try {
            return new JSONObject(get("/users/" + enc(username) + "/exists")).optBoolean("exists");
        } catch (Exception e) { System.err.println("[API] userExists: " + e.getMessage()); return false; }
    }

    public static JSONArray listUsers() {
        try { return new JSONArray(get("/users")); }
        catch (Exception e) { System.err.println("[API] listUsers: " + e.getMessage()); return new JSONArray(); }
    }

    public static boolean createUser(String username, String password) {
        try {
            JSONObject b = new JSONObject().put("username", username).put("password", password);
            return new JSONObject(post("/users", b.toString())).optBoolean("success");
        } catch (Exception e) { System.err.println("[API] createUser: " + e.getMessage()); return false; }
    }

    public static boolean updateUser(String username, String password) {
        try {
            JSONObject b = new JSONObject().put("password", password);
            return new JSONObject(put("/users/" + enc(username), b.toString())).optBoolean("success");
        } catch (Exception e) { System.err.println("[API] updateUser: " + e.getMessage()); return false; }
    }

    public static boolean deleteUser(String username) {
        try {
            return new JSONObject(delete("/users/" + enc(username))).optBoolean("success");
        } catch (Exception e) { System.err.println("[API] deleteUser: " + e.getMessage()); return false; }
    }

    // ── Emails ───────────────────────────────────────────────

    public static boolean storeEmail(String sender, List<String> recipients,
                                      String subject, String body) {
        try {
            JSONObject b = new JSONObject()
                .put("sender", sender)
                .put("recipients", new JSONArray(recipients))
                .put("subject", subject)
                .put("body", body);
            return new JSONObject(post("/emails", b.toString())).optBoolean("success");
        } catch (Exception e) { System.err.println("[API] storeEmail: " + e.getMessage()); return false; }
    }

    public static JSONArray fetchEmails(String recipient) {
        try { return new JSONArray(get("/emails?recipient=" + enc(recipient))); }
        catch (Exception e) { System.err.println("[API] fetchEmails: " + e.getMessage()); return new JSONArray(); }
    }

    public static boolean deleteEmail(int emailId, String recipient) {
        try {
            return new JSONObject(delete("/emails/" + emailId + "?recipient=" + enc(recipient)))
                .optBoolean("success");
        } catch (Exception e) { System.err.println("[API] deleteEmail: " + e.getMessage()); return false; }
    }

    public static boolean markSeen(int emailId, String recipient) {
        try {
            return new JSONObject(put("/emails/" + emailId + "/seen?recipient=" + enc(recipient), null))
                .optBoolean("success");
        } catch (Exception e) { System.err.println("[API] markSeen: " + e.getMessage()); return false; }
    }
}
