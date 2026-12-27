package com.nexusdb;

import org.rocksdb.RocksDBException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ShardedStorageEngine implements AutoCloseable {

    private final ShardManager shardManager;
    private final List<StorageEngine> shards;

    public ShardedStorageEngine(String basePath, int totalShards)
            throws RocksDBException {

        shardManager = new ShardManager(totalShards);
        shards = new ArrayList<>();

        for (int i = 0; i < totalShards; i++) {

            String shardPath = basePath + "/shard-" + i;

            StorageEngine storage = new StorageEngine(shardPath);

            shards.add(storage);

            System.out.println(
                    "Shard " + i + " initialized: " + shardPath
            );
        }

        System.out.println("NEXUS DB Sharded Storage Started!");
    }

    public void put(String key, String value)
            throws RocksDBException {

        int shardId = shardManager.getShardId(key);

        shards.get(shardId).put(key, value);

        System.out.println("Data stored in shard-" + shardId);
    }

    public String get(String key)
            throws RocksDBException {

        int shardId = shardManager.getShardId(key);

        System.out.println("Reading from shard-" + shardId);

        return shards.get(shardId).get(key);
    }

    public void delete(String key)
            throws RocksDBException {

        int shardId = shardManager.getShardId(key);

        shards.get(shardId).delete(key);

        System.out.println("Data deleted from shard-" + shardId);
    }

    // SCAN ALL SHARDS
    public Map<String, String> scan() {

        Map<String, String> allRecords = new LinkedHashMap<>();

        for (int i = 0; i < shards.size(); i++) {

            Map<String, String> shardRecords =
                    shards.get(i).scan();

            allRecords.putAll(shardRecords);
        }

        return allRecords;
    }

    public int getTotalShards() {
        return shardManager.getTotalShards();
    }

    public int getShardId(String key) {
        return shardManager.getShardId(key);
    }

    @Override
    public void close() {

        for (StorageEngine shard : shards) {
            shard.close();
        }

        System.out.println("NEXUS DB Sharded Storage Closed!");
    }
}