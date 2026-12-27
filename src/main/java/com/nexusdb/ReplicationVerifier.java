package com.nexusdb;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.rocksdb.RocksDBException;

public class ReplicationVerifier {

    private static final int TOTAL_SHARDS = 3;

    public static void main(String[] args) {

        ShardManager shardManager =
                new ShardManager(TOTAL_SHARDS);

        Map<Integer, String> shardKeys = new HashMap<>();

        // Generate the same keys used by ShardingTest
        for (int i = 0; shardKeys.size() < TOTAL_SHARDS; i++) {

            String key = "shard-test-key-" + i;

            int shardId = shardManager.getShardId(key);

            shardKeys.putIfAbsent(shardId, key);
        }

        String[] nodes = {
                "node1",
                "node2",
                "node3"
        };

        int successfulChecks = 0;
        int totalChecks = TOTAL_SHARDS * nodes.length;

        System.out.println(
                "\n===== NEXUS DB FINAL SHARD REPLICATION TEST ====="
        );

        for (String node : nodes) {

            System.out.println("\nChecking " + node);

            for (int shardId = 0;
                    shardId < TOTAL_SHARDS;
                    shardId++) {

                String key = shardKeys.get(shardId);

                String expectedValue =
                        "Data stored in shard-" + shardId;

                String databasePath = Path.of(
                        "data",
                        "raft",
                        node,
                        "rocksdb",
                        "shard-" + shardId
                ).toString();

                try (StorageEngine storage =
                             new StorageEngine(databasePath)) {

                    String actualValue = storage.get(key);

                    if (expectedValue.equals(actualValue)) {

                        successfulChecks++;

                        System.out.println(
                                "shard-" + shardId
                                + " : REPLICATION VERIFIED"
                        );

                    } else {

                        System.out.println(
                                "shard-" + shardId
                                + " : REPLICATION FAILED"
                        );
                    }

                } catch (RocksDBException e) {

                    System.out.println(
                            "shard-" + shardId
                            + " : ERROR - " + e.getMessage()
                    );
                }
            }
        }

        System.out.println("\n===== FINAL RESULT =====");

        System.out.println(
                "Successful Checks: "
                + successfulChecks + "/" + totalChecks
        );

        if (successfulChecks == totalChecks) {

            System.out.println(
                    "RESULT: ALL 3 SHARDS REPLICATED ON ALL 3 NODES"
            );

        } else {

            System.out.println(
                    "RESULT: SHARD REPLICATION VERIFICATION FAILED"
            );
        }
    }
}