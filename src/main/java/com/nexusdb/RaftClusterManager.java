package com.nexusdb;

import java.util.ArrayList;
import java.util.List;

public class RaftClusterManager {

    private final List<RaftNodeServer> servers = new ArrayList<>();

    private boolean clusterStarted = false;

    public synchronized void startCluster() {

        if (clusterStarted) {
            System.out.println("Raft cluster is already started.");
            return;
        }

        System.out.println("================================");
        System.out.println("       NEXUS DB RAFT CLUSTER");
        System.out.println("================================");

        try {
            for (RaftConfig.RaftNode node : RaftConfig.CLUSTER_NODES) {
                startNodeInternal(node);
            }

            clusterStarted = true;
            System.out.println("\nStarted Raft Servers: " + servers.size());

        } catch (Exception e) {
            System.err.println("\nRAFT CLUSTER STARTUP FAILED: " + e.getMessage());
            stopCluster();

            throw new IllegalStateException(
                    "NEXUS DB Raft cluster could not start completely.", e
            );
        }
    }

    private void startNodeInternal(RaftConfig.RaftNode node) throws Exception {

        if (findServer(node.nodeId()) != null) {
            throw new IllegalStateException(node.nodeId() + " is already registered.");
        }

        System.out.println("Starting " + node.nodeId() + "...");

        RaftNodeServer server = new RaftNodeServer(node);
        servers.add(server);

        try {
            server.start();
            System.out.println(node.nodeId() + " started successfully.");
        } catch (Exception e) {
            servers.remove(server);
            try {
                server.close();
            } catch (Exception closeError) {
                e.addSuppressed(closeError);
            }
            throw e;
        }
    }

    public synchronized void stopNode(String nodeId) throws Exception {

        RaftNodeServer server = findServer(nodeId);

        if (server == null) {
            throw new IllegalArgumentException("Node not found or already stopped: " + nodeId);
        }

        System.out.println("Stopping individual Raft node: " + nodeId);

        server.close();
        servers.remove(server);

        System.out.println(nodeId + " stopped successfully.");
    }

    public synchronized void startNode(String nodeId) throws Exception {

        if (!clusterStarted) {
            throw new IllegalStateException("Raft cluster is not started.");
        }

        if (findServer(nodeId) != null) {
            throw new IllegalStateException(nodeId + " is already running.");
        }

        RaftConfig.RaftNode config = RaftConfig.CLUSTER_NODES.stream()
                .filter(n -> n.nodeId().equals(nodeId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown node: " + nodeId));

        startNodeInternal(config);
    }

    private RaftNodeServer findServer(String nodeId) {

        return servers.stream()
                .filter(s -> s.getNodeId().equals(nodeId))
                .findFirst()
                .orElse(null);
    }

    public synchronized String getNodeStatus(String nodeId) {

        RaftNodeServer server = findServer(nodeId);

        return server == null
                ? nodeId + " : STOPPED"
                : nodeId + " : " + server.getLeaderInfo();
    }

    public synchronized String getCurrentLeader() {

        for (RaftNodeServer server : servers) {
            String info = server.getLeaderInfo();

            if (info != null && info.contains("Role: LEADER")) {
                return server.getNodeId();
            }
        }

        return "Unknown";
    }

    public synchronized String getClusterStatusJson() {

        int totalNodes = RaftConfig.CLUSTER_NODES.size();
        int activeNodes = 0;

        String leader = "Unknown";
        List<String> nodeStatuses = new ArrayList<>();

        for (RaftConfig.RaftNode config : RaftConfig.CLUSTER_NODES) {

            RaftNodeServer server = findServer(config.nodeId());

            String role = "STOPPED";
            String leaderId = "Unknown";
            boolean ready = false;

            if (server != null) {

                String info = server.getLeaderInfo();

                if (info != null && !info.startsWith("Status unavailable")
                        && !info.equals("Division not available")) {

                    activeNodes++;

                    if (info.contains("Role: LEADER")) {
                        role = "LEADER";
                        leader = config.nodeId();
                    } else if (info.contains("Role: FOLLOWER")) {
                        role = "FOLLOWER";
                    } else if (info.contains("Role: CANDIDATE")) {
                        role = "CANDIDATE";
                    } else {
                        role = "UNKNOWN";
                    }

                    ready = !role.equals("UNKNOWN");

                    if (info.contains("Leader: ")) {
                        int start = info.indexOf("Leader: ") + 8;
                        int end = info.indexOf(" |", start);

                        if (end == -1) {
                            end = info.length();
                        }

                        leaderId = info.substring(start, end).trim();
                    }
                }
            }

            nodeStatuses.add("""
                    {
                        "nodeId": "%s",
                        "role": "%s",
                        "leader": "%s",
                        "ready": %s
                    }
                    """.formatted(config.nodeId(), role, leaderId, ready));
        }

        boolean healthy = activeNodes == totalNodes && !"Unknown".equals(leader);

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

            List<RaftNodeServer> snapshot;

            synchronized (this) {
                snapshot = new ArrayList<>(servers);
            }

            System.out.println("\n========== RAFT CLUSTER STATUS ==========");

            for (RaftNodeServer server : snapshot) {
                System.out.println(server.getNodeId() + " : " + server.getLeaderInfo());
            }

            System.out.println("=========================================");

            try {
                Thread.sleep(3000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public synchronized void stopCluster() {

        if (servers.isEmpty()) {
            clusterStarted = false;
            return;
        }

        System.out.println("\nStopping Raft Cluster...");

        for (int i = servers.size() - 1; i >= 0; i--) {
            RaftNodeServer server = servers.get(i);

            try {
                server.close();
            } catch (Exception e) {
                System.err.println(
                        "Error stopping " + server.getNodeId() + ": " + e.getMessage()
                );
            }
        }

        servers.clear();
        clusterStarted = false;

        System.out.println("NEXUS DB Raft Cluster Stopped!");
    }
}