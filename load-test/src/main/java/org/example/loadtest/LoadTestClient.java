package org.example.loadtest;

import org.example.rest.RestApiClient;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

/**
 * Simple load‑test client that simulates a DoS attack on the REST API.
 * It creates a fixed number of threads (8) and, for each thread, sends a
 * configurable number of requests (N) to the two API endpoints:
 *   • POST /emails  – stores a dummy email
 *   • GET  /emails?recipient=… – fetches emails for a dummy recipient
 *
 * The client records the total time taken and prints basic statistics.
 */
public class LoadTestClient {
    private static final int THREAD_COUNT = 8; // number of concurrent client threads

    public static void main(String[] args) throws InterruptedException {
        // Pointer vers le LoadBalancer (port 9090) au lieu du REST API direct (port 8080)
        RestApiClient.setBaseUrl("http://localhost:9090/api");
        int n = args.length > 0 ? Integer.parseInt(args[0]) : 10;
        System.out.println("Starting load test with " + THREAD_COUNT + " threads, each sending " + n + " requests per endpoint.");

        ExecutorService executor = Executors.newFixedThreadPool(THREAD_COUNT);
        List<Future<Long>> futures = new ArrayList<>();
        long start = System.nanoTime();
        for (int i = 0; i < THREAD_COUNT; i++) {
            futures.add(executor.submit(new ClientWorker(i, n)));
        }
        // Await completion and sum durations
        long totalDurationNs = 0;
        for (Future<Long> f : futures) {
            try { totalDurationNs += f.get(); } catch (Exception e) { e.printStackTrace(); }
        }
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        executor.shutdown();
        System.out.println("Load test completed in " + elapsedMs + " ms.");
        System.out.println("Average thread work time: " + (totalDurationNs / 1_000_000 / THREAD_COUNT) + " ms.");
    }

    /**
     * Worker that performs N POST and N GET calls sequentially.
     */
    private static class ClientWorker implements Callable<Long> {
        private final int id;
        private final int requestCount;
        private final String dummyRecipient;

        ClientWorker(int id, int requestCount) {
            this.id = id;
            this.requestCount = requestCount;
            this.dummyRecipient = "user" + id + "@example.com";
        }

        @Override
        public Long call() {
            long threadStart = System.nanoTime();
            for (int i = 0; i < requestCount; i++) {
                // POST – store a dummy email
                RestApiClient.storeEmail("sender" + i + "@example.com",
                        List.of(dummyRecipient),
                        "Test subject " + i,
                        "Body of test message " + i);
                // GET – fetch emails for the dummy recipient
                RestApiClient.fetchEmails(dummyRecipient);
            }
            return System.nanoTime() - threadStart;
        }
    }
}
