package org.example.loadtest;

import com.sun.net.httpserver.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/**
 * Very lightweight HTTP server exposing two endpoints used by the load‑test client.
 *   POST   /emails   – stores a dummy email (in‑memory list).
 *   GET    /emails?recipient=xyz – returns all stored emails for that recipient.
 *
 * This server is deliberately simple – it does not persist data and is intended
 * solely for stress‑testing the API handling logic without any load‑balancer.
 */
public class SimpleApiServer {
    private static final int PORT = 8080;
    private static final List<JSONObject> EMAIL_STORE = Collections.synchronizedList(new ArrayList<>());

    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : PORT;
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api/emails", new EmailsHandler());
        server.setExecutor(Executors.newFixedThreadPool(16)); // handle concurrent requests
        server.start();
        System.out.println("Simple API server started on http://localhost:" + port);
    }

    static class EmailsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String method = exchange.getRequestMethod();
            URI uri = exchange.getRequestURI();
            if ("POST".equalsIgnoreCase(method)) {
                handlePost(exchange);
            } else if ("GET".equalsIgnoreCase(method)) {
                handleGet(exchange);
            } else {
                sendResponse(exchange, 405, "{\"error\":\"Method Not Allowed\"}");
            }
        }

        private void handlePost(HttpExchange exchange) throws IOException {
            InputStream is = exchange.getRequestBody();
            String body = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            JSONObject email = new JSONObject(body);
            EMAIL_STORE.add(email);
            sendResponse(exchange, 200, "{\"success\":true}");
        }

        private void handleGet(HttpExchange exchange) throws IOException {
            String query = exchange.getRequestURI().getQuery();
            Map<String, String> params = queryToMap(query);
            String recipient = params.getOrDefault("recipient", "");
            JSONArray result = new JSONArray();
            synchronized (EMAIL_STORE) {
                for (JSONObject e : EMAIL_STORE) {
                    JSONArray recs = e.optJSONArray("recipients");
                    if (recs != null) {
                        for (int i = 0; i < recs.length(); i++) {
                            if (recipient.equals(recs.getString(i))) {
                                result.put(e);
                                break;
                            }
                        }
                    }
                }
            }
            sendResponse(exchange, 200, result.toString());
        }
    }

    private static void sendResponse(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static Map<String, String> queryToMap(String query) {
        Map<String, String> result = new HashMap<>();
        if (query == null) return result;
        for (String param : query.split("&")) {
            String[] entry = param.split("=");
            if (entry.length > 1) {
                result.put(URLDecoder.decode(entry[0], StandardCharsets.UTF_8),
                        URLDecoder.decode(entry[1], StandardCharsets.UTF_8));
            }
        }
        return result;
    }
}
