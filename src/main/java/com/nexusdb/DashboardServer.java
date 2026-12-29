
package com.nexusdb;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

public class DashboardServer implements AutoCloseable {

    private final int port;
    private final Supplier<String> clusterStatusSupplier;

    private HttpServer server;
    private ExecutorService executor;
    private QueryEngine queryEngine;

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
        server.createContext("/api/query", this::handleQuery);

        // Initialize query engine for browser-based database operations.
        queryEngine = new QueryEngine();

        executor = Executors.newFixedThreadPool(4);
        server.setExecutor(executor);

        server.start();

        System.out.println(
                "NEXUS DB Dashboard Started: http://0.0.0.0:" + port
        );
    }

    // =========================================================
    // DASHBOARD FRONTEND
    // =========================================================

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

                    <meta name="theme-color" content="#080d18">

                    <title>NEXUS DB | Control Center</title>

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

                        html {
                            scroll-behavior: smooth;
                        }

                        body {
                            margin: 0;
                            min-height: 100vh;
                            background:
                                radial-gradient(
                                    ellipse at 75% 0%,
                                    #142b48 0%,
                                    transparent 38%
                                ),
                                var(--bg);
                            color: var(--text);
                            font-family: Inter, Arial, sans-serif;
                        }

                        .layout {
                            display: flex;
                            min-height: 100vh;
                        }

                        /* SIDEBAR */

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
                            background: linear-gradient(
                                135deg,
                                #13c9ff,
                                #675bff
                            );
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
                            text-decoration: none;
                            transition: .2s;
                        }

                        .nav-item:hover {
                            background: #17263b;
                            color: var(--cyan);
                        }

                        .nav-item.active {
                            color: var(--cyan);
                            background: linear-gradient(
                                90deg,
                                #12304a,
                                #142238
                            );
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

                        /* MAIN */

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
                            50% {
                                opacity: .35;
                            }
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

                        /* SECTION */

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

                        /* ANALYTICS */

                        .stats {
                            display: grid;
                            grid-template-columns:
                                repeat(4,minmax(0,1fr));
                            gap: 17px;
                        }

                        .stat-card {
                            padding: 21px;
                            min-height: 140px;
                            border-radius: 15px;
                            border: 1px solid var(--border);
                            background: linear-gradient(
                                145deg,
                                #142238,
                                #101827
                            );
                            transition: transform .2s;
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

                        /* PANELS */

                        .grid-two {
                            display: grid;
                            grid-template-columns: 1.5fr 1fr;
                            gap: 18px;
                        }

                        .panel {
                            padding: 23px;
                            background: linear-gradient(
                                145deg,
                                #121f32,
                                #0f1929
                            );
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

                        /* TOPOLOGY */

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
                        }

                        /* INFO */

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

                        /* TABLE */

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

                        /* DISTRIBUTED SYSTEM DETAIL SECTIONS */

                        .dashboard-section {
                            margin-top: 38px;
                            scroll-margin-top: 22px;
                        }

                        .detail-grid {
                            display: grid;
                            grid-template-columns: repeat(3, minmax(0, 1fr));
                            gap: 15px;
                        }

                        .detail-card {
                            padding: 19px;
                            background: #17263b;
                            border: 1px solid var(--border);
                            border-radius: 12px;
                            min-width: 0;
                        }

                        .detail-card h4 {
                            margin: 0 0 10px;
                            font-size: 12px;
                        }

                        .detail-card p {
                            margin: 0;
                            color: var(--muted);
                            font-size: 11px;
                            line-height: 1.7;
                        }

                        .detail-note {
                            margin-top: 16px;
                            padding: 13px 15px;
                            color: #b9c8dc;
                            background: #38d9ff0b;
                            border: 1px solid #38d9ff25;
                            border-radius: 10px;
                            font-size: 11px;
                            line-height: 1.7;
                        }

                        .replica-node-list {
                            color: var(--green);
                            font-weight: 700;
                        }

                        .consensus-summary {
                            display: grid;
                            grid-template-columns: repeat(3, minmax(0, 1fr));
                            gap: 15px;
                            margin-bottom: 17px;
                        }

                        .consensus-value {
                            margin-top: 8px;
                            font-size: 20px;
                            font-weight: 800;
                            overflow-wrap: anywhere;
                        }

                        .consensus-label {
                            color: var(--muted);
                            font-size: 10px;
                        }

                        .nav-item, .panel, .query-section, .extra-section {
                            scroll-margin-top: 22px;
                        }

                        @media(max-width:850px) {
                            .detail-grid { grid-template-columns: 1fr; }
                            .consensus-summary { grid-template-columns: 1fr; }
                        }

                        /* QUERY CONSOLE */

                        .query-section {
                            margin-top: 40px;
                            scroll-margin-top: 20px;
                        }

                        .query-panel {
                            padding: 24px;
                            background: linear-gradient(
                                145deg,
                                #111e32,
                                #0c1525
                            );
                            border: 1px solid #38d9ff30;
                            border-radius: 16px;
                        }

                        .query-toolbar {
                            display: flex;
                            flex-wrap: wrap;
                            gap: 9px;
                            margin-bottom: 18px;
                        }

                        .command-btn {
                            padding: 9px 15px;
                            border: 1px solid var(--border);
                            background: #17263b;
                            color: var(--cyan);
                            border-radius: 8px;
                            font-size: 11px;
                            font-weight: 700;
                            cursor: pointer;
                            transition: .2s;
                        }

                        .command-btn:hover {
                            background: #1b3b55;
                            border-color: var(--cyan);
                        }

                        .query-label {
                            display: block;
                            margin-bottom: 10px;
                            color: var(--muted);
                            font-size: 11px;
                        }

                        .query-input {
                            width: 100%;
                            min-height: 110px;
                            padding: 17px;
                            resize: vertical;
                            border-radius: 10px;
                            outline: none;
                            border: 1px solid #334761;
                            background: #080f1c;
                            color: #8df0ff;
                            font-family: Consolas, monospace;
                            font-size: 14px;
                        }

                        .query-input:focus {
                            border-color: var(--cyan);
                            box-shadow: 0 0 15px #38d9ff16;
                        }

                        .query-actions {
                            display: flex;
                            justify-content: space-between;
                            align-items: center;
                            gap: 12px;
                            margin-top: 15px;
                        }

                        .execute-btn {
                            padding: 12px 23px;
                            border: none;
                            border-radius: 9px;
                            background: linear-gradient(
                                135deg,
                                #12c9ed,
                                #655bff
                            );
                            color: white;
                            font-weight: 800;
                            cursor: pointer;
                        }

                        .execute-btn:hover {
                            filter: brightness(1.15);
                        }

                        .execute-btn:disabled {
                            opacity: .5;
                            cursor: wait;
                        }

                        .query-hint {
                            color: var(--muted);
                            font-size: 10px;
                        }

                        .result-box {
                            margin-top: 22px;
                            padding: 18px;
                            min-height: 110px;
                            border-radius: 10px;
                            border: 1px solid var(--border);
                            background: #080f1c;
                        }

                        .result-heading {
                            display: flex;
                            justify-content: space-between;
                            align-items: center;
                            margin-bottom: 13px;
                            color: var(--muted);
                            font-size: 10px;
                            letter-spacing: 1px;
                        }

                        .result-output {
                            margin: 0;
                            white-space: pre-wrap;
                            overflow-wrap: anywhere;
                            color: #a7f3d0;
                            font-family: Consolas, monospace;
                            font-size: 12px;
                            line-height: 1.8;
                        }

                        .result-output.error {
                            color: var(--red);
                        }

                        /* HISTORY */

                        .history-list {
                            margin-top: 15px;
                            display: flex;
                            flex-direction: column;
                            gap: 8px;
                        }

                        .history-item {
                            display: flex;
                            justify-content: space-between;
                            align-items: center;
                            gap: 12px;
                            padding: 11px 13px;
                            background: #17263b;
                            border-radius: 8px;
                            cursor: pointer;
                            font-size: 11px;
                        }

                        .history-item:hover {
                            border: 1px solid #38d9ff55;
                        }

                        .history-query {
                            color: var(--cyan);
                            font-family: Consolas, monospace;
                            overflow-wrap: anywhere;
                        }

                        .history-time {
                            color: var(--muted);
                            font-size: 9px;
                            flex-shrink: 0;
                        }

                        .footer {
                            margin-top: 35px;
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
                            .topbar {
                                align-items: flex-start;
                                flex-direction: column;
                            }
                            .stats {
                                grid-template-columns: 1fr 1fr;
                                gap: 10px;
                            }
                            .stat-card { padding: 15px; }
                            .stat-value { font-size: 23px; }
                            .panel { padding: 16px; }
                            .topology { gap: 9px; }
                            .node-card { width: 125px; }
                            .connection { display: none; }
                            .footer { flex-direction: column; }
                            .query-actions { align-items: flex-start; flex-direction: column; }
                        }


                        /* SHARD EXPLORER AND FAULT MONITOR */
                        .extra-section {
                            margin-top: 38px;
                            scroll-margin-top: 22px;
                        }
                        .shard-grid, .fault-grid {
                            display: grid;
                            grid-template-columns: repeat(3, minmax(0, 1fr));
                            gap: 14px;
                        }
                        .shard-card, .fault-card {
                            padding: 18px;
                            background: linear-gradient(145deg, #14243a, #0e192a);
                            border: 1px solid var(--border);
                            border-radius: 13px;
                        }
                        .shard-card h3, .fault-card h3 {
                            margin: 0 0 10px;
                            font-size: 14px;
                        }
                        .shard-card p, .fault-card p {
                            margin: 0;
                            color: var(--muted);
                            font-size: 11px;
                            line-height: 1.7;
                        }
                        .shard-tag {
                            display: inline-block;
                            margin-top: 13px;
                            padding: 6px 9px;
                            border-radius: 7px;
                            color: var(--green);
                            background: #30d69a12;
                            font-size: 10px;
                            font-weight: 700;
                        }
                        .monitor-value {
                            margin: 8px 0;
                            font-size: 20px;
                            font-weight: 800;
                            overflow-wrap: anywhere;
                        }
                        .monitor-note {
                            margin-top: 15px;
                            padding: 13px 15px;
                            color: #b9c8dc;
                            background: #38d9ff0b;
                            border: 1px solid #38d9ff25;
                            border-radius: 10px;
                            font-size: 11px;
                            line-height: 1.7;
                        }
                        .node-card { cursor: pointer; }
                        .node-card:focus, .node-card:hover {
                            outline: 1px solid var(--cyan);
                            transform: translateY(-2px);
                        }
                        #nodeDetails {
                            margin-top: 14px;
                            padding: 13px 15px;
                            border: 1px solid var(--border);
                            border-radius: 10px;
                            color: var(--muted);
                            font-size: 11px;
                            line-height: 1.7;
                        }
                        @media(max-width:850px) {
                            .shard-grid, .fault-grid { grid-template-columns: 1fr; }
                        }

                    </style>

                </head>

                <body>

                <div class="layout">

                    <!-- SIDEBAR -->

                    <aside class="sidebar">

                        <div class="brand">

                            <div class="brand-icon">N</div>

                            <div>
                                <div class="brand-name">NEXUS DB</div>
                                <div class="brand-sub">DISTRIBUTED SYSTEM</div>
                            </div>

                        </div>

                        <div class="nav-label">MAIN MENU</div>

                        <a class="nav-item active" href="#overview">
                            <span class="nav-icon">◈</span>
                            Overview
                        </a>

                        <a class="nav-item" href="#nodes">
                            <span class="nav-icon">▦</span>
                            Cluster Nodes
                        </a>

                        <a class="nav-item" href="#query-console">
                            <span class="nav-icon">⌘</span>
                            Query Engine
                        </a>

                        <div class="nav-label">DISTRIBUTED SYSTEM</div>

                        <a class="nav-item" href="#replication">
                            <span class="nav-icon">⇄</span>
                            Replication Info
                        </a>

                        <a class="nav-item" href="#raft-consensus">
                            <span class="nav-icon">◉</span>
                            Raft Consensus
                        </a>

                        <a class="nav-item" href="#shard-explorer">
                            <span class="nav-icon">▤</span>
                            Shard Explorer
                        </a>

                        <a class="nav-item" href="#fault-monitor">
                            <span class="nav-icon">♥</span>
                            Fault Tolerance
                        </a>

                        <div class="sidebar-bottom">

                            <small>PROJECT VERSION</small>

                            <strong>NEXUS DB · MINI CLUSTER</strong>

                            <small>Java · RocksDB · Apache Ratis</small>

                        </div>

                    </aside>

                    <!-- MAIN CONTENT -->

                    <main class="main" id="overview">

                        <header class="topbar">

                            <div>

                                <div class="eyebrow">
                                    DISTRIBUTED INTELLIGENCE
                                </div>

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

                                <button class="refresh-btn"
                                        onclick="loadCluster()">
                                    ↻ Refresh
                                </button>

                            </div>

                        </header>

                        <!-- ANALYTICS -->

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

                                <div class="stat-note">
                                    Configured cluster members
                                </div>

                            </div>

                            <div class="stat-card">

                                <div class="stat-top">
                                    Active Nodes
                                    <span class="stat-icon">◉</span>
                                </div>

                                <div class="stat-value green" id="activeNodes">--</div>

                                <div class="stat-note">
                                    Reported active nodes
                                </div>

                            </div>

                            <div class="stat-card">

                                <div class="stat-top">
                                    Cluster Status
                                    <span class="stat-icon">⌁</span>
                                </div>

                                <div class="stat-value purple" id="clusterStatus">--</div>

                                <div class="stat-note">
                                    Current cluster state
                                </div>

                            </div>

                            <div class="stat-card">

                                <div class="stat-top">
                                    Raft Leader
                                    <span class="stat-icon">♛</span>
                                </div>

                                <div class="stat-value cyan" id="leader">--</div>

                                <div class="stat-note">
                                    Elected cluster leader
                                </div>

                            </div>

                        </section>

                        <!-- ARCHITECTURE -->

                        <div class="section-title">
                            <h2>Cluster Architecture</h2>
                            <span>Raft node overview</span>
                        </div>

                        <section class="grid-two">

                            <div class="panel" id="nodes">

                                <div class="panel-heading">
                                    <h3>Node Topology</h3>
                                    <span>LIVE CLUSTER VIEW</span>
                                </div>

                                <div class="topology" id="topology">
                                    <div class="node-card">
                                        Loading cluster nodes...
                                    </div>
                                </div>
                                <div id="nodeDetails">Select a node card to inspect its reported role and leader information.</div>

                            </div>

                            <div class="panel" id="cluster-info">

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

                        <!-- NODE TABLE -->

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
                                            <td colspan="4">
                                                Waiting for cluster data...
                                            </td>
                                        </tr>
                                    </tbody>

                                </table>

                            </div>

                        </section>

                        <!-- REPLICATION INFORMATION -->

                        <section class="dashboard-section" id="replication">

                            <div class="section-title">
                                <h2>Replication Information</h2>
                                <span>Logical shard layout and replica placement</span>
                            </div>

                            <div class="panel">
                                <div class="panel-heading">
                                    <h3>NEXUS DB Shard Replication</h3>
                                    <span>IMPLEMENTED ARCHITECTURE</span>
                                </div>

                                <div class="detail-grid">
                                    <div class="detail-card">
                                        <h4 class="cyan">3 Logical Shards</h4>
                                        <p>Records are assigned to one of three logical shards by the sharding layer.</p>
                                    </div>
                                    <div class="detail-card">
                                        <h4 class="green">3 Raft Nodes</h4>
                                        <p>The cluster is configured with node-1, node-2 and node-3.</p>
                                    </div>
                                    <div class="detail-card">
                                        <h4 class="purple">Replicated Shard Data</h4>
                                        <p>The current implementation stores the shard datasets on each of the three nodes.</p>
                                    </div>
                                </div>

                                <div class="table-wrap" style="margin-top:22px;">
                                    <table>
                                        <thead>
                                            <tr>
                                                <th>SHARD</th>
                                                <th>REPLICA NODES</th>
                                                <th>REPLICATION MODEL</th>
                                            </tr>
                                        </thead>
                                        <tbody>
                                            <tr>
                                                <td>shard-0</td>
                                                <td class="replica-node-list">node-1 · node-2 · node-3</td>
                                                <td>Replicated shard dataset</td>
                                            </tr>
                                            <tr>
                                                <td>shard-1</td>
                                                <td class="replica-node-list">node-1 · node-2 · node-3</td>
                                                <td>Replicated shard dataset</td>
                                            </tr>
                                            <tr>
                                                <td>shard-2</td>
                                                <td class="replica-node-list">node-1 · node-2 · node-3</td>
                                                <td>Replicated shard dataset</td>
                                            </tr>
                                        </tbody>
                                    </table>
                                </div>

                                <div class="detail-note">
                                    <strong>Implementation note:</strong> NEXUS DB currently uses replicated local sharding: the same three logical shard datasets are present on all three Raft nodes. This dashboard section describes the configured design; run <strong>ReplicationVerifier</strong> to perform the actual data-copy verification. It does not represent independent shard ownership or automatic rebalancing.
                                </div>
                            </div>
                        </section>

                        <!-- SHARD EXPLORER -->
                        <section class="extra-section" id="shard-explorer">
                            <div class="section-title">
                                <h2>Shard Explorer</h2>
                                <span>Configured logical shard layout</span>
                            </div>
                            <div class="panel">
                                <div class="shard-grid">
                                    <div class="shard-card">
                                        <h3 class="cyan">shard-0</h3>
                                        <p>Logical partition managed by the sharding layer.</p>
                                        <span class="shard-tag">REPLICATED ON 3 NODES</span>
                                    </div>
                                    <div class="shard-card">
                                        <h3 class="green">shard-1</h3>
                                        <p>Logical partition managed by the sharding layer.</p>
                                        <span class="shard-tag">REPLICATED ON 3 NODES</span>
                                    </div>
                                    <div class="shard-card">
                                        <h3 class="purple">shard-2</h3>
                                        <p>Logical partition managed by the sharding layer.</p>
                                        <span class="shard-tag">REPLICATED ON 3 NODES</span>
                                    </div>
                                </div>
                                <div class="monitor-note">
                                    This view shows the configured logical shard layout, not per-shard ownership or independently measured replica health. Use the Query Engine's <strong>SCAN</strong> command to inspect records returned by the current query engine.
                                    <button class="command-btn" style="margin-left:10px" onclick="setQuery('SCAN'); location.hash='#query-console';">RUN SCAN</button>
                                </div>
                            </div>
                        </section>

                        <!-- FAULT TOLERANCE MONITOR -->
                        <section class="extra-section" id="fault-monitor">
                            <div class="section-title">
                                <h2>Fault Tolerance Monitor</h2>
                                <span>Live quorum indicators from cluster status API</span>
                            </div>
                            <div class="panel">
                                <div class="fault-grid">
                                    <div class="fault-card">
                                        <h3>Quorum</h3>
                                        <div class="monitor-value cyan" id="faultQuorum">Checking...</div>
                                        <p>Majority required for a 3-node Raft group: 2 nodes.</p>
                                    </div>
                                    <div class="fault-card">
                                        <h3>Active Members</h3>
                                        <div class="monitor-value green" id="faultActive">-- / --</div>
                                        <p>Reported active-node count from the cluster API.</p>
                                    </div>
                                    <div class="fault-card">
                                        <h3>Current Leader</h3>
                                        <div class="monitor-value purple" id="faultLeader">--</div>
                                        <p>Leader reported by the current cluster API.</p>
                                    </div>
                                </div>
                                <div class="monitor-note" id="faultExplanation">Waiting for cluster status data...</div>
                            </div>
                        </section>

                        <!-- RAFT CONSENSUS INFORMATION -->

                        <section class="dashboard-section" id="raft-consensus">

                            <div class="section-title">
                                <h2>Raft Consensus</h2>
                                <span>Live cluster leadership and quorum overview</span>
                            </div>

                            <div class="panel">
                                <div class="panel-heading">
                                    <h3>Consensus Status</h3>
                                    <span>LIVE DATA FROM CLUSTER API</span>
                                </div>

                                <div class="consensus-summary">
                                    <div class="detail-card">
                                        <div class="consensus-label">CURRENT LEADER</div>
                                        <div class="consensus-value cyan" id="consensusLeader">--</div>
                                    </div>
                                    <div class="detail-card">
                                        <div class="consensus-label">ACTIVE NODES</div>
                                        <div class="consensus-value green" id="consensusActiveNodes">--</div>
                                    </div>
                                    <div class="detail-card">
                                        <div class="consensus-label">QUORUM (3-NODE CLUSTER)</div>
                                        <div class="consensus-value purple" id="consensusQuorum">Checking...</div>
                                    </div>
                                </div>

                                <div class="info-list">
                                    <div class="info-row">
                                        <span class="info-label">Consensus algorithm</span>
                                        <span class="info-value cyan">Raft (Apache Ratis)</span>
                                    </div>
                                    <div class="info-row">
                                        <span class="info-label">Configured members</span>
                                        <span class="info-value">3 nodes</span>
                                    </div>
                                    <div class="info-row">
                                        <span class="info-label">Majority required</span>
                                        <span class="info-value">2 of 3 nodes</span>
                                    </div>
                                    <div class="info-row">
                                        <span class="info-label">Cluster status</span>
                                        <span class="info-value green" id="consensusClusterStatus">Waiting...</span>
                                    </div>
                                </div>

                                <div class="detail-note">
                                    The leader coordinates Raft log replication. A three-member Raft group requires a majority of two members to make progress. The node table's READY indicator refers to leader readiness as reported by the current API; it should not be interpreted as a general follower-health check.
                                </div>
                            </div>
                        </section>

                        <!-- QUERY CONSOLE -->

                        <section class="query-section" id="query-console">

                            <div class="section-title">
                                <h2>Database Query Console</h2>
                                <span>Execute commands directly on NEXUS DB</span>
                            </div>

                            <div class="query-panel">

                                <div class="panel-heading">

                                    <h3>SQL-like Key Value Interface</h3>

                                    <span class="green">
                                        ● DATABASE CONNECTION
                                    </span>

                                </div>

                                <label class="query-label">
                                    QUICK COMMANDS
                                </label>

                                <div class="query-toolbar">

                                    <button class="command-btn"
                                            onclick="setQuery('PUT name Mohit')">
                                        PUT
                                    </button>

                                    <button class="command-btn"
                                            onclick="setQuery('GET name')">
                                        GET
                                    </button>

                                    <button class="command-btn"
                                            onclick="setQuery('DELETE name')">
                                        DELETE
                                    </button>

                                    <button class="command-btn"
                                            onclick="setQuery('EXISTS name')">
                                        EXISTS
                                    </button>

                                    <button class="command-btn"
                                            onclick="setQuery('SCAN')">
                                        SCAN
                                    </button>

                                    <button class="command-btn"
                                            onclick="setQuery('HELP')">
                                        HELP
                                    </button>

                                </div>

                                <label class="query-label" for="queryInput">
                                    ENTER YOUR DATABASE COMMAND
                                </label>

                                <textarea
                                    id="queryInput"
                                    class="query-input"
                                    placeholder="Example: PUT name Mohit"
                                    spellcheck="false"
                                ></textarea>

                                <div class="query-actions">

                                    <button
                                        class="execute-btn"
                                        id="executeBtn"
                                        onclick="executeQuery()">

                                        ▶ EXECUTE QUERY

                                    </button>

                                    <span class="query-hint">
                                        Press Ctrl + Enter to execute
                                    </span>

                                </div>

                                <div class="result-box">

                                    <div class="result-heading">
                                        <span>QUERY OUTPUT</span>
                                        <span id="queryTime">WAITING</span>
                                    </div>

                                    <pre class="result-output" id="queryResult">Your query results will appear here...</pre>

                                </div>

                                <div class="panel-heading"
                                     style="margin-top:25px;margin-bottom:10px;">

                                    <h3>Recent Query History</h3>

                                    <span id="historyCount">0 QUERIES</span>

                                </div>

                                <div class="history-list" id="historyList">

                                    <div class="query-hint">
                                        No queries executed yet.
                                    </div>

                                </div>

                            </div>

                        </section>

                        <footer class="footer">

                            <span>
                                NEXUS DB · Distributed Database Management System
                            </span>

                            <span id="updated">
                                Connecting to cluster...
                            </span>

                        </footer>

                    </main>

                </div>

                <script>

                    // ==========================================
                    // SIDEBAR NAVIGATION
                    // ==========================================

                    function updateActiveNavigation() {
                        const currentHash = window.location.hash || "#overview";

                        document.querySelectorAll(".nav-item").forEach(link => {
                            link.classList.toggle(
                                "active",
                                link.getAttribute("href") === currentHash
                            );
                        });
                    }

                    document.querySelectorAll(".nav-item").forEach(link => {
                        link.addEventListener("click", () => {
                            // Native hash navigation scrolls to the matching section.
                            window.setTimeout(updateActiveNavigation, 0);
                        });
                    });

                    window.addEventListener("hashchange", updateActiveNavigation);
                    updateActiveNavigation();

                    // ==========================================
                    // QUERY CONSOLE
                    // ==========================================

                    const queryInput =
                        document.getElementById("queryInput");

                    const queryResult =
                        document.getElementById("queryResult");

                    const executeBtn =
                        document.getElementById("executeBtn");

                    let queryHistory = [];
                    try {
                        queryHistory = JSON.parse(localStorage.getItem("nexusQueryHistory") || "[]");
                        if (!Array.isArray(queryHistory)) queryHistory = [];
                    } catch (historyError) {
                        queryHistory = [];
                    }
                    renderHistory();

                    function setQuery(command) {

                        queryInput.value = command;

                        queryInput.focus();
                    }

                    queryInput.addEventListener("keydown", function(event) {

                        if (event.ctrlKey && event.key === "Enter") {
                            executeQuery();
                        }

                    });

                    async function executeQuery() {

                        const query = queryInput.value.trim();

                        if (!query) {

                            queryResult.textContent =
                                "ERROR: Please enter a database command.";

                            queryResult.className = "result-output error";

                            return;
                        }

                        executeBtn.disabled = true;
                        executeBtn.textContent = "EXECUTING...";

                        queryResult.className = "result-output";

                        queryResult.textContent =
                            "Connecting to NEXUS DB Raft cluster...";

                        const startTime = performance.now();

                        try {

                            const response = await fetch("/api/query", {

                                method: "POST",

                                headers: {
                                    "Content-Type":
                                        "application/x-www-form-urlencoded;charset=UTF-8"
                                },

                                body: new URLSearchParams({
                                    query: query
                                })

                            });

                            const result = await response.text();

                            const duration =
                                (performance.now() - startTime).toFixed(2);

                            queryResult.textContent = result;

                            queryResult.className =
                                response.ok
                                ? "result-output"
                                : "result-output error";

                            document.getElementById("queryTime").textContent =
                                duration + " ms";

                            queryHistory.unshift({
                                query: query,
                                time: new Date().toLocaleTimeString()
                            });

                            if (queryHistory.length > 8) {
                                queryHistory.pop();
                            }
                            try {
                                localStorage.setItem("nexusQueryHistory", JSON.stringify(queryHistory));
                            } catch (storageError) {
                                console.warn("Unable to persist query history:", storageError);
                            }

                            renderHistory();

                        } catch (error) {

                            queryResult.textContent =
                                "CONNECTION ERROR: " + error.message;

                            queryResult.className = "result-output error";

                            document.getElementById("queryTime").textContent =
                                "FAILED";

                        } finally {

                            executeBtn.disabled = false;
                            executeBtn.textContent = "▶ EXECUTE QUERY";

                        }
                    }

                    function renderHistory() {

                        const historyList =
                            document.getElementById("historyList");

                        historyList.replaceChildren();

                        document.getElementById("historyCount").textContent =
                            queryHistory.length + " QUERIES";

                        if (queryHistory.length === 0) {

                            historyList.textContent =
                                "No queries executed yet.";

                            return;
                        }

                        queryHistory.forEach(item => {

                            const row = document.createElement("div");

                            row.className = "history-item";

                            const command = document.createElement("span");

                            command.className = "history-query";
                            command.textContent = item.query;

                            const time = document.createElement("span");

                            time.className = "history-time";
                            time.textContent = item.time;

                            row.append(command, time);

                            row.addEventListener("click", () => {
                                setQuery(item.query);
                            });

                            historyList.appendChild(row);

                        });
                    }

                    // ==========================================
                    // CLUSTER MONITORING
                    // ==========================================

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

                        name.textContent =
                            node.nodeId || "Unknown Node";

                        const role = document.createElement("div");

                        role.className = "node-role";

                        role.textContent =
                            node.role || "UNKNOWN";

                        const badge = document.createElement("div");

                        badge.className = "node-badge " +
                            (isLeader ? "leader-badge" : "follower-badge");

                        badge.textContent =
                            isLeader ? "RAFT LEADER" : "FOLLOWER";

                        card.append(icon, name, role, badge);
                        card.tabIndex = 0;
                        card.setAttribute("role", "button");
                        card.setAttribute("aria-label", "Show details for " + (node.nodeId || "node"));
                        const showDetails = () => {
                            const details = document.getElementById("nodeDetails");
                            if (details) {
                                details.textContent = (node.nodeId || "Unknown node") +
                                    " · Role: " + (node.role || "UNKNOWN") +
                                    " · Reported leader: " + (node.leader || "Unknown") +
                                    " · API ready flag: " + (node.ready === true ? "true" : node.ready === false ? "false" : "not reported") +
                                    ". The ready flag is reported by the existing API and is not a generic follower health check.";
                            }
                        };
                        card.addEventListener("click", showDetails);
                        card.addEventListener("keydown", event => {
                            if (event.key === "Enter" || event.key === " ") {
                                event.preventDefault();
                                showDetails();
                            }
                        });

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

                            const consensusLeader = document.getElementById("consensusLeader");
                            if (consensusLeader) {
                                consensusLeader.textContent = data.leader || "Unknown";
                            }

                            const consensusActiveNodes = document.getElementById("consensusActiveNodes");
                            if (consensusActiveNodes) {
                                consensusActiveNodes.textContent =
                                    (data.activeNodes ?? 0) + " / " + (data.totalNodes ?? 3);
                            }

                            const consensusQuorum = document.getElementById("consensusQuorum");
                            if (consensusQuorum) {
                                const hasQuorum = (data.activeNodes ?? 0) >= 2;
                                consensusQuorum.textContent = hasQuorum
                                    ? "MAJORITY AVAILABLE"
                                    : "NO MAJORITY";
                                consensusQuorum.className = "consensus-value " +
                                    (hasQuorum ? "green" : "purple");
                            }

                            const consensusClusterStatus = document.getElementById("consensusClusterStatus");
                            if (consensusClusterStatus) {
                                consensusClusterStatus.textContent =
                                    data.clusterStatus || "UNKNOWN";
                            }

                            document.getElementById("lastSync").textContent =
                                new Date().toLocaleTimeString();

                            const nodes = data.nodes || [];

                            const activeCount = Number(data.activeNodes ?? 0);
                            const totalCount = Number(data.totalNodes ?? nodes.length ?? 3);
                            const quorumAvailable = activeCount >= 2 && Boolean(data.leader);
                            const faultQuorum = document.getElementById("faultQuorum");
                            const faultActive = document.getElementById("faultActive");
                            const faultLeader = document.getElementById("faultLeader");
                            const faultExplanation = document.getElementById("faultExplanation");
                            if (faultQuorum) {
                                faultQuorum.textContent = quorumAvailable ? "MAJORITY AVAILABLE" : "NO QUORUM";
                                faultQuorum.style.color = quorumAvailable ? "var(--green)" : "var(--red)";
                            }
                            if (faultActive) faultActive.textContent = activeCount + " / " + totalCount;
                            if (faultLeader) faultLeader.textContent = data.leader || "Unknown";
                            if (faultExplanation) {
                                faultExplanation.textContent = quorumAvailable
                                    ? "The API reports a leader and at least two active members. This indicates a majority is available; it does not independently verify every replication or storage operation."
                                    : "The API does not currently report both a leader and a majority of active members. Check node processes and Raft communication.";
                            }

                            document.getElementById("nodeCount").textContent =
                                nodes.length + " NODES";

                            const table =
                                document.getElementById("nodeTable");

                            table.replaceChildren();

                            const topology =
                                document.getElementById("topology");

                            topology.replaceChildren();

                            nodes.forEach((node, index) => {

                                const row = document.createElement("tr");

                                addCell(row, node.nodeId);

                                const roleClass =
                                    node.role === "LEADER"
                                    ? "role-leader"
                                    : "role-follower";

                                addCell(row, node.role, roleClass);

                                addCell(
                                    row,
                                    node.leader || data.leader || "Unknown"
                                );

                                const readyCell =
                                    document.createElement("td");

                                const badge =
                                    document.createElement("span");

                                badge.className = node.ready
                                    ? "status-pill"
                                    : "status-pill status-unknown";

                                badge.textContent = node.ready
                                    ? "READY"
                                    : "NOT LEADER READY";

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

                                topology.appendChild(
                                    createNodeCard(node)
                                );

                            });

                            if (nodes.length === 0) {

                                const row = document.createElement("tr");

                                const cell = document.createElement("td");

                                cell.colSpan = 4;

                                cell.textContent =
                                    "No node information available.";

                                row.appendChild(cell);

                                table.appendChild(row);

                                topology.textContent =
                                    "No cluster nodes available.";
                            }

                            document.getElementById("updated").textContent =
                                "Last updated: " +
                                new Date().toLocaleTimeString();

                        } catch (error) {

                            document.getElementById("clusterStatus").textContent =
                                "ERROR";

                            document.getElementById("updated").textContent =
                                "Unable to connect to cluster API.";

                            console.error(
                                "NEXUS DB dashboard error:",
                                error
                            );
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

    // =========================================================
    // QUERY API
    // =========================================================

    private synchronized void handleQuery(HttpExchange exchange)
            throws IOException {

        if (!"POST".equals(exchange.getRequestMethod())) {

            sendResponse(
                    exchange,
                    405,
                    "Method not allowed",
                    "text/plain; charset=UTF-8"
            );

            return;
        }

        try {

            String body = new String(
                    exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8
            );

            String query = "";

            for (String parameter : body.split("&")) {

                String[] parts = parameter.split("=", 2);

                if (parts.length == 2 && parts[0].equals("query")) {

                    query = URLDecoder.decode(
                            parts[1],
                            StandardCharsets.UTF_8
                    );

                    break;
                }
            }

            if (queryEngine == null) {

                throw new IOException(
                        "Query Engine is not initialized."
                );
            }

            String result = queryEngine.execute(query);

            sendResponse(
                    exchange,
                    200,
                    result,
                    "text/plain; charset=UTF-8"
            );

        } catch (Exception e) {

            e.printStackTrace();

            sendResponse(
                    exchange,
                    500,
                    "ERROR: " + e.getMessage(),
                    "text/plain; charset=UTF-8"
            );
        }
    }

    // =========================================================
    // CLUSTER STATUS API
    // =========================================================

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

    // =========================================================
    // HTTP RESPONSE
    // =========================================================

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

    // =========================================================
    // STOP SERVER
    // =========================================================

    public void stop() {

        if (server != null) {

            server.stop(0);

            server = null;
        }

        if (executor != null) {

            executor.shutdownNow();

            executor = null;
        }

        if (queryEngine != null) {

            try {

                queryEngine.close();

            } catch (IOException e) {

                e.printStackTrace();

            }

            queryEngine = null;
        }

        System.out.println("NEXUS DB Dashboard Stopped.");
    }

    @Override
    public void close() {
        stop();
    }
}
