package com.nexusdb;

import org.rocksdb.RocksDBException;

public class ShardingDemo {

    public static void main(String[] args) {

        String databasePath = "data/sharded-db";

        int totalShards = 3;

        try (ShardedStorageEngine storage =
                     new ShardedStorageEngine(databasePath, totalShards)) {

            System.out.println("\n================================");
            System.out.println("     NEXUS DB SHARDING TEST");
            System.out.println("================================");

            // Insert records
            System.out.println("\n1. INSERTING DATA");

            storage.put("name", "Mohit");
            storage.put("city", "Mathura");
            storage.put("course", "BTech");
            storage.put("project", "NEXUS DB");
            storage.put("language", "Java");

            // Display shard distribution
            System.out.println("\n2. SHARD DISTRIBUTION");

            String[] keys = {
                    "name", "city", "course",
                    "project", "language"
            };

            for (String key : keys) {

                System.out.println(
                        storage.getShardId(key)
                                + " <- " + key
                );
            }

            // Retrieve records
            System.out.println("\n3. READING DATA");

            for (String key : keys) {

                String value = storage.get(key);

                System.out.println(
                        key + " = " + value
                );
            }

            // Delete record
            System.out.println("\n4. DELETE TEST");

            storage.delete("city");

            String deletedValue = storage.get("city");

            if (deletedValue == null) {
                System.out.println("DELETE VERIFICATION: PASSED");
            } else {
                System.out.println("DELETE VERIFICATION: FAILED");
            }

            System.out.println("\n================================");
            System.out.println("     SHARDING TEST COMPLETED");
            System.out.println("================================");

        } catch (RocksDBException e) {

            System.err.println("Sharding Test Failed!");
            e.printStackTrace();
        }
    }
}
