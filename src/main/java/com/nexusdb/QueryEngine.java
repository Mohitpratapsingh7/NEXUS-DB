
package com.nexusdb;

import java.io.IOException;
import java.util.Map;

public class QueryEngine implements AutoCloseable {

    private final NexusRaftClient client;

    public QueryEngine() throws IOException {
        client = new NexusRaftClient();
        System.out.println("NEXUS DB Query Engine Started!");
    }

    public String execute(String query) throws Exception {

        if (query == null || query.isBlank()) {
            return "ERROR: Query cannot be empty.";
        }

        String[] parts = query.trim().split("\\s+", 3);

        String command = parts[0].toUpperCase();

        switch (command) {

            case "PUT" -> {
                if (parts.length < 3) {
                    return "Usage: PUT <key> <value>";
                }

                String key = parts[1];
                String value = parts[2];

                return client.put(key, value);
            }

            case "GET" -> {
                if (parts.length != 2) {
                    return "Usage: GET <key>";
                }

                String result = client.get(parts[1]);

                if ("NOT_FOUND".equals(result)) {
                    return "KEY NOT FOUND";
                }

                return "VALUE: " + result;
            }

            case "DELETE" -> {
                if (parts.length != 2) {
                    return "Usage: DELETE <key>";
                }

                return client.delete(parts[1]);
            }

            case "EXISTS" -> {
                if (parts.length != 2) {
                    return "Usage: EXISTS <key>";
                }

                boolean exists = client.exists(parts[1]);

                return exists
                        ? "KEY EXISTS"
                        : "KEY DOES NOT EXIST";
            }

            case "SCAN" -> {
                if (parts.length != 1) {
                    return "Usage: SCAN";
                }

                Map<String, String> records = client.scan();

                if (records.isEmpty()) {
                    return "NO RECORDS FOUND";
                }

                StringBuilder output = new StringBuilder();

                output.append("\n========== NEXUS DB RECORDS ==========\n");

                output.append(String.format(
                        "%-25s | %s%n",
                        "KEY",
                        "VALUE"
                ));

                output.append("-----------------------------------------------\n");

                for (Map.Entry<String, String> entry : records.entrySet()) {

                    output.append(String.format(
                            "%-25s | %s%n",
                            entry.getKey(),
                            entry.getValue()
                    ));
                }

                output.append("-----------------------------------------------\n");

                output.append("TOTAL RECORDS: ")
                        .append(records.size());

                return output.toString();
            }

            case "HELP" -> {
                return """
                        ========== NEXUS DB COMMANDS ==========

                        PUT <key> <value>  - Insert or update data
                        GET <key>          - Read data
                        DELETE <key>       - Delete data
                        EXISTS <key>       - Check whether key exists
                        SCAN               - Display all records
                        HELP               - Show available commands
                        EXIT               - Close query console

                        =======================================
                        """;
            }

            default -> {
                return "UNKNOWN COMMAND. Type HELP to see available commands.";
            }
        }
    }

    @Override
    public void close() throws IOException {
        client.close();
        System.out.println("NEXUS DB Query Engine Closed!");
    }
}
