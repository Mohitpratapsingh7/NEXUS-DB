package com.nexusdb;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.UUID;

import org.apache.ratis.conf.RaftProperties;
import org.apache.ratis.grpc.GrpcConfigKeys;
import org.apache.ratis.protocol.RaftGroup;
import org.apache.ratis.protocol.RaftGroupId;
import org.apache.ratis.protocol.RaftPeer;
import org.apache.ratis.protocol.RaftPeerId;
import org.apache.ratis.rpc.SupportedRpcType;
import org.apache.ratis.server.RaftServer;
import org.apache.ratis.server.RaftServer.Division;
import org.apache.ratis.server.RaftServerConfigKeys;
import org.apache.ratis.server.storage.RaftStorage;
import org.apache.ratis.thirdparty.com.google.protobuf.ByteString;

public class RaftNodeServer implements AutoCloseable {

    private final RaftServer server;

    private final RaftGroupId groupId;

    private final RaftConfig.RaftNode node;

    private final NexusStateMachine stateMachine;

    public RaftNodeServer(RaftConfig.RaftNode node) throws Exception {

        this.node = node;

        // 1. Create Raft Properties
        RaftProperties properties = new RaftProperties();

        // 2. Create Raft Storage Directory
        File storageDirectory = new File(node.dataPath());

        if (!storageDirectory.exists()
                && !storageDirectory.mkdirs()) {

            throw new IllegalStateException(
                    "Cannot create storage directory: "
                            + node.dataPath()
            );
        }

        RaftServerConfigKeys.setStorageDir(
                properties,
                List.of(storageDirectory)
        );

        // 3. Configure gRPC Port
        GrpcConfigKeys.Server.setPort(
                properties,
                node.raftPort()
        );

        // 4. Configure RPC Type
        org.apache.ratis.RaftConfigKeys.Rpc.setType(
                properties,
                SupportedRpcType.GRPC
        );

        // 5. Create Raft Peers
        List<RaftPeer> peers = RaftConfig.CLUSTER_NODES
                .stream()
                .map(n -> RaftPeer.newBuilder()
                        .setId(n.nodeId())
                        .setAddress(n.host() + ":" + n.raftPort())
                        .build())
                .toList();

        // 6. Convert Cluster UUID into 16 Bytes
        UUID clusterUUID = UUID.fromString(
                RaftConfig.CLUSTER_ID
        );

        ByteBuffer buffer = ByteBuffer.allocate(16);

        buffer.putLong(clusterUUID.getMostSignificantBits());
        buffer.putLong(clusterUUID.getLeastSignificantBits());

        // 7. Create Raft Group ID
        this.groupId = RaftGroupId.valueOf(
                ByteString.copyFrom(buffer.array())
        );

        // 8. Create Raft Group
        RaftGroup group = RaftGroup.valueOf(
                this.groupId,
                peers
        );

        // 9. Create Separate RocksDB Directory
        File rocksDBDirectory = new File(
                storageDirectory,
                "rocksdb"
        );

        if (!rocksDBDirectory.exists()
                && !rocksDBDirectory.mkdirs()) {

            throw new IllegalStateException(
                    "Cannot create RocksDB directory: "
                            + rocksDBDirectory.getAbsolutePath()
            );
        }

        // 10. Initialize RocksDB-backed State Machine
        this.stateMachine = new NexusStateMachine(
                rocksDBDirectory.getAbsolutePath()
        );

        // 11. Create Raft Server
        this.server = RaftServer.newBuilder()
                .setServerId(
                        RaftPeerId.valueOf(node.nodeId())
                )
                .setStateMachine(stateMachine)
                .setProperties(properties)
                .setGroup(group)
                .setOption(RaftStorage.StartupOption.RECOVER)
                .build();

        System.out.println(
                "Raft Node Configured: " + node.nodeId()
        );
    }

    // 12. Start Raft Server
    public void start() throws Exception {

        server.start();

        System.out.println(
                "Raft Server Started: " + node.nodeId()
        );

        System.out.println(
                "RocksDB Connected: " + node.nodeId()
        );
    }

    // 13. Get Leader Information
    public String getLeaderInfo() {

        try {

            Division division = server.getDivision(groupId);

            if (division == null) {
                return "Division not available";
            }

            var info = division.getInfo();

            String role = String.valueOf(
                    info.getCurrentRole()
            );

            String leaderId = info.getLeaderId() == null
                    ? "Unknown"
                    : info.getLeaderId().toString();

            boolean leaderReady = info.isLeaderReady();

            return "Role: " + role
                    + " | Leader: " + leaderId
                    + " | Ready: " + leaderReady;

        } catch (Exception e) {

            return "Status unavailable: " + e.getMessage();
        }
    }

    // 14. Get Node ID
    public String getNodeId() {

        return node.nodeId();
    }

    // 15. Close Raft Server and RocksDB
    @Override
    public void close() throws Exception {

        try {

            server.close();

        } finally {

            stateMachine.close();

            System.out.println(
                    "Raft Server Stopped: " + node.nodeId()
            );
        }
    }
}