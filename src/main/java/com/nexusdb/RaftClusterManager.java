package com.nexusdb;

import java.util.ArrayList;
import java.util.List;

public class RaftClusterManager {

    private final List<RaftNodeServer> servers = new ArrayList<>();

    private DashboardServer dashboardServer;

    public void startCluster() {

        System.out.println("================================");
        System.out.println("       NEXUS DB RAFT CLUSTER");
        System.out.println("================================");

        for (RaftConfig.RaftNode node : RaftConfig.CLUSTER_NODES) {

            try {
                RaftNodeServer server = new RaftNodeServer(node);

                server.start();

                servers.add(server);

            } catch (Exception e) {

                System.err.println(
                        "Failed to start " + node.nodeId()
                                + ": " + e.getMessage()
                );

                e.printStackTrace();
            }
        }

        System.out.println("\nStarted Raft Servers: " + servers.size());

        // Start Dashboard
        try {

            dashboardServer = new DashboardServer(
                    8090,
                    this::getClusterStatusJson
            );

            dashboardServer.start();

        } catch (Exception e) {

            System.err.println("Dashboard failed to start!");
            e.printStackTrace();
        }
    }

    public synchronized String getClusterStatusJson() {

        int totalNodes = RaftConfig.CLUSTER_NODES.size();
        int activeNodes = 0;

        String leader = "Unknown";

        List<String> nodeStatuses = new ArrayList<>();

        for (RaftNodeServer server : servers) {

            String info = server.getLeaderInfo();

            String nodeId = server.getNodeId();

            String role = "UNKNOWN";
            String leaderId = "Unknown";
            boolean ready = false;

            if (info != null
                    && !info.startsWith("Status unavailable")
                    && !info.equals("Division not available")) {

                ready = true;
                activeNodes++;

                if (info.contains("Role: LEADER")) {
                    role = "LEADER";
                } else if (info.contains("Role: FOLLOWER")) {
                    role = "FOLLOWER";
                }

                if (info.contains("Leader: ")) {

                    int start = info.indexOf("Leader: ") + 8;
                    int end = info.indexOf(" |", start);

                    if (end == -1) {
                        end = info.length();
                    }

                    leaderId = info.substring(start, end).trim();
                }

                if ("LEADER".equals(role)) {
                    leader = nodeId;
                }
            }

            String nodeJson = """
                    {
                        "nodeId": "%s",
                        "role": "%s",
                        "leader": "%s",
                        "ready": %s
                    }
                    """.formatted(
                    nodeId,
                    role,
                    leaderId,
                    ready
            );

            nodeStatuses.add(nodeJson);
        }

        boolean healthy =
                activeNodes == totalNodes
                        && !"Unknown".equals(leader);

        return """
                {
                    "totalNodes": %d,
                    "activeNodes": %d,
                    "clusterStatus": "%s",
                    "leader": "%s",
                    "nodes": [%s]
                }
                """.formatted(
                totalNodes,
                activeNodes,
                healthy ? "HEALTHY" : "DEGRADED",
                leader,
                String.join(",", nodeStatuses)
        );
    }

    public void monitorCluster() {

        while (!Thread.currentThread().isInterrupted()) {

            System.out.println(
                    "\n========== RAFT CLUSTER STATUS =========="
            );

            for (RaftNodeServer server : servers) {

                System.out.println(
                        server.getNodeId()
                                + " : "
                                + server.getLeaderInfo()
                );
            }

            System.out.println(
                    "========================================="
            );

            try {
                Thread.sleep(3000);

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public void stopCluster() {

        if (dashboardServer != null) {
            dashboardServer.stop();
        }

        for (RaftNodeServer server : servers) {

            try {
                server.close();

            } catch (Exception e) {

                System.err.println(
                        "Error stopping server: " + e.getMessage()
                );
            }
        }

        servers.clear();

        System.out.println("NEXUS DB Raft Cluster Stopped!");
    }

    public static void main(String[] args) {

        RaftClusterManager manager = new RaftClusterManager();

        Runtime.getRuntime().addShutdownHook(
                new Thread(manager::stopCluster)
        );

        manager.startCluster();

        manager.monitorCluster();
    }
}