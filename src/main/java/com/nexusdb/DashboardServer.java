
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

    private void handleDashboard(HttpExchange exchange) throws IOException {

        if (!"GET".equals(exchange.getRequestMethod())) {
            sendResponse(exchange, 405, "Method not allowed",
                    "text/plain; charset=UTF-8");
            return;
        }

        String html = """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1.0">
                    <meta name="theme-color" content="#080d18">

                    <title>NEXUS DB | Cluster Control Center</title>

                    <style>
                        * {
                            box-sizing: border-box;
                        }

                        :root {
                            --bg: #080d18;
                            --surface: #101a2b;
                            --surface2: #142137;
                            --border: rgba(148,163,184,.13);
                            --text: #e8eef9;
                            --muted: #8493aa;
                            --cyan: #38d9ff;
                            --green: #30d69a;
                            --purple: #9b8cff;
                            --red: #ff637d;
                        }

                        body {
                            margin: 0;
                            min-height: 100vh;
                            background:
                                radial-gradient(ellipse at 75% 0%, #142b48 0%, transparent 38%),
                                var(--bg);
                            color: var(--text);
                            font-family: Inter, Arial, sans-serif;
                        }

                        .layout {
                            display: flex;
                            min-height: 100vh;
                        }

                        .sidebar {
                            width: 245px;
                            flex-shrink: 0;
                            background: #090f1b;
                            border-right: 1px solid var(--border);
                            padding: 28px 18px;
                        }

                        .brand {
                            display: flex;
                            align-items: center;
                            gap: 12px;
                            margin-bottom: 48px;
                            padding-left: 8px;
                        }

                        .brand-icon {
                            width: 42px;
                            height: 42px;
                            display: grid;
                            place-items: center;
                            border-radius: 13px;
                            background: linear-gradient(135deg,#13c9ff,#675bff);
                            font-size: 22px;
                            font-weight: 800;
                            color: white;
                            box-shadow: 0 0 25px #16b9ff35;
                        }

                        .brand-name {
                            font-size: 19px;
                            font-weight: 800;
                            letter-spacing: 1.5px;
                        }

                        .brand-sub {
                            margin-top: 4px;
                            color: var(--muted);
                            font-size: 10px;
                            letter-spacing: 2px;
                        }

                        .nav-label {
                            padding: 0 12px;
                            margin: 25px 0 12px;
                            color: #61718a;
                            font-size: 10px;
                            font-weight: 700;
                            letter-spacing: 1.8px;
                        }

                        .nav-item {
                            display: flex;
                            align-items: center;
                            gap: 13px;
                            padding: 13px 14px;
                            margin-bottom: 7px;
                            color: #9aaac1;
                            font-size: 13px;
                            border-radius: 10px;
                        }

                        .nav-item.active {
                            color: var(--cyan);
                            background: linear-gradient(90deg,#12304a,#142238);
                            border: 1px solid #38d9ff25;
                        }

                        .nav-icon {
                            width: 20px;
                            text-align: center;
                            font-size: 17px;
                        }

                        .sidebar-bottom {
                            margin-top: 65px;
                            padding: 16px;
                            border: 1px solid var(--border);
                            background: var(--surface);
                            border-radius: 12px;
                        }

                        .sidebar-bottom small {
                            color: var(--muted);
                        }

                        .sidebar-bottom strong {
                            display: block;
                            margin-top: 9px;
                            font-size: 12px;
                        }

                        .main {
                            flex: 1;
                            min-width: 0;
                            padding: 30px 36px;
                        }

                        .topbar {
                            display: flex;
                            align-items: center;
                            justify-content: space-between;
                            gap: 15px;
                            margin-bottom: 35px;
                        }

                        .eyebrow {
                            color: var(--cyan);
                            font-size: 10px;
                            font-weight: 700;
                            letter-spacing: 2px;
                        }

                        h1 {
                            margin: 8px 0;
                            font-size: clamp(23px,3vw,30px);
                            letter-spacing: -1px;
                        }

                        .subtitle {
                            color: var(--muted);
                            font-size: 12px;
                        }

                        .top-actions {
                            display: flex;
                            align-items: center;
                            gap: 12px;
                        }

                        .live-pill {
                            display: flex;
                            align-items: center;
                            gap: 9px;
                            padding: 11px 15px;
                            border: 1px solid #30d69a35;
                            border-radius: 30px;
                            background: #30d69a0c;
                            color: var(--green);
                            font-size: 11px;
                            font-weight: 700;
                        }

                        .dot {
                            width: 8px;
                            height: 8px;
                            border-radius: 50%;
                            background: var(--green);
                            box-shadow: 0 0 12px var(--green);
                            animation: pulse 1.8s infinite;
                        }

                        @keyframes pulse {
                            50% { opacity: .35; }
                        }

                        .refresh-btn {
                            padding: 11px 15px;
                            color: var(--text);
                            background: var(--surface);
                            border: 1px solid var(--border);
                            border-radius: 9px;
                            cursor: pointer;
                        }

                        .refresh-btn:hover {
                            border-color: var(--cyan);
                        }

                        .section-title {
                            display: flex;
                            justify-content: space-between;
                            align-items: center;
                            margin: 30px 0 17px;
                        }

                        .section-title h2 {
                            font-size: 15px;
                            margin: 0;
                        }

                        .section-title span {
                            color: var(--muted);
                            font-size: 11px;
                        }

                        .stats {
                            display: grid;
                            grid-template-columns: repeat(4,minmax(0,1fr));
                            gap: 17px;
                        }

                        .stat-card {
                            padding: 21px;
                            min-height: 140px;
                            border-radius: 15px;
                            border: 1px solid var(--border);
                            background: linear-gradient(145deg,#142238,#101827);
                            transition: transform .2s,border-color .2s;
                        }

                        .stat-card:hover {
                            transform: translateY(-4px);
                            border-color: #38d9ff55;
                        }

                        .stat-top {
                            display: flex;
                            align-items: center;
                            justify-content: space-between;
                            color: var(--muted);
                            font-size: 12px;
                        }

                        .stat-icon {
                            display: grid;
                            place-items: center;
                            width: 35px;
                            height: 35px;
                            border-radius: 10px;
                            background: #38d9ff12;
                            color: var(--cyan);
                            font-size: 18px;
                        }

                        .stat-value {
                            margin-top: 17px;
                            font-size: 29px;
                            font-weight: 800;
                        }

                        .stat-note {
                            margin-top: 6px;
                            color: var(--muted);
                            font-size: 10px;
                        }

                        .cyan { color: var(--cyan); }
                        .green { color: var(--green); }
                        .purple { color: var(--purple); }

                        .grid-two {
                            display: grid;
                            grid-template-columns: 1.5fr 1fr;
                            gap: 18px;
                        }

                        .panel {
                            padding: 23px;
                            background: linear-gradient(145deg,#121f32,#0f1929);
                            border: 1px solid var(--border);
                            border-radius: 15px;
                            min-width: 0;
                        }

                        .panel-heading {
                            display: flex;
                            justify-content: space-between;
                            align-items: center;
                            gap: 10px;
                            margin-bottom: 22px;
                        }

                        .panel-heading h3 {
                            margin: 0;
                            font-size: 14px;
                        }

                        .panel-heading span {
                            color: var(--muted);
                            font-size: 10px;
                        }

                        .topology {
                            display: flex;
                            justify-content: center;
                            align-items: center;
                            gap: 16px;
                            min-height: 180px;
                            flex-wrap: wrap;
                        }

                        .node-card {
                            width: 145px;
                            padding: 17px 10px;
                            text-align: center;
                            background: #17263b;
                            border: 1px solid #40506b;
                            border-radius: 13px;
                        }

                        .node-card.is-leader {
                            border-color: var(--green);
                            box-shadow: 0 0 22px #30d69a17;
                        }

                        .node-symbol {
                            width: 43px;
                            height: 43px;
                            display: grid;
                            place-items: center;
                            margin: 0 auto 12px;
                            border-radius: 12px;
                            background: #38d9ff15;
                            color: var(--cyan);
                            font-size: 21px;
                        }

                        .node-name {
                            font-size: 12px;
                            font-weight: 700;
                        }

                        .node-role {
                            margin-top: 7px;
                            font-size: 10px;
                            color: var(--muted);
                        }

                        .node-badge {
                            display: inline-block;
                            margin-top: 11px;
                            padding: 5px 9px;
                            border-radius: 20px;
                            background: #30d69a15;
                            color: var(--green);
                            font-size: 9px;
                            font-weight: 700;
                        }

                        .leader-badge {
                            background: #30d69a20;
                            color: var(--green);
                        }

                        .follower-badge {
                            background: #9b8cff20;
                            color: var(--purple);
                        }

                        .connection {
                            color: var(--cyan);
                            font-size: 21px;
                            opacity: .7;
                        }

                        .info-list {
                            display: flex;
                            flex-direction: column;
                            gap: 17px;
                        }

                        .info-row {
                            display: flex;
                            justify-content: space-between;
                            align-items: center;
                            gap: 12px;
                            padding-bottom: 13px;
                            border-bottom: 1px solid var(--border);
                            font-size: 11px;
                        }

                        .info-row:last-child {
                            border-bottom: 0;
                        }

                        .info-label {
                            color: var(--muted);
                        }

                        .info-value {
                            font-weight: 700;
                            text-align: right;
                        }

                        .table-wrap {
                            overflow-x: auto;
                        }

                        table {
                            width: 100%;
                            border-collapse: collapse;
                            white-space: nowrap;
                        }

                        th {
                            padding: 14px 13px;
                            text-align: left;
                            color: #8193ad;
                            font-size: 10px;
                            letter-spacing: 1px;
                            border-bottom: 1px solid var(--border);
                        }

                        td {
                            padding: 16px 13px;
                            font-size: 11px;
                            border-bottom: 1px solid var(--border);
                        }

                        tbody tr:hover {
                            background: #ffffff05;
                        }

                        .role-leader {
                            color: var(--green);
                            font-weight: 700;
                        }

                        .role-follower {
                            color: var(--purple);
                            font-weight: 700;
                        }

                        .status-pill {
                            display: inline-block;
                            padding: 6px 10px;
                            border-radius: 20px;
                            font-size: 9px;
                            font-weight: 700;
                            background: #30d69a15;
                            color: var(--green);
                        }

                        .status-unknown {
                            background: #facc1515;
                            color: #facc15;
                        }

                        .footer {
                            margin-top: 28px;
                            padding-top: 20px;
                            border-top: 1px solid var(--border);
                            display: flex;
                            justify-content: space-between;
                            color: #687991;
                            font-size: 10px;
                            gap: 12px;
                        }

                        @media(max-width:1050px) {
                            .sidebar { width: 190px; }
                            .main { padding: 25px 20px; }
                            .stats { grid-template-columns: repeat(2,1fr); }
                            .grid-two { grid-template-columns: 1fr; }
                        }

                        @media(max-width:650px) {
                            .sidebar { display: none; }
                            .main { padding: 22px 15px; }
                            .topbar { align-items: flex-start; flex-direction: column; }
                            .stats { grid-template-columns: 1fr 1fr; gap: 10px; }
                            .stat-card { padding: 15px; }
                            .stat-value { font-size: 23px; }
                            .panel { padding: 16px; }
                            .topology { gap: 9px; }
                            .node-card { width: 125px; }
                            .connection { display: none; }
                            .footer { flex-direction: column; }
                        }
                    </style>
                </head>

                <body>

                <div class="layout">

                    <aside class="sidebar">

                        <div class="brand">
                            <div class="brand-icon">N</div>
                            <div>
                                <div class="brand-name">NEXUS DB</div>
                                <div class="brand-sub">DISTRIBUTED SYSTEM</div>
                            </div>
                        </div>

                        <div class="nav-label">MAIN MENU</div>

                        <div class="nav-item active">
                            <span class="nav-icon">◈</span> Overview
                        </div>

                        <div class="nav-item">
                            <span class="nav-icon">▦</span> Cluster Nodes
                        </div>

                        <div class="nav-item">
                            <span class="nav-icon">▤</span> Database Explorer
                        </div>

                        <div class="nav-item">
                            <span class="nav-icon">⌘</span> Query Engine
                        </div>

                        <div class="nav-label">DISTRIBUTED SYSTEM</div>

                        <div class="nav-item">
                            <span class="nav-icon">⇄</span> Replication
                        </div>

                        <div class="nav-item">
                            <span class="nav-icon">◉</span> Raft Consensus
                        </div>

                        <div class="nav-item">
                            <span class="nav-icon">▥</span> System Metrics
                        </div>

                        <div class="sidebar-bottom">
                            <small>PROJECT VERSION</small>
                            <strong>NEXUS DB · MINI CLUSTER</strong>
                            <small>Java · RocksDB · Apache Ratis</small>
                        </div>

                    </aside>

                    <main class="main">

                        <header class="topbar">

                            <div>
                                <div class="eyebrow">DISTRIBUTED INTELLIGENCE</div>
                                <h1>Cluster Overview</h1>
                                <div class="subtitle">
                                    Monitor your distributed database infrastructure.
                                </div>
                            </div>

                            <div class="top-actions">
                                <div class="live-pill">
                                    <span class="dot"></span>
                                    LIVE MONITORING
                                </div>

                                <button class="refresh-btn" onclick="loadCluster()">
                                    ↻ Refresh
                                </button>
                            </div>

                        </header>

                        <div class="section-title">
                            <h2>Cluster Analytics</h2>
                            <span>Real-time cluster information</span>
                        </div>

                        <section class="stats">

                            <div class="stat-card">
                                <div class="stat-top">
                                    Total Nodes
                                    <span class="stat-icon">▦</span>
                                </div>
                                <div class="stat-value cyan" id="totalNodes">--</div>
                                <div class="stat-note">Configured cluster members</div>
                            </div>

                            <div class="stat-card">
                                <div class="stat-top">
                                    Active Nodes
                                    <span class="stat-icon">◉</span>
                                </div>
                                <div class="stat-value green" id="activeNodes">--</div>
                                <div class="stat-note">Reported active nodes</div>
                            </div>

                            <div class="stat-card">
                                <div class="stat-top">
                                    Cluster Status
                                    <span class="stat-icon">⌁</span>
                                </div>
                                <div class="stat-value purple" id="clusterStatus">--</div>
                                <div class="stat-note">Current cluster state</div>
                            </div>

                            <div class="stat-card">
                                <div class="stat-top">
                                    Raft Leader
                                    <span class="stat-icon">♛</span>
                                </div>
                                <div class="stat-value cyan" id="leader">--</div>
                                <div class="stat-note">Elected cluster leader</div>
                            </div>

                        </section>

                        <div class="section-title">
                            <h2>Cluster Architecture</h2>
                            <span>Raft node overview</span>
                        </div>

                        <section class="grid-two">

                            <div class="panel">

                                <div class="panel-heading">
                                    <h3>Node Topology</h3>
                                    <span>LIVE CLUSTER VIEW</span>
                                </div>

                                <div class="topology" id="topology">
                                    <div class="node-card">Loading cluster nodes...</div>
                                </div>

                            </div>

                            <div class="panel">

                                <div class="panel-heading">
                                    <h3>Cluster Information</h3>
                                    <span>OVERVIEW</span>
                                </div>

                                <div class="info-list">

                                    <div class="info-row">
                                        <span class="info-label">Consensus</span>
                                        <span class="info-value cyan">Raft</span>
                                    </div>

                                    <div class="info-row">
                                        <span class="info-label">Storage Engine</span>
                                        <span class="info-value">RocksDB</span>
                                    </div>

                                    <div class="info-row">
                                        <span class="info-label">Communication</span>
                                        <span class="info-value">gRPC</span>
                                    </div>

                                    <div class="info-row">
                                        <span class="info-label">Cluster Leader</span>
                                        <span class="info-value green" id="infoLeader">--</span>
                                    </div>

                                    <div class="info-row">
                                        <span class="info-label">Last Synchronization</span>
                                        <span class="info-value" id="lastSync">Waiting...</span>
                                    </div>

                                </div>

                            </div>

                        </section>

                        <div class="section-title">
                            <h2>Node Management</h2>
                            <span>Live node information</span>
                        </div>

                        <section class="panel">

                            <div class="panel-heading">
                                <h3>Cluster Members</h3>
                                <span id="nodeCount">0 NODES</span>
                            </div>

                            <div class="table-wrap">

                                <table>
                                    <thead>
                                        <tr>
                                            <th>NODE ID</th>
                                            <th>ROLE</th>
                                            <th>LEADER</th>
                                            <th>LEADER READY</th>
                                        </tr>
                                    </thead>

                                    <tbody id="nodeTable">
                                        <tr>
                                            <td colspan="4">Waiting for cluster data...</td>
                                        </tr>
                                    </tbody>
                                </table>

                            </div>

                        </section>

                        <footer class="footer">
                            <span>NEXUS DB · Distributed Database Management System</span>
                            <span id="updated">Connecting to cluster...</span>
                        </footer>

                    </main>

                </div>

                <script>

                    function addCell(row, value, className) {
                        const cell = document.createElement("td");
                        cell.textContent = value ?? "Unknown";

                        if (className) {
                            cell.className = className;
                        }

                        row.appendChild(cell);
                    }

                    function createNodeCard(node) {

                        const card = document.createElement("div");
                        const isLeader = node.role === "LEADER";

                        card.className = "node-card" +
                            (isLeader ? " is-leader" : "");

                        const icon = document.createElement("div");
                        icon.className = "node-symbol";
                        icon.textContent = isLeader ? "♛" : "▦";

                        const name = document.createElement("div");
                        name.className = "node-name";
                        name.textContent = node.nodeId || "Unknown Node";

                        const role = document.createElement("div");
                        role.className = "node-role";
                        role.textContent = node.role || "UNKNOWN";

                        const badge = document.createElement("div");
                        badge.className = "node-badge " +
                            (isLeader ? "leader-badge" : "follower-badge");

                        badge.textContent = isLeader ? "RAFT LEADER" : "FOLLOWER";

                        card.append(icon, name, role, badge);

                        return card;
                    }

                    async function loadCluster() {

                        try {

                            const response = await fetch("/api/cluster", {
                                cache: "no-store"
                            });

                            if (!response.ok) {
                                throw new Error("Cluster API request failed");
                            }

                            const data = await response.json();

                            document.getElementById("totalNodes").textContent =
                                data.totalNodes ?? 0;

                            document.getElementById("activeNodes").textContent =
                                data.activeNodes ?? 0;

                            document.getElementById("clusterStatus").textContent =
                                data.clusterStatus ?? "UNKNOWN";

                            document.getElementById("leader").textContent =
                                data.leader || "Unknown";

                            document.getElementById("infoLeader").textContent =
                                data.leader || "Unknown";

                            document.getElementById("lastSync").textContent =
                                new Date().toLocaleTimeString();

                            const nodes = data.nodes || [];

                            document.getElementById("nodeCount").textContent =
                                nodes.length + " NODES";

                            const table = document.getElementById("nodeTable");
                            table.replaceChildren();

                            const topology = document.getElementById("topology");
                            topology.replaceChildren();

                            nodes.forEach((node, index) => {

                                const row = document.createElement("tr");

                                addCell(row, node.nodeId);

                                const roleClass =
                                    node.role === "LEADER"
                                    ? "role-leader"
                                    : "role-follower";

                                addCell(row, node.role, roleClass);

                                addCell(row, node.leader || data.leader || "Unknown");

                                // This field indicates leader readiness,
                                // not general follower health.
                                const readyText = node.ready
                                    ? "READY"
                                    : "NOT LEADER READY";

                                const readyCell = document.createElement("td");
                                const badge = document.createElement("span");

                                badge.className = node.ready
                                    ? "status-pill"
                                    : "status-pill status-unknown";

                                badge.textContent = readyText;

                                readyCell.appendChild(badge);
                                row.appendChild(readyCell);

                                table.appendChild(row);

                                if (index > 0) {
                                    const connection =
                                        document.createElement("div");

                                    connection.className = "connection";
                                    connection.textContent = "⇄";

                                    topology.appendChild(connection);
                                }

                                topology.appendChild(createNodeCard(node));

                            });

                            if (nodes.length === 0) {
                                const row = document.createElement("tr");
                                const cell = document.createElement("td");

                                cell.colSpan = 4;
                                cell.textContent = "No node information available.";

                                row.appendChild(cell);
                                table.appendChild(row);

                                topology.textContent =
                                    "No cluster nodes available.";
                            }

                            document.getElementById("updated").textContent =
                                "Last updated: " + new Date().toLocaleTimeString();

                        } catch (error) {

                            document.getElementById("clusterStatus").textContent =
                                "ERROR";

                            document.getElementById("updated").textContent =
                                "Unable to connect to cluster API.";

                            console.error("NEXUS DB dashboard error:", error);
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

    private void handleClusterStatus(HttpExchange exchange) throws IOException {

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

        exchange.getResponseHeaders().set(
                "Cache-Control",
                "no-store"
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
