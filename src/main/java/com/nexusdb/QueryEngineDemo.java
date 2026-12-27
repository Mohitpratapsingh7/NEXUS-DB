package com.nexusdb;

import java.util.Scanner;

public class QueryEngineDemo {

    public static void main(String[] args) {

        System.out.println("\n================================");
        System.out.println("       NEXUS DB QUERY ENGINE");
        System.out.println("================================");

        System.out.println("Type HELP for available commands.");
        System.out.println("Type EXIT to close NEXUS DB.");

        try (
            QueryEngine engine = new QueryEngine();
            Scanner scanner = new Scanner(System.in)
        ) {

            while (true) {

                System.out.print("\nNEXUS DB > ");

                String query = scanner.nextLine().trim();

                if (query.equalsIgnoreCase("EXIT")) {

                    System.out.println("Closing NEXUS DB...");
                    break;
                }

                String result = engine.execute(query);

                System.out.println(result);
            }

        } catch (Exception e) {

            System.err.println("QUERY ENGINE ERROR!");
            e.printStackTrace();
        }

        System.out.println("\nNEXUS DB TERMINATED.");
    }
}