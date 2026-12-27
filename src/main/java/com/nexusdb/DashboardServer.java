
package com.nexusdb;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

public class DashboardServer implements AutoCloseable {

    private final int port;
    private final Supplier<String> clusterStatusSupplier;

    private HttpServer server;
    private ExecutorService executor;

    public DashboardServer(int port, Supplier<String> clusterStatusSupplier) {
        this.port = port;
        this.clusterStatusSupplier = clusterStatusSupplier;
    }

    public void start() throws IOException {

        // Bind to all network interfaces for Docker access.
        server = HttpServer.create(
                new InetSocketAddress("0.0.0.0", port),
                0
        );

        server.createContext("/", this::handleDashboard);
        server.createContext("/api/cluster", this::handleClusterStatus);

        executor = Executors.newFixedThreadPool(4);
        server.setExecutor(executor);

        server.start();

        System.out.println(
                "NEXUS DB Dashboard Started: http://0.0.0.0:" + port
        );
    }

    private void handleDashboard(HttpExchange exchange)
            throws IOException {

        if (!"GET".equals(exchange.getRequestMethod())) {
            sendResponse(
                    exchange,
                    405,
                    "Method not allowed",
                    "text/plain; charset=UTF-8"
            );
            return;
        }

        String html = """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport"
                          content="width=device-width, initial-scale=1.0">

                    <title>NEXUS DB Dashboard</title>

                    <style>
                        * {
                            box-sizing: border-box;
                        }

                        body {
                            margin: 0;
                            padding: 30px;
                            font-family: Arial, sans-serif;
                            background: #101827;
                            color: #f1f5f9;
                        }

                        header {
                            margin-bottom: 30px;
                        }

                        h1 {
                            margin-bottom: 8px;
                            color: #38bdf8;
                        }

                        .subtitle {
                            color: #94a3b8;
                        }

                        .cards {
                            display: grid;
                            grid-template-columns:
                                repeat(auto-fit, minmax(180px, 1fr));
                            gap: 18px;
                            margin-bottom: 30px;
                        }

                        .card {
                            background: #1e293b;
                            padding: 24px;
                            border-radius: 12px;
                            border: 1px solid #334155;
                        }

                        .card h3 {
                            color: #94a3b8;
                            margin-top: 0;
                        }

                        .number {
                            font-size: 30px;
                            font-weight: bold;
                        }

                        .panel {
                            background: #1e293b;
                            padding: 24px;
                            border-radius: 12px;
                            border: 1px solid #334155;
                        }

                        table {
                            width: 100%;
                            border-collapse: collapse;
                            margin-top: 15px;
                        }

                        th, td {
                            padding: 15px;
                            text-align: left;
                            border-bottom: 1px solid #334155;
                        }

                        th {
                            color: #38bdf8;
                        }

                        .leader {
                            color: #4ade80;
                            font-weight: bold;
                        }

                        .follower {
                            color: #facc15;
                            font-weight: bold;
                        }

                        .offline {
                            color: #f87171;
                            font-weight: bold;
                        }

                        #updated {
                            margin-top: 20px;
                            color: #94a3b8;
                        }

                        @media(max-width: 600px) {
                            body {
                                padding: 15px;
                            }

                            .panel {
                                overflow-x: auto;
                            }
                        }
                    </style>
                </head>

                <body>

                    <header>
                        <h1>NEXUS DB</h1>
                        <div class="subtitle">
                            Distributed Database Monitoring Dashboard
                        </div>
                    </header>

                    <section class="cards">

                        <div class="card">
                            <h3>Total Nodes</h3>
                            <div class="number" id="totalNodes">0</div>
                        </div>

                        <div class="card">
                            <h3>Active Nodes</h3>
                            <div class="number" id="activeNodes">0</div>
                        </div>

                        <div class="card">
                            <h3>Cluster Status</h3>
                            <div class="number" id="clusterStatus">Loading</div>
                        </div>

                        <div class="card">
                            <h3>Leader</h3>
                            <div class="number" id="leader">Loading</div>
                        </div>

                    </section>

                    <section class="panel">

                        <h2>Cluster Nodes</h2>

                        <table>
                            <thead>
                                <tr>
                                    <th>Node ID</th>
                                    <th>Role</th>
                                    <th>Leader</th>
                                    <th>Status</th>
                                </tr>
                            </thead>

                            <tbody id="nodeTable">
                                <tr>
                                    <td colspan="4">Loading nodes...</td>
                                </tr>
                            </tbody>
                        </table>

                        <div id="updated">
                            Waiting for cluster data...
                        </div>

                    </section>

                    <script>
                        async function loadCluster() {

                            try {
                                const response =
                                    await fetch("/api/cluster");

                                if (!response.ok) {
                                    throw new Error("API request failed");
                                }

                                const data = await response.json();

                                document.getElementById("totalNodes")
                                    .textContent = data.totalNodes;

                                document.getElementById("activeNodes")
                                    .textContent = data.activeNodes;

                                document.getElementById("clusterStatus")
                                    .textContent = data.clusterStatus;

                                document.getElementById("leader")
                                    .textContent = data.leader || "Unknown";

                                const table =
                                    document.getElementById("nodeTable");

                                table.innerHTML = "";

                                data.nodes.forEach(node => {

                                    const row =
                                        document.createElement("tr");

                                    const roleClass =
                                        node.role === "LEADER"
                                        ? "leader"
                                        : "follower";

                                    const statusClass =
                                        node.ready
                                        ? "leader"
                                        : "offline";

                                    row.innerHTML = `
                                        <td>${node.nodeId}</td>
                                        <td class="${roleClass}">
                                            ${node.role}
                                        </td>
                                        <td>${node.leader || "Unknown"}</td>
                                        <td class="${statusClass}">
                                            ${node.ready ? "UP" : "DOWN"}
                                        </td>
                                    `;

                                    table.appendChild(row);
                                });

                                document.getElementById("updated")
                                    .textContent =
                                    "Last updated: " +
                                    new Date().toLocaleTimeString();

                            } catch (error) {

                                document.getElementById("clusterStatus")
                                    .textContent = "ERROR";

                                document.getElementById("updated")
                                    .textContent =
                                    "Unable to connect to cluster API.";
                            }
                        }

                        loadCluster();
                        setInterval(loadCluster, 3000);
                    </script>

                </body>
                </html>
                """;

        sendResponse(
                exchange,
                200,
                html,
                "text/html; charset=UTF-8"
        );
    }

    private void handleClusterStatus(HttpExchange exchange)
            throws IOException {

        if (!"GET".equals(exchange.getRequestMethod())) {
            sendResponse(
                    exchange,
                    405,
                    "Method not allowed",
                    "text/plain; charset=UTF-8"
            );
            return;
        }

        try {
            String json = clusterStatusSupplier.get();

            sendResponse(
                    exchange,
                    200,
                    json,
                    "application/json; charset=UTF-8"
            );

        } catch (Exception e) {

            e.printStackTrace();

            sendResponse(
                    exchange,
                    500,
                    "{\"error\":\"Unable to read cluster status\"}",
                    "application/json; charset=UTF-8"
            );
        }
    }

    private void sendResponse(
            HttpExchange exchange,
            int status,
            String response,
            String contentType
    ) throws IOException {

        byte[] bytes = response.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type",
                contentType
        );

        exchange.sendResponseHeaders(status, bytes.length);

        try (var output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    public void stop() {

        if (server != null) {
            server.stop(0);
            server = null;
        }

        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }

        System.out.println("NEXUS DB Dashboard Stopped.");
    }

    @Override
    public void close() {
        stop();
    }
}
