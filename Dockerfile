# Stage 1: Build application
FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /app

COPY pom.xml .
COPY src ./src

RUN mvn -DskipTests package dependency:copy-dependencies -DoutputDirectory=target/dependency

# Stage 2: Run application
FROM eclipse-temurin:21-jre

WORKDIR /app

COPY --from=build /app/target/classes ./target/classes
COPY --from=build /app/target/dependency ./target/dependency

EXPOSE 6001 6002 6003 8090

CMD ["java", "-cp", "target/classes:target/dependency/*", "com.nexusdb.RaftClusterManager"]