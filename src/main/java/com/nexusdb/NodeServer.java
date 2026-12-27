package com.nexusdb;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class NodeServer {

    private final NodeConfig config;

    private HttpServer server;
    private NexusRaftClient client;
    private ExecutorService executor;

    public NodeServer(NodeConfig config) {
        this.config = config;
    }

    public void start() throws Exception {

        // Connect HTTP API with Raft cluster
        client = new NexusRaftClient();

        server = HttpServer.create(
                new InetSocketAddress(
                        config.host(),
                        config.apiPort()
                ),
                0
        );

        server.createContext("/health", this::healthCheck);

        server.createContext("/kv", this::handleKeyValue);

        executor = Executors.newFixedThreadPool(4);

        server.setExecutor(executor);

        server.start();

        System.out.println(
                config.nodeId()
                        + " HTTP API started on port "
                        + config.apiPort()
        );

        System.out.println(
                "Connected to NEXUS DB Raft Cluster"
        );
    }

    // Health Check API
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

    // Key Value API
    private void handleKeyValue(HttpExchange exchange)
            throws IOException {

        try {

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

            String method = exchange.getRequestMethod();

            switch (method) {

                case "GET" -> {

                    String result;

                    synchronized (client) {
                        result = client.get(key);
                    }

                    if (result == null
                            || "NOT_FOUND".equals(result)) {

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
                                result,
                                "text/plain"
                        );
                    }
                }

                case "PUT" -> {

                    String value = new String(
                            exchange.getRequestBody().readAllBytes(),
                            StandardCharsets.UTF_8
                    );

                    String result;

                    synchronized (client) {
                        result = client.put(key, value);
                    }

                    sendResponse(
                            exchange,
                            200,
                            result,
                            "text/plain"
                    );
                }

                case "DELETE" -> {

                    String result;

                    synchronized (client) {
                        result = client.delete(key);
                    }

                    sendResponse(
                            exchange,
                            200,
                            result,
                            "text/plain"
                    );
                }

                default -> sendResponse(
                        exchange,
                        405,
                        "Method not allowed",
                        "text/plain"
                );
            }

        } catch (Exception e) {

            e.printStackTrace();

            sendResponse(
                    exchange,
                    500,
                    "API Error: " + e.getMessage(),
                    "text/plain"
            );
        }
    }

    // HTTP Response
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

        exchange.sendResponseHeaders(
                status,
                responseBytes.length
        );

        try (var output = exchange.getResponseBody()) {
            output.write(responseBytes);
        }
    }

    // Stop HTTP Server
    public void stop() {

        if (server != null) {
            server.stop(0);
        }

        if (executor != null) {
            executor.shutdownNow();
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