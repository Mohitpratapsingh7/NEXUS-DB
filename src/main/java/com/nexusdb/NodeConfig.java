package com.nexusdb;

public record NodeConfig(
        String nodeId,
        String host,
        int apiPort,
        int raftPort,
        String dataPath
) {
    public NodeConfig {
        if (nodeId == null || nodeId.isBlank()) {
            throw new IllegalArgumentException("Node ID is required");
        }

        if (apiPort <= 0 || raftPort <= 0) {
            throw new IllegalArgumentException("Invalid port number");
        }

        if (dataPath == null || dataPath.isBlank()) {
            throw new IllegalArgumentException("Data path is required");
        }
    }

    public static NodeConfig node1() {
        return new NodeConfig(
                "node-1", "localhost", 8081, 6001, "data/node1"
        );
    }

    public static NodeConfig node2() {
        return new NodeConfig(
                "node-2", "localhost", 8082, 6002, "data/node2"
        );
    }

    public static NodeConfig node3() {
        return new NodeConfig(
                "node-3", "localhost", 8083, 6003, "data/node3"
        );
    }
}