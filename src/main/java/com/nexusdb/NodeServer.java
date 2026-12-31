
package com.nexusdb;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class NodeServer {

    private static final int WORKER_THREADS = 8;
    private static final int QUEUE_CAPACITY = 256;
    private static final int MAX_REQUEST_BYTES = 1024 * 1024;
    private static final int MAX_IN_FLIGHT = 256;

    private final NodeConfig config;

    private final Semaphore inFlight =
            new Semaphore(MAX_IN_FLIGHT);

    private volatile boolean running = false;

    private HttpServer server;
    private NexusRaftClient client;
    private ExecutorService executor;

    public NodeServer(NodeConfig config) {
        this.config = config;
    }

    public void start() throws Exception {

        client = new NexusRaftClient();

        server = HttpServer.create(
                new InetSocketAddress(
                        config.host(),
                        config.apiPort()
                ),
                128
        );

        server.createContext("/health", this::healthCheck);
        server.createContext("/kv", this::handleKeyValue);

        AtomicInteger threadNumber = new AtomicInteger(1);

        ThreadFactory threadFactory = task -> {
            Thread thread = new Thread(
                    task,
                    config.nodeId() + "-http-worker-"
                            + threadNumber.getAndIncrement()
            );

            thread.setDaemon(false);
            return thread;
        };

        executor = new ThreadPoolExecutor(
                WORKER_THREADS,
                WORKER_THREADS,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(QUEUE_CAPACITY),
                threadFactory,
                new ThreadPoolExecutor.CallerRunsPolicy()
        );

        server.setExecutor(executor);
        server.start();

        running = true;

        System.out.println(
                config.nodeId()
                        + " HTTP API started on port "
                        + config.apiPort()
        );

        System.out.println(
                "HTTP workers: " + WORKER_THREADS
                        + " | Queue: " + QUEUE_CAPACITY
                        + " | Max in-flight: " + MAX_IN_FLIGHT
        );
    }

    private void healthCheck(HttpExchange exchange)
            throws IOException {

        String response = """
                {
                    "nodeId": "%s",
                    "status": "UP",
                    "apiPort": %d,
                    "storage": "RAFT_CONNECTED"
                }
                """.formatted(
                config.nodeId(),
                config.apiPort()
        );

        sendResponse(
                exchange,
                200,
                response,
                "application/json"
        );
    }

    private void handleKeyValue(HttpExchange exchange)
            throws IOException {

        if (!running) {
            sendResponse(
                    exchange,
                    503,
                    "Node is shutting down",
                    "text/plain"
            );
            return;
        }

        String method = exchange.getRequestMethod();

        if (!method.equals("GET")
                && !method.equals("PUT")
                && !method.equals("DELETE")) {

            sendResponse(
                    exchange,
                    405,
                    "Method not allowed",
                    "text/plain"
            );
            return;
        }

        String query = exchange.getRequestURI().getRawQuery();

        if (query == null || !query.startsWith("key=")) {
            sendResponse(
                    exchange,
                    400,
                    "Missing key parameter",
                    "text/plain"
            );
            return;
        }

        String key = URLDecoder.decode(
                query.substring(4),
                StandardCharsets.UTF_8
        );

        if (key.isBlank()) {
            sendResponse(
                    exchange,
                    400,
                    "Key cannot be empty",
                    "text/plain"
            );
            return;
        }

        String value = null;

        if (method.equals("PUT")) {

            byte[] body = exchange.getRequestBody()
                    .readNBytes(MAX_REQUEST_BYTES + 1);

            if (body.length > MAX_REQUEST_BYTES) {
                sendResponse(
                        exchange,
                        413,
                        "Request body too large. Maximum: 1 MB",
                        "text/plain"
                );
                return;
            }

            value = new String(
                    body,
                    StandardCharsets.UTF_8
            );
        }

        if (!inFlight.tryAcquire()) {
            sendResponse(
                    exchange,
                    503,
                    "Server busy. Retry later.",
                    "text/plain"
            );
            return;
        }

        try {

            CompletableFuture<String> future;

            switch (method) {

                case "GET" ->
                        future = client.getAsync(key);

                case "PUT" ->
                        future = client.putAsync(key, value);

                case "DELETE" ->
                        future = client.deleteAsync(key);

                default -> throw new IllegalStateException(
                        "Unsupported method"
                );
            }

            future.whenComplete((result, error) -> {

                try {

                    if (error != null) {

                        System.err.println(
                                config.nodeId()
                                        + " Async API error: "
                                        + error.getClass().getSimpleName()
                        );

                        sendResponse(
                                exchange,
                                500,
                                "Raft operation failed",
                                "text/plain"
                        );

                        return;
                    }

                    if (method.equals("GET")
                            && (result == null
                            || "NOT_FOUND".equals(result))) {

                        sendResponse(
                                exchange,
                                404,
                                "Key not found",
                                "text/plain"
                        );

                    } else {

                        sendResponse(
                                exchange,
                                200,
                                result == null ? "" : result,
                                "text/plain"
                        );
                    }

                } catch (IOException e) {

                    System.err.println(
                            config.nodeId()
                                    + " Response error: "
                                    + e.getMessage()
                    );

                    exchange.close();

                } finally {
                    inFlight.release();
                }
            });

        } catch (Exception e) {

            inFlight.release();

            sendResponse(
                    exchange,
                    500,
                    "Unable to submit Raft request",
                    "text/plain"
            );
        }
    }

    private void sendResponse(
            HttpExchange exchange,
            int status,
            String response,
            String contentType
    ) throws IOException {

        byte[] responseBytes =
                response.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type",
                contentType + "; charset=UTF-8"
        );

        exchange.getResponseHeaders().set(
                "Cache-Control",
                "no-store"
        );

        exchange.sendResponseHeaders(
                status,
                responseBytes.length
        );

        try (var output = exchange.getResponseBody()) {
            output.write(responseBytes);
        }
    }

    public void stop() {

        running = false;

        if (server != null) {
            server.stop(1);
        }

        if (executor != null) {

            executor.shutdown();

            try {

                if (!executor.awaitTermination(
                        10,
                        TimeUnit.SECONDS
                )) {
                    executor.shutdownNow();
                }

            } catch (InterruptedException e) {

                executor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }

        if (client != null) {

            try {
                client.close();

            } catch (Exception e) {

                System.err.println(
                        "Raft client shutdown error: "
                                + e.getMessage()
                );
            }
        }

        System.out.println(
                config.nodeId() + " HTTP API stopped."
        );
    }
}
