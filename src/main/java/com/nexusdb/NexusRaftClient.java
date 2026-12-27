
package com.nexusdb;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.apache.ratis.client.RaftClient;
import org.apache.ratis.conf.RaftProperties;
import org.apache.ratis.protocol.Message;
import org.apache.ratis.protocol.RaftGroup;
import org.apache.ratis.protocol.RaftGroupId;
import org.apache.ratis.protocol.RaftPeer;
import org.apache.ratis.rpc.SupportedRpcType;
import org.apache.ratis.thirdparty.com.google.protobuf.ByteString;

public class NexusRaftClient implements AutoCloseable {

    private final RaftClient client;

    private final Base64.Encoder encoder =
            Base64.getUrlEncoder().withoutPadding();

    private final Base64.Decoder decoder =
            Base64.getUrlDecoder();

    public NexusRaftClient() throws IOException {

        // Configure Raft properties
        RaftProperties properties = new RaftProperties();

        org.apache.ratis.RaftConfigKeys.Rpc.setType(
                properties,
                SupportedRpcType.GRPC
        );

        // Create Raft peers
        List<RaftPeer> peers = RaftConfig.CLUSTER_NODES
                .stream()
                .map(node -> RaftPeer.newBuilder()
                        .setId(node.nodeId())
                        .setAddress(node.host() + ":" + node.raftPort())
                        .build())
                .toList();

        // Convert UUID into 16 bytes
        UUID clusterUUID = UUID.fromString(RaftConfig.CLUSTER_ID);

        ByteBuffer buffer = ByteBuffer.allocate(16);
        buffer.putLong(clusterUUID.getMostSignificantBits());
        buffer.putLong(clusterUUID.getLeastSignificantBits());

        // Create Raft Group ID
        RaftGroupId groupId = RaftGroupId.valueOf(
                ByteString.copyFrom(buffer.array())
        );

        // Create Raft Group
        RaftGroup group = RaftGroup.valueOf(groupId, peers);

        // Create Raft Client
        client = RaftClient.newBuilder()
                .setProperties(properties)
                .setRaftGroup(group)
                .build();

        System.out.println("NEXUS DB Raft Client Connected!");
    }

    // PUT operation
    public String put(String key, String value) throws IOException {

        String command = "PUT|" + encode(key) + "|" + encode(value);

        Message message = Message.valueOf(
                ByteString.copyFromUtf8(command)
        );

        var reply = client.io().send(message);

        if (!reply.isSuccess()) {
            throw new IOException("PUT failed: " + reply);
        }

        return reply.getMessage().getContent().toStringUtf8();
    }

    // GET operation
    public String get(String key) throws IOException {

        String command = "GET|" + encode(key);

        Message message = Message.valueOf(
                ByteString.copyFromUtf8(command)
        );

        var reply = client.io().sendReadOnly(message);

        if (!reply.isSuccess()) {
            throw new IOException("GET failed: " + reply);
        }

        return reply.getMessage().getContent().toStringUtf8();
    }

    // DELETE operation
    public String delete(String key) throws IOException {

        String command = "DELETE|" + encode(key);

        Message message = Message.valueOf(
                ByteString.copyFromUtf8(command)
        );

        var reply = client.io().send(message);

        if (!reply.isSuccess()) {
            throw new IOException("DELETE failed: " + reply);
        }

        return reply.getMessage().getContent().toStringUtf8();
    }

    // EXISTS operation
    public boolean exists(String key) throws IOException {

        String command = "EXISTS|" + encode(key);

        Message message = Message.valueOf(
                ByteString.copyFromUtf8(command)
        );

        var reply = client.io().sendReadOnly(message);

        if (!reply.isSuccess()) {
            throw new IOException("EXISTS failed: " + reply);
        }

        String result = reply.getMessage()
                .getContent()
                .toStringUtf8();

        return Boolean.parseBoolean(result);
    }

    // SCAN operation
    public Map<String, String> scan() throws IOException {

        Map<String, String> records = new LinkedHashMap<>();

        Message message = Message.valueOf(
                ByteString.copyFromUtf8("SCAN")
        );

        var reply = client.io().sendReadOnly(message);

        if (!reply.isSuccess()) {
            throw new IOException("SCAN failed: " + reply);
        }

        String result = reply.getMessage()
                .getContent()
                .toStringUtf8();

        if (result.isBlank()) {
            return records;
        }

        String[] rows = result.split("\n");

        for (String row : rows) {

            if (row.isBlank()) {
                continue;
            }

            String[] parts = row.split("\\|", 2);

            if (parts.length != 2) {
                throw new IOException("Invalid SCAN response: " + row);
            }

            String key = decode(parts[0]);
            String value = decode(parts[1]);

            records.put(key, value);
        }

        return records;
    }

    // Encode data
    private String encode(String data) {

        return encoder.encodeToString(
                data.getBytes(StandardCharsets.UTF_8)
        );
    }

    // Decode data
    private String decode(String data) {

        return new String(
                decoder.decode(data),
                StandardCharsets.UTF_8
        );
    }

    // Close client
    @Override
    public void close() throws IOException {

        client.close();

        System.out.println("NEXUS DB Raft Client Closed!");
    }
}
