package com.nexusdb;

import org.rocksdb.Options;
import org.rocksdb.RocksDB;
import org.rocksdb.RocksDBException;
import org.rocksdb.RocksIterator;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class StorageEngine implements AutoCloseable {

    private final RocksDB database;
    private final Options options;

    static {
        RocksDB.loadLibrary();
    }

    public StorageEngine(String databasePath) throws RocksDBException {

        try {
            Path path = Path.of(databasePath).toAbsolutePath();
            Files.createDirectories(path);

            options = new Options();
            options.setCreateIfMissing(true);

            database = RocksDB.open(options, path.toString());

        } catch (IOException e) {
            throw new RocksDBException(
                    "Unable to create database directory: " + e.getMessage()
            );
        }

        System.out.println("NEXUS DB Storage Engine Started!");
    }

    // PUT operation
    public void put(String key, String value) throws RocksDBException {

        database.put(
                key.getBytes(StandardCharsets.UTF_8),
                value.getBytes(StandardCharsets.UTF_8)
        );

        System.out.println("Data saved: " + key);
    }

    // GET operation
    public String get(String key) throws RocksDBException {

        byte[] value = database.get(
                key.getBytes(StandardCharsets.UTF_8)
        );

        if (value == null) {
            return null;
        }

        return new String(value, StandardCharsets.UTF_8);
    }

    // DELETE operation
    public void delete(String key) throws RocksDBException {

        database.delete(
                key.getBytes(StandardCharsets.UTF_8)
        );

        System.out.println("Data deleted: " + key);
    }

    // SCAN operation
    public Map<String, String> scan() {

        Map<String, String> records = new LinkedHashMap<>();

        try (RocksIterator iterator = database.newIterator()) {

            iterator.seekToFirst();

            while (iterator.isValid()) {

                String key = new String(
                        iterator.key(),
                        StandardCharsets.UTF_8
                );

                String value = new String(
                        iterator.value(),
                        StandardCharsets.UTF_8
                );

                records.put(key, value);

                iterator.next();
            }
        }

        return records;
    }

    // CLOSE STORAGE
    @Override
    public void close() {

        database.close();
        options.close();

        System.out.println("Storage Engine Closed!");
    }
}