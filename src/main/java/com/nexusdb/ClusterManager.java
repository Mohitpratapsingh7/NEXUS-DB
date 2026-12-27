package com.nexusdb;

import java.util.ArrayList;
import java.util.List;

public class ClusterManager {

    private final List<NodeServer> nodes = new ArrayList<>();

    private final RaftClusterManager raftCluster =
            new RaftClusterManager();

    private DashboardServer dashboard;

    public void startCluster() {

        System.out.println("================================");
        System.out.println("          NEXUS DB");
        System.out.println("================================");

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

            try {

                NodeServer node = new NodeServer(config);

                node.start();

                nodes.add(node);

            } catch (Exception e) {

                System.err.println(
                        "Failed to start " + config.nodeId()
                                + ": " + e.getMessage()
                );

                e.printStackTrace();
            }
        }

        // STEP 3: Start Dashboard
        System.out.println("\n[3] Starting Dashboard...");

        try {

            dashboard = new DashboardServer(
                    8090,
                    raftCluster::getClusterStatusJson
            );

            dashboard.start();

        } catch (Exception e) {

            System.err.println("Dashboard startup failed!");

            e.printStackTrace();
        }

        // Startup summary
        System.out.println("\n================================");
        System.out.println("      NEXUS DB STARTED");
        System.out.println("================================");

        System.out.println(
                "Raft Nodes: " + configurations.length
        );

        System.out.println(
                "HTTP API Nodes: " + nodes.size()
        );

        System.out.println(
                "Dashboard: http://localhost:8090"
        );

        System.out.println("================================");
    }

    public void stopCluster() {

        System.out.println("\nStopping NEXUS DB...");

        // Stop dashboard
        if (dashboard != null) {
            dashboard.stop();
        }

        // Stop HTTP API servers
        for (NodeServer node : nodes) {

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
        raftCluster.stopCluster();

        System.out.println("NEXUS DB Cluster Stopped!");
    }

    public static void main(String[] args) {

        ClusterManager cluster = new ClusterManager();

        Runtime.getRuntime().addShutdownHook(
                new Thread(cluster::stopCluster)
        );

        cluster.startCluster();

        // Keep monitoring Raft cluster
        cluster.raftCluster.monitorCluster();
    }
}