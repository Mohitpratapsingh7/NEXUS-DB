package com.nexusdb;

import java.util.ArrayList;
import java.util.List;

public class RaftFaultToleranceTest {

    private static final List<RaftNodeServer> servers =
            new ArrayList<>();

    private static final long ELECTION_WAIT_MS = 30000;
    private static final long POLL_INTERVAL_MS = 1000;

    public static void main(String[] args) {

        try {
            System.out.println("\n================================");
            System.out.println(" NEXUS DB FAULT TOLERANCE TEST");
            System.out.println("================================");

            // STEP 1: Start all three nodes
            System.out.println("\nSTEP 1: Starting Raft Cluster");

            for (RaftConfig.RaftNode node : RaftConfig.CLUSTER_NODES) {
                RaftNodeServer server = new RaftNodeServer(node);
                server.start();
                servers.add(server);
            }

            System.out.println("All three nodes started.");

            // STEP 2: Wait for initial leader
            System.out.println("\nSTEP 2: Waiting for Initial Leader");

            RaftNodeServer leader = waitForLeader(ELECTION_WAIT_MS);

            if (leader == null) {
                System.out.println("FAULT TOLERANCE: FAILED");
                System.out.println("Initial leader was not elected.");
                return;
            }

            String failedLeaderId = leader.getNodeId();

            printClusterStatus();

            System.out.println("\nCurrent Leader: " + failedLeaderId);

            // STEP 3: Stop current leader
            System.out.println("\nSTEP 3: Simulating Leader Failure");

            leader.close();
            servers.remove(leader);

            System.out.println("Leader stopped: " + failedLeaderId);

            // STEP 4: Wait for new leader
            System.out.println("\nSTEP 4: Waiting for New Leader");

            RaftNodeServer newLeader =
                    waitForNewLeader(failedLeaderId, ELECTION_WAIT_MS);

            printClusterStatus();

            // STEP 5: Verify result
            System.out.println("\n================================");

            if (newLeader != null) {
                System.out.println("FAULT TOLERANCE: PASSED");
                System.out.println("Old Leader: " + failedLeaderId);
                System.out.println("New Leader: " + newLeader.getNodeId());
            } else {
                System.out.println("FAULT TOLERANCE: FAILED");
                System.out.println("New leader was not confirmed.");
            }

            System.out.println("================================");

        } catch (Exception e) {
            System.err.println("Fault Tolerance Test Failed!");
            e.printStackTrace();

        } finally {
            // Stop remaining nodes
            for (RaftNodeServer server : servers) {
                try {
                    server.close();
                } catch (Exception e) {
                    System.err.println(
                            "Error stopping node: " + e.getMessage()
                    );
                }
            }

            servers.clear();
            System.out.println("\nRemaining nodes stopped.");
        }
    }

    private static RaftNodeServer waitForLeader(long timeout)
            throws InterruptedException {

        long startTime = System.currentTimeMillis();

        while (System.currentTimeMillis() - startTime < timeout) {

            for (RaftNodeServer server : servers) {
                String info = server.getLeaderInfo();

                if (info.contains("Role: LEADER")) {
                    System.out.println(
                            "Leader elected: " + server.getNodeId()
                    );
                    return server;
                }
            }

            System.out.println("Waiting for initial leader election...");
            Thread.sleep(POLL_INTERVAL_MS);
        }

        return null;
    }

    private static RaftNodeServer waitForNewLeader(
            String oldLeaderId, long timeout)
            throws InterruptedException {

        long startTime = System.currentTimeMillis();

        while (System.currentTimeMillis() - startTime < timeout) {

            for (RaftNodeServer server : servers) {

                String info = server.getLeaderInfo();

                if (info.contains("Role: LEADER")
                        && !server.getNodeId().equals(oldLeaderId)) {

                    System.out.println(
                            "New leader elected: " + server.getNodeId()
                    );

                    return server;
                }
            }

            System.out.println("Waiting for new leader election...");
            Thread.sleep(POLL_INTERVAL_MS);
        }

        return null;
    }

    private static void printClusterStatus() {

        System.out.println("\n===== CLUSTER STATUS =====");

        for (RaftNodeServer server : servers) {
            System.out.println(
                    server.getNodeId()
                            + " | "
                            + server.getLeaderInfo()
            );
        }

        System.out.println("==========================");
    }
}