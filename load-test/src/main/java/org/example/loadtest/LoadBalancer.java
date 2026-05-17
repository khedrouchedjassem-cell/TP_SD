package org.example.loadtest;

import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class LoadBalancer {
    private static final int PORT = 9090;
    private static final String[] BACKENDS = {"http://localhost:8081", "http://localhost:8082", "http://localhost:8083"};
    private static final AtomicInteger COUNTER = new AtomicInteger(0);
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(java.time.Duration.ofSeconds(5))
            .executor(Executors.newCachedThreadPool())
            .build();

    public static void main(String[] args) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);
        server.createContext("/", exchange -> {
            String backend = BACKENDS[COUNTER.getAndIncrement() % BACKENDS.length];
            String url = backend + exchange.getRequestURI().toString();
            
            try {
                byte[] body = exchange.getRequestBody().readAllBytes();
                HttpRequest.Builder rb = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .method(exchange.getRequestMethod(), body.length > 0 ? 
                                HttpRequest.BodyPublishers.ofByteArray(body) : 
                                HttpRequest.BodyPublishers.noBody());

                // Copy relevant headers
                List<String> contentType = exchange.getRequestHeaders().get("Content-Type");
                if (contentType != null) rb.header("Content-Type", contentType.get(0));

                HttpResponse<byte[]> res = CLIENT.send(rb.build(), HttpResponse.BodyHandlers.ofByteArray());
                
                // Copy response headers
                res.headers().map().forEach((k, v) -> {
                    if (!k.equalsIgnoreCase("Transfer-Encoding") && !k.equalsIgnoreCase("Content-Length")) {
                        exchange.getResponseHeaders().put(k, v);
                    }
                });

                exchange.sendResponseHeaders(res.statusCode(), res.body().length > 0 ? res.body().length : -1);
                if (res.body().length > 0) {
                    try (OutputStream os = exchange.getResponseBody()) {
                        os.write(res.body());
                    }
                } else {
                    exchange.getResponseBody().close();
                }
            } catch (Exception e) {
                String err = "{\"error\":\"" + e.getMessage() + "\"}";
                byte[] eb = err.getBytes();
                exchange.sendResponseHeaders(502, eb.length);
                try (OutputStream os = exchange.getResponseBody()) { os.write(eb); }
            }
        });
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        System.out.println("Load Balancer started on port " + PORT);
    }
}
