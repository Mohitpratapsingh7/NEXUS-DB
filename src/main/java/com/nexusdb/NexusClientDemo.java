
package com.nexusdb;

public class NexusClientDemo {

    public static void main(String[] args) {

        try (NexusRaftClient client = new NexusRaftClient()) {

            System.out.println("\n===== NEXUS DB REPLICATION TEST =====");

            String key = "replication-test";
            String value = "NEXUS DB Distributed Database";

            // PUT operation
            System.out.println("\n1. PUT Operation");

            String putResult = client.put(key, value);

            System.out.println("PUT Result: " + putResult);

            // GET operation
            System.out.println("\n2. GET Operation");

            String getResult = client.get(key);

            System.out.println("GET Result: " + getResult);

            // Verification
            System.out.println("\n3. DATA VERIFICATION");

            if (value.equals(getResult)) {
                System.out.println("DATA VERIFICATION: PASSED");
            } else {
                System.out.println("DATA VERIFICATION: FAILED");
            }

            System.out.println("\n===== TEST COMPLETED =====");

        } catch (Exception e) {

            System.err.println("Replication Test Failed!");

            e.printStackTrace();
        }
    }
}
