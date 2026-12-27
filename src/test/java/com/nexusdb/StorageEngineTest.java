package com.nexusdb;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class StorageEngineTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldSaveAndRetrieveData() throws Exception {

        String dbPath = tempDir.resolve("test-db").toString();

        try (StorageEngine storage = new StorageEngine(dbPath)) {

            storage.put("name", "NEXUS DB");

            String result = storage.get("name");

            assertEquals("NEXUS DB", result);
        }
    }

    @Test
    void shouldDeleteData() throws Exception {

        String dbPath = tempDir.resolve("delete-db").toString();

        try (StorageEngine storage = new StorageEngine(dbPath)) {

            storage.put("name", "Mohit");

            storage.delete("name");

            assertNull(storage.get("name"));
        }
    }

    @Test
    void shouldPersistDataAfterReopening() throws Exception {

        String dbPath = tempDir.resolve("persistent-db").toString();

        try (StorageEngine storage = new StorageEngine(dbPath)) {
            storage.put("project", "NEXUS DB");
        }

        try (StorageEngine storage = new StorageEngine(dbPath)) {

            String result = storage.get("project");

            assertEquals("NEXUS DB", result);
        }
    }
}
