package com.nexusdb;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public class ShardingTest {

    private static final int TOTAL_SHARDS = 3;

    public static void main(String[] args) {

        ShardManager shardManager =
                new ShardManager(TOTAL_SHARDS);

        Map<Integer, String> shardKeys = new HashMap<>();

        // Find one unique key for every shard
        for (int i = 0; shardKeys.size() < TOTAL_SHARDS; i++) {

            String key = "shard-test-key-" + i;

            int shardId = shardManager.getShardId(key);

            shardKeys.putIfAbsent(shardId, key);
        }

        System.out.println("\n===== NEXUS DB SHARDING TEST =====");

        try (NexusRaftClient client = new NexusRaftClient()) {

            // PUT operation
            System.out.println("\n1. STORING DATA");

            for (int shardId = 0; shardId < TOTAL_SHARDS; shardId++) {

                String key = shardKeys.get(shardId);
                String value = "Data stored in shard-" + shardId;

                String result = client.put(key, value);

                System.out.println(
                        key + " -> shard-" + shardId
                );

                System.out.println(result);
            }

            // GET operation
            System.out.println("\n2. READING DATA");

            boolean allPassed = true;

            for (int shardId = 0; shardId < TOTAL_SHARDS; shardId++) {

                String key = shardKeys.get(shardId);

                String expectedValue =
                        "Data stored in shard-" + shardId;

                String actualValue = client.get(key);

                if (expectedValue.equals(actualValue)) {

                    System.out.println(
                            "shard-" + shardId + " : READ SUCCESS"
                    );

                } else {

                    allPassed = false;

                    System.out.println(
                            "shard-" + shardId + " : READ FAILED"
                    );
                }
            }

            System.out.println("\n===== FINAL RESULT =====");

            System.out.println(
                    "SHARD DISTRIBUTION: "
                    + (shardKeys.size() == TOTAL_SHARDS
                    ? "PASSED"
                    : "FAILED")
            );

            System.out.println(
                    "DATA VERIFICATION: "
                    + (allPassed ? "PASSED" : "FAILED")
            );

        } catch (IOException e) {

            System.err.println("Sharding Test Failed!");
            e.printStackTrace();
        }
    }
}
