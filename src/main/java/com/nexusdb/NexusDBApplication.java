package com.nexusdb;

public class NexusDBApplication {

    public static void main(String[] args) {

        System.out.println("================================");
        System.out.println("       WELCOME TO NEXUS DB      ");
        System.out.println("================================");

        String databasePath = "data/node1";

        try (StorageEngine storage = new StorageEngine(databasePath)) {

            // Insert data
            storage.put("name", "NEXUS DB");
            storage.put("version", "1.0");
            storage.put("type", "Distributed Database");

            // Read data
            System.out.println("\nReading Database:");

            System.out.println("Name: " + storage.get("name"));
            System.out.println("Version: " + storage.get("version"));
            System.out.println("Type: " + storage.get("type"));

        } catch (Exception e) {

            System.err.println("Database Error: " + e.getMessage());
            e.printStackTrace();
        }

        System.out.println("\nNEXUS DB Application Finished!");
    }
}