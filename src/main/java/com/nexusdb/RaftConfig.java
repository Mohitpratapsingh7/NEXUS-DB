package com.nexusdb;

import java.util.List;

public final class RaftConfig {

    private RaftConfig() {
    }

    // Raft Cluster Configuration
 public static final String CLUSTER_ID =
        "123e4567-e89b-12d3-a456-426614174000";

    public static final int ELECTION_TIMEOUT_MS = 3000;

    public static final int HEARTBEAT_INTERVAL_MS = 500;

    // Raft Nodes
    public record RaftNode(
            String nodeId,
            String host,
            int raftPort,
            String dataPath
    ) {
    }

    public static final RaftNode NODE_1 =
            new RaftNode("node-1", "localhost", 6001, "data/raft/node1");

    public static final RaftNode NODE_2 =
            new RaftNode("node-2", "localhost", 6002, "data/raft/node2");

    public static final RaftNode NODE_3 =
            new RaftNode("node-3", "localhost", 6003, "data/raft/node3");

    public static final List<RaftNode> CLUSTER_NODES =
            List.of(NODE_1, NODE_2, NODE_3);

}