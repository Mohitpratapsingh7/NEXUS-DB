# NEXUS DB - Distributed Database Management System

A Java-based mini distributed database prototype.

## Features
- Three-node Raft cluster
- Leader election using Apache Ratis
- Data replication
- Three logical shards
- Fault tolerance and node recovery
- RocksDB persistent storage
- Key-value query engine
- Real-time monitoring dashboard
- Docker deployment

## Technology Stack
Java 21, Apache Ratis, RocksDB, Maven, gRPC, JUnit 5, Docker

## Architecture
Three Raft nodes: one leader and two followers. Each node maintains three logical RocksDB shards.

Note: Current Docker deployment runs all three Raft processes inside one container. This is an educational prototype.

## Query Operations
- PUT: Insert or update data
- GET: Retrieve data
- DELETE: Delete data
- EXISTS: Check key existence
- SCAN: Display records

## Run Locally
git clone https://github.com/Mohitpratapsingh7/NEXUS-DB.git
cd NEXUS-DB
mvn compile
mvn test

## Dashboard
[🌐 Open Live NEXUS DB Dashboard](https://nexus-db-2b9u.onrender.com)

## Author
Mohit Pratap Singh
