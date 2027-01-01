package com.nexusdb;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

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

    private final AtomicBoolean started = new AtomicBoolean(false);
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public RaftNodeServer(RaftConfig.RaftNode node) throws Exception {

        this.node = node;

        RaftProperties properties = new RaftProperties();

        File storageDirectory = new File(node.dataPath());

        if (!storageDirectory.exists() && !storageDirectory.mkdirs()) {
            throw new IllegalStateException(
                    "Cannot create storage directory: " + node.dataPath()
            );
        }

        RaftServerConfigKeys.setStorageDir(
                properties,
                List.of(storageDirectory)
        );

        GrpcConfigKeys.Server.setPort(
                properties,
                node.raftPort()
        );

        org.apache.ratis.RaftConfigKeys.Rpc.setType(
                properties,
                SupportedRpcType.GRPC
        );

        List<RaftPeer> peers = RaftConfig.CLUSTER_NODES.stream()
                .map(n -> RaftPeer.newBuilder()
                        .setId(n.nodeId())
                        .setAddress(n.host() + ":" + n.raftPort())
                        .build())
                .toList();

        UUID clusterUUID = UUID.fromString(RaftConfig.CLUSTER_ID);

        ByteBuffer buffer = ByteBuffer.allocate(16);
        buffer.putLong(clusterUUID.getMostSignificantBits());
        buffer.putLong(clusterUUID.getLeastSignificantBits());

        this.groupId = RaftGroupId.valueOf(
                ByteString.copyFrom(buffer.array())
        );

        RaftGroup group = RaftGroup.valueOf(groupId, peers);

        File rocksDBDirectory = new File(
                storageDirectory,
                "rocksdb"
        );

        if (!rocksDBDirectory.exists() && !rocksDBDirectory.mkdirs()) {
            throw new IllegalStateException(
                    "Cannot create RocksDB directory: "
                            + rocksDBDirectory.getAbsolutePath()
            );
        }

        this.stateMachine = new NexusStateMachine(
                rocksDBDirectory.getAbsolutePath()
        );

        System.out.println("[DEBUG] " + node.nodeId() + " - Before RaftServer build");

        this.server = RaftServer.newBuilder()
                .setServerId(RaftPeerId.valueOf(node.nodeId()))
                .setStateMachine(stateMachine)
                .setProperties(properties)
                .setGroup(group)
                .setOption(RaftStorage.StartupOption.RECOVER)
                .build();
        System.out.println("[DEBUG] " + node.nodeId() + " - After RaftServer build");

        System.out.println("Raft Node Configured: " + node.nodeId());
    }

    public synchronized void start() throws Exception {

        if (closed.get()) {
            throw new IllegalStateException(
                    node.nodeId() + " is already closed."
            );
        }

        if (started.get()) {
            System.out.println(node.nodeId() + " is already started.");
            return;
        }

        try {
            System.out.println("[DEBUG] " + node.nodeId() + " - Before server.start()");
            server.start();
            System.out.println("[DEBUG] " + node.nodeId() + " - After server.start()");
            started.set(true);

            System.out.println("Raft Server Started: " + node.nodeId());
            System.out.println("RocksDB Connected: " + node.nodeId());

        } catch (Exception e) {
            System.err.println(
                    "Raft startup failed for " + node.nodeId()
                            + ": " + e.getMessage()
            );
            throw e;
        }
    }

    public String getLeaderInfo() {

        try {

            Division division = server.getDivision(groupId);

            if (division == null) {
                return "Division not available";
            }

            var info = division.getInfo();

            String role = String.valueOf(info.getCurrentRole());

            String leaderId = info.getLeaderId() == null
                    ? "Unknown"
                    : info.getLeaderId().toString();

            return "Role: " + role
                    + " | Leader: " + leaderId
                    + " | Ready: " + info.isLeaderReady();

        } catch (Exception e) {
            return "Status unavailable: " + e.getMessage();
        }
    }

    public String getNodeId() {
        return node.nodeId();
    }

    @Override
    public synchronized void close() throws Exception {

        if (!closed.compareAndSet(false, true)) {
            return;
        }

        Exception failure = null;

        try {
            server.close();
        } catch (Exception e) {
            failure = e;
        }

        try {
            stateMachine.close();
        } catch (Exception e) {
            if (failure == null) {
                failure = e;
            } else {
                failure.addSuppressed(e);
            }
        }

        started.set(false);

        System.out.println("Raft Server Stopped: " + node.nodeId());

        if (failure != null) {
            throw failure;
        }
    }
}
