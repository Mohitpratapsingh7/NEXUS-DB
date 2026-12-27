
package com.nexusdb;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.apache.ratis.protocol.Message;
import org.apache.ratis.statemachine.TransactionContext;
import org.apache.ratis.statemachine.impl.BaseStateMachine;
import org.apache.ratis.thirdparty.com.google.protobuf.ByteString;
import org.rocksdb.RocksDBException;

public class NexusStateMachine extends BaseStateMachine {

    private static final int TOTAL_SHARDS = 3;

    private final ShardedStorageEngine storage;

    private final Base64.Decoder decoder =
            Base64.getUrlDecoder();

    private final Base64.Encoder encoder =
            Base64.getUrlEncoder().withoutPadding();

    public NexusStateMachine(String databasePath)
            throws RocksDBException {

        storage = new ShardedStorageEngine(
                databasePath,
                TOTAL_SHARDS
        );

        System.out.println(
                "NEXUS DB Sharded State Machine Started!"
        );

        System.out.println(
                "Total Shards: " + TOTAL_SHARDS
        );
    }

    // WRITE OPERATIONS: PUT and DELETE
    @Override
    public CompletableFuture<Message> applyTransaction(
            TransactionContext trx) {

        try {

            String command = trx.getLogEntry()
                    .getStateMachineLogEntry()
                    .getLogData()
                    .toStringUtf8();

            String[] parts = command.split("\\|", -1);

            String result;

            switch (parts[0]) {

                case "PUT" -> {

                    if (parts.length != 3) {
                        throw new IllegalArgumentException(
                                "Invalid PUT command"
                        );
                    }

                    String key = decode(parts[1]);
                    String value = decode(parts[2]);

                    int shardId = storage.getShardId(key);

                    storage.put(key, value);

                    result = "PUT SUCCESSFUL | Shard: shard-"
                            + shardId;
                }

                case "DELETE" -> {

                    if (parts.length != 2) {
                        throw new IllegalArgumentException(
                                "Invalid DELETE command"
                        );
                    }

                    String key = decode(parts[1]);

                    int shardId = storage.getShardId(key);

                    storage.delete(key);

                    result = "DELETE SUCCESSFUL | Shard: shard-"
                            + shardId;
                }

                default -> throw new IllegalArgumentException(
                        "Unsupported write command: " + parts[0]
                );
            }

            return CompletableFuture.completedFuture(
                    Message.valueOf(
                            ByteString.copyFromUtf8(result)
                    )
            );

        } catch (Exception e) {

            return CompletableFuture.failedFuture(e);
        }
    }

    // READ OPERATIONS: GET, EXISTS and SCAN
    @Override
    public CompletableFuture<Message> query(Message request) {

        try {

            String command = request.getContent()
                    .toStringUtf8();

            String[] parts = command.split("\\|", -1);

            String result;

            switch (parts[0]) {

                case "GET" -> {

                    if (parts.length != 2) {
                        throw new IllegalArgumentException(
                                "Invalid GET command"
                        );
                    }

                    String key = decode(parts[1]);

                    int shardId = storage.getShardId(key);

                    String value = storage.get(key);

                    result = value == null
                            ? "NOT_FOUND"
                            : value;

                    System.out.println(
                            "GET Key: " + key
                            + " | Reading from shard-" + shardId
                    );
                }

                case "EXISTS" -> {

                    if (parts.length != 2) {
                        throw new IllegalArgumentException(
                                "Invalid EXISTS command"
                        );
                    }

                    String key = decode(parts[1]);

                    result = String.valueOf(
                            storage.get(key) != null
                    );
                }

                case "SCAN" -> {

                    if (parts.length != 1) {
                        throw new IllegalArgumentException(
                                "Invalid SCAN command"
                        );
                    }

                    Map<String, String> records =
                            storage.scan();

                    StringBuilder output =
                            new StringBuilder();

                    for (Map.Entry<String, String> entry
                            : records.entrySet()) {

                        String encodedKey =
                                encode(entry.getKey());

                        String encodedValue =
                                encode(entry.getValue());

                        output.append(encodedKey)
                                .append("|")
                                .append(encodedValue)
                                .append("\n");
                    }

                    result = output.toString();
                }

                default -> throw new IllegalArgumentException(
                        "Unsupported query: " + parts[0]
                );
            }

            return CompletableFuture.completedFuture(
                    Message.valueOf(
                            ByteString.copyFromUtf8(result)
                    )
            );

        } catch (Exception e) {

            return CompletableFuture.failedFuture(e);
        }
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

    @Override
    public void close() throws IOException {

        storage.close();

        super.close();

        System.out.println(
                "NEXUS DB Sharded State Machine Closed!"
        );
    }
}
