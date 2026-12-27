package com.nexusdb;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ShardedStorageEngineTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldStoreAndRetrieveData() throws Exception {

        try (ShardedStorageEngine storage =
                     new ShardedStorageEngine(
                             tempDir.resolve("database").toString(), 3)) {

            storage.put("name", "Mohit");

            String result = storage.get("name");

            assertEquals("Mohit", result);
        }
    }

    @Test
    void shouldDeleteData() throws Exception {

        try (ShardedStorageEngine storage =
                     new ShardedStorageEngine(
                             tempDir.resolve("delete-db").toString(), 3)) {

            storage.put("city", "Mathura");

            storage.delete("city");

            assertNull(storage.get("city"));
        }
    }

    @Test
    void shouldAssignKeysToValidShards() throws Exception {

        try (ShardedStorageEngine storage =
                     new ShardedStorageEngine(
                             tempDir.resolve("shard-db").toString(), 3)) {

            int shardId = storage.getShardId("course");

            assertTrue(shardId >= 0);
            assertTrue(shardId < 3);
        }
    }

    @Test
    void shouldPersistDataAfterRestart() throws Exception {

        String databasePath =
                tempDir.resolve("persistent-db").toString();

        try (ShardedStorageEngine storage =
                     new ShardedStorageEngine(databasePath, 3)) {

            storage.put("project", "NEXUS DB");
        }

        try (ShardedStorageEngine storage =
                     new ShardedStorageEngine(databasePath, 3)) {

            assertEquals("NEXUS DB", storage.get("project"));
        }
    }
}
