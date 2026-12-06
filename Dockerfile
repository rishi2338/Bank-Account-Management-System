# Build the Spring Boot application with Java 17
FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /workspace
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q clean package -DskipTests

# Run the packaged application on a lightweight Java 17 runtime
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /workspace/target/bank-account-management-1.0.0.jar /app/app.jar
EXPOSE 10000
ENV PORT=10000
ENTRYPOINT ["java","-XX:MaxRAMPercentage=75.0","-jar","/app/app.jar"]
