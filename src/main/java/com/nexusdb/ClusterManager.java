package com.nexusdb;

import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.concurrent.CountDownLatch;

public class ClusterManager {

    private final List<NodeServer> nodes = new ArrayList<>();

    private final RaftClusterManager raftCluster =
            new RaftClusterManager();

    private DashboardServer dashboard;

    private boolean clusterStarted = false;
    private boolean clusterStarting = false;
    private boolean clusterStopped = false;

    public synchronized void startCluster() {

        if (clusterStarted || clusterStarting) {
            System.out.println("NEXUS DB is already running or starting.");
            return;
        }

        if (clusterStopped) {
            throw new IllegalStateException(
                    "This ClusterManager has already been stopped. Create a new instance."
            );
        }

        clusterStarting = true;

        System.out.println("================================");
        System.out.println("          NEXUS DB");
        System.out.println("================================");

        try {

            // STEP 1: Start Raft cluster
            System.out.println("\n[1] Starting Raft Cluster...");

            raftCluster.startCluster();

            // STEP 2: Start HTTP API servers
            System.out.println("\n[2] Starting HTTP API Servers...");

            NodeConfig[] configurations = {
                    NodeConfig.node1(),
                    NodeConfig.node2(),
                    NodeConfig.node3()
            };

            for (NodeConfig config : configurations) {

                System.out.println(
                        "Starting HTTP API: " + config.nodeId()
                );

                NodeServer node = new NodeServer(config);

                // Register before start for cleanup on failure.
                nodes.add(node);

                node.start();

                System.out.println(
                        "HTTP API started: " + config.nodeId()
                );
            }

            if (nodes.size() != configurations.length) {
                throw new IllegalStateException(
                        "Not all HTTP API nodes started."
                );
            }

            // STEP 3: Start Dashboard
            System.out.println("\n[3] Starting Dashboard...");

            dashboard = new DashboardServer(
                    8090,
                    raftCluster::getClusterStatusJson
            );

            dashboard.start();

            clusterStarted = true;

            System.out.println("\n================================");
            System.out.println("      NEXUS DB STARTED");
            System.out.println("================================");

            System.out.println("Raft Nodes: " + configurations.length);
            System.out.println("HTTP API Nodes: " + nodes.size());
            System.out.println("Dashboard: http://localhost:8090");
            System.out.println("================================");

        } catch (Exception e) {

            System.err.println("\nNEXUS DB STARTUP FAILED!");
            e.printStackTrace();

            stopResources();

            throw new IllegalStateException(
                    "NEXUS DB could not start completely.",
                    e
            );

        } finally {
            clusterStarting = false;
        }
    }

    public synchronized void stopCluster() {

        if (clusterStopped) {
            return;
        }

        clusterStopped = true;

        stopResources();
    }

    private void stopResources() {

        System.out.println("\nStopping NEXUS DB...");

        // Stop Dashboard
        if (dashboard != null) {
            try {
                dashboard.stop();
            } catch (Exception e) {
                System.err.println(
                        "Dashboard shutdown error: " + e.getMessage()
                );
            } finally {
                dashboard = null;
            }
        }

        // Stop HTTP API servers in reverse startup order
        for (int i = nodes.size() - 1; i >= 0; i--) {

            NodeServer node = nodes.get(i);

            try {
                node.stop();

            } catch (Exception e) {
                System.err.println(
                        "HTTP shutdown error: " + e.getMessage()
                );
            }
        }

        nodes.clear();

        // Stop Raft cluster
        try {
            raftCluster.stopCluster();
        } catch (Exception e) {
            System.err.println(
                    "Raft shutdown error: " + e.getMessage()
            );
        }

        clusterStarted = false;

        System.out.println("NEXUS DB Cluster Stopped!");
    }

    private void startControlConsole() {

        System.out.println("\n================================");
        System.out.println("      NEXUS DB CONTROL CONSOLE");
        System.out.println("================================");
        System.out.println("STATUS");
        System.out.println("LEADER");
        System.out.println("STOP node-1");
        System.out.println("START node-1");
        System.out.println("STOP node-2");
        System.out.println("START node-2");
        System.out.println("STOP node-3");
        System.out.println("START node-3");
        System.out.println("EXIT");
        System.out.println("================================");

        try (java.util.Scanner scanner =
                     new java.util.Scanner(System.in)) {

            while (clusterStarted && !clusterStopped) {

                System.out.print("\nNEXUS> ");

                if (!scanner.hasNextLine()) {
                    break;
                }

                String command = scanner.nextLine().trim();

                try {

                    if (command.equalsIgnoreCase("EXIT")) {
                        break;
                    }

                    else if (command.equalsIgnoreCase("STATUS")) {
                        System.out.println(
                                raftCluster.getClusterStatusJson()
                        );
                    }

                    else if (command.equalsIgnoreCase("LEADER")) {
                        System.out.println(
                                "Current Leader: "
                                        + raftCluster.getCurrentLeader()
                        );
                    }

                    else if (command.toUpperCase().startsWith("STOP ")) {
                        String nodeId = command.substring(5).trim();
                        raftCluster.stopNode(nodeId);
                    }

                    else if (command.toUpperCase().startsWith("START ")) {
                        String nodeId = command.substring(6).trim();
                        raftCluster.startNode(nodeId);
                    }

                    else {
                        System.out.println("Invalid command.");
                    }

                } catch (Exception e) {
                    System.err.println(
                            "COMMAND ERROR: " + e.getMessage()
                    );
                }
            }

        } finally {
            stopCluster();
        }
    }

    public static void main(String[] args) {

        ClusterManager cluster = new ClusterManager();

        Runtime.getRuntime().addShutdownHook(
                new Thread(cluster::stopCluster)
        );

        try {

            cluster.startCluster();

            String renderPort = System.getenv("PORT");

            if (renderPort == null || renderPort.isBlank()) {

                cluster.startControlConsole();

            } else {

                System.out.println("Cloud server mode enabled.");
                System.out.println("Interactive console disabled.");
                System.out.println("Render PORT: " + renderPort);
                System.out.println("NEXUS DB is running in cloud mode.");

                // Keep the JVM alive on Render.
                new CountDownLatch(1).await();
            }

        } catch (Exception e) {

            System.err.println(
                    "NEXUS DB FAILED: " + e.getMessage()
            );

            e.printStackTrace();

            cluster.stopCluster();
        }
    }
}