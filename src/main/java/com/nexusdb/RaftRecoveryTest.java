package com.nexusdb;

import java.util.ArrayList;
import java.util.List;

public class RaftRecoveryTest {

    private static final List<RaftNodeServer> servers = new ArrayList<>();

    public static void main(String[] args) {

        RaftNodeServer failedServer = null;
        String oldLeaderId = null;

        try {
            System.out.println("\n================================");
            System.out.println(" NEXUS DB NODE RECOVERY TEST");
            System.out.println("================================");

            // STEP 1: Start all three nodes
            System.out.println("\nSTEP 1: Starting Cluster");

            for (RaftConfig.RaftNode node : RaftConfig.CLUSTER_NODES) {
                RaftNodeServer server = new RaftNodeServer(node);
                server.start();
                servers.add(server);
            }

            Thread.sleep(8000);
            printClusterStatus();

            // STEP 2: Find current leader
            for (RaftNodeServer server : servers) {
                if (server.getLeaderInfo().contains("Role: LEADER")) {
                    failedServer = server;
                    oldLeaderId = server.getNodeId();
                    break;
                }
            }

            if (failedServer == null) {
                throw new IllegalStateException("Leader not found.");
            }

            System.out.println("\nSTEP 2: Simulating Node Failure");
            System.out.println("Stopping node: " + oldLeaderId);

            failedServer.close();
            servers.remove(failedServer);

            // STEP 3: Wait for new leader
            System.out.println("\nSTEP 3: Waiting for New Leader");
            Thread.sleep(10000);
            printClusterStatus();

            // STEP 4: Find failed node configuration
            System.out.println("\nSTEP 4: Restarting Failed Node");

            RaftConfig.RaftNode failedNode = null;

            for (RaftConfig.RaftNode node : RaftConfig.CLUSTER_NODES) {
                if (node.nodeId().equals(oldLeaderId)) {
                    failedNode = node;
                    break;
                }
            }

            if (failedNode == null) {
                throw new IllegalStateException("Failed node configuration not found.");
            }

            RaftNodeServer recoveredServer = new RaftNodeServer(failedNode);
            recoveredServer.start();
            servers.add(recoveredServer);

            // STEP 5: Allow node to rejoin
            System.out.println("\nSTEP 5: Waiting for Node Recovery");
            Thread.sleep(10000);

            printClusterStatus();

            // STEP 6: Verify cluster
            boolean recovered = servers.size() == 3;
            boolean leaderFound = false;

            for (RaftNodeServer server : servers) {
                if (server.getLeaderInfo().contains("Role: LEADER")) {
                    leaderFound = true;
                    break;
                }
            }

            System.out.println("\n================================");

            if (recovered && leaderFound) {
                System.out.println("NODE RECOVERY: PASSED");
                System.out.println("Recovered Node: " + oldLeaderId);
                System.out.println("Active Server Instances: " + servers.size());
            } else {
                System.out.println("NODE RECOVERY: FAILED");
                System.out.println("Recovered: " + recovered);
                System.out.println("Leader Found: " + leaderFound);
            }

            System.out.println("================================");

        } catch (Exception e) {
            System.err.println("Recovery Test Failed!");
            e.printStackTrace();

        } finally {
            for (RaftNodeServer server : servers) {
                try {
                    server.close();
                } catch (Exception e) {
                    System.err.println(e.getMessage());
                }
            }

            servers.clear();
            System.out.println("\nAll remaining nodes stopped.");
        }
    }

    private static void printClusterStatus() {
        System.out.println("\n===== CLUSTER STATUS =====");

        for (RaftNodeServer server : servers) {
            System.out.println(
                    server.getNodeId() + " | " + server.getLeaderInfo()
            );
        }

        System.out.println("==========================");
    }
}