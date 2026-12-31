
package com.nexusdb;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import org.apache.ratis.client.RaftClient;
import org.apache.ratis.conf.RaftProperties;
import org.apache.ratis.protocol.Message;
import org.apache.ratis.protocol.RaftClientReply;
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

        RaftProperties properties = new RaftProperties();

        org.apache.ratis.RaftConfigKeys.Rpc.setType(
                properties,
                SupportedRpcType.GRPC
        );

        List<RaftPeer> peers = RaftConfig.CLUSTER_NODES
                .stream()
                .map(node -> RaftPeer.newBuilder()
                        .setId(node.nodeId())
                        .setAddress(node.host() + ":" + node.raftPort())
                        .build())
                .toList();

        UUID clusterUUID = UUID.fromString(RaftConfig.CLUSTER_ID);

        ByteBuffer buffer = ByteBuffer.allocate(16);
        buffer.putLong(clusterUUID.getMostSignificantBits());
        buffer.putLong(clusterUUID.getLeastSignificantBits());

        RaftGroupId groupId = RaftGroupId.valueOf(
                ByteString.copyFrom(buffer.array())
        );

        RaftGroup group = RaftGroup.valueOf(groupId, peers);

        client = RaftClient.newBuilder()
                .setProperties(properties)
                .setRaftGroup(group)
                .build();

        System.out.println("NEXUS DB Raft Client Connected!");
    }

    // ==========================================
    // SYNCHRONOUS OPERATIONS
    // Existing methods preserved
    // ==========================================

    public String put(String key, String value) throws IOException {

        Message message = createMessage(
                "PUT|" + encode(key) + "|" + encode(value)
        );

        return extractResult(client.io().send(message), "PUT");
    }

    public String get(String key) throws IOException {

        Message message = createMessage(
                "GET|" + encode(key)
        );

        return extractResult(
                client.io().sendReadOnly(message),
                "GET"
        );
    }

    public String delete(String key) throws IOException {

        Message message = createMessage(
                "DELETE|" + encode(key)
        );

        return extractResult(client.io().send(message), "DELETE");
    }

    public boolean exists(String key) throws IOException {

        Message message = createMessage(
                "EXISTS|" + encode(key)
        );

        String result = extractResult(
                client.io().sendReadOnly(message),
                "EXISTS"
        );

        return Boolean.parseBoolean(result);
    }

    public Map<String, String> scan() throws IOException {

        Map<String, String> records = new LinkedHashMap<>();

        Message message = createMessage("SCAN");

        String result = extractResult(
                client.io().sendReadOnly(message),
                "SCAN"
        );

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
                throw new IOException(
                        "Invalid SCAN response: " + row
                );
            }

            records.put(
                    decode(parts[0]),
                    decode(parts[1])
            );
        }

        return records;
    }

    // ==========================================
    // ASYNCHRONOUS OPERATIONS
    // ==========================================

    public CompletableFuture<String> putAsync(
            String key,
            String value
    ) {

        Message message = createMessage(
                "PUT|" + encode(key) + "|" + encode(value)
        );

        return sendAsync(message, "PUT");
    }

    public CompletableFuture<String> getAsync(String key) {

        Message message = createMessage(
                "GET|" + encode(key)
        );

        return sendReadOnlyAsync(message, "GET");
    }

    public CompletableFuture<String> deleteAsync(String key) {

        Message message = createMessage(
                "DELETE|" + encode(key)
        );

        return sendAsync(message, "DELETE");
    }

    public CompletableFuture<Boolean> existsAsync(String key) {

        Message message = createMessage(
                "EXISTS|" + encode(key)
        );

        return sendReadOnlyAsync(message, "EXISTS")
                .thenApply(Boolean::parseBoolean);
    }

    public CompletableFuture<Map<String, String>> scanAsync() {

        Message message = createMessage("SCAN");

        return sendReadOnlyAsync(message, "SCAN")
                .thenApply(this::parseScanResult);
    }

    // ==========================================
    // ASYNC HELPERS
    // ==========================================

    private CompletableFuture<String> sendAsync(
            Message message,
            String operation
    ) {

        return client.async()
                .send(message)
                .thenApply(reply ->
                        extractAsyncResult(reply, operation)
                );
    }

    private CompletableFuture<String> sendReadOnlyAsync(
            Message message,
            String operation
    ) {

        return client.async()
                .sendReadOnly(message)
                .thenApply(reply ->
                        extractAsyncResult(reply, operation)
                );
    }

    private String extractAsyncResult(
            RaftClientReply reply,
            String operation
    ) {

        if (!reply.isSuccess()) {
            throw new CompletionException(
                    new IOException(
                            operation + " failed: " + reply
                    )
            );
        }

        return reply.getMessage()
                .getContent()
                .toStringUtf8();
    }

    private Map<String, String> parseScanResult(String result) {

        Map<String, String> records = new LinkedHashMap<>();

        if (result.isBlank()) {
            return records;
        }

        for (String row : result.split("\n")) {

            if (row.isBlank()) {
                continue;
            }

            String[] parts = row.split("\\|", 2);

            if (parts.length != 2) {
                throw new CompletionException(
                        new IOException(
                                "Invalid SCAN response: " + row
                        )
                );
            }

            records.put(
                    decode(parts[0]),
                    decode(parts[1])
            );
        }

        return records;
    }

    // ==========================================
    // COMMON HELPERS
    // ==========================================

    private Message createMessage(String command) {

        return Message.valueOf(
                ByteString.copyFromUtf8(command)
        );
    }

    private String extractResult(
            RaftClientReply reply,
            String operation
    ) throws IOException {

        if (!reply.isSuccess()) {
            throw new IOException(
                    operation + " failed: " + reply
            );
        }

        return reply.getMessage()
                .getContent()
                .toStringUtf8();
    }

    private String encode(String data) {

        return encoder.encodeToString(
                data.getBytes(StandardCharsets.UTF_8)
        );
    }

    private String decode(String data) {

        return new String(
                decoder.decode(data),
                StandardCharsets.UTF_8
        );
    }

    // ==========================================
    // CLOSE CLIENT
    // ==========================================

    @Override
    public void close() throws IOException {

        client.close();

        System.out.println(
                "NEXUS DB Raft Client Closed!"
        );
    }
}
