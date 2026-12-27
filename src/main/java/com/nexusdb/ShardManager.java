package com.nexusdb;

public class ShardManager {

    private final int totalShards;

    public ShardManager(int totalShards) {

        if (totalShards <= 0) {
            throw new IllegalArgumentException(
                    "Total shards must be greater than zero"
            );
        }

        this.totalShards = totalShards;

        System.out.println(
                "NEXUS DB Shard Manager Started!"
        );

        System.out.println(
                "Total Shards: " + totalShards
        );
    }

    public int getShardId(String key) {

        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException(
                    "Key cannot be empty"
            );
        }

        return Math.floorMod(
                key.hashCode(),
                totalShards
        );
    }

    public int getTotalShards() {
        return totalShards;
    }

    public String getShardInfo(String key) {

        int shardId = getShardId(key);

        return "Key: " + key
                + " | Assigned Shard: shard-" + shardId;
    }
}
