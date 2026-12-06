# Northstar Bank — Java Banking Management System

A Java 17 banking-management project with two entry points:
- **Desktop:** Java Swing (com.rishi.bank.Main) with local SQLite for offline demonstration.
- **Web:** Spring Boot + Thymeleaf (com.rishi.bank.BankWebApplication) designed for Docker deployment on Render with TiDB Cloud (MySQL-compatible).

## Web application features
- Account registration and PIN sign-in
- Dashboard and account balance
- Deposit and withdrawal demo transactions
- Transaction history
- Session-based sign-in, CSRF protection, BCrypt PIN hashing
- TiDB Cloud persistence over verified TLS

> This is an academic/demo banking application, not a real financial institution. Do not use real customer data, real banking credentials, or real funds.

## Run the desktop application locally
Requires JDK 17 and Maven:
    mvn clean compile exec:java

## Run the web application locally
Set the TiDB environment variables listed below, then run:
    mvn spring-boot:run -Dspring-boot.run.main-class=com.rishi.bank.BankWebApplication
The web app listens on PORT (default 10000) and exposes /health.

## TiDB Cloud environment variables

Create a TiDB Cloud Starter cluster and database first. In the cluster's Connect dialog, copy its endpoint, port, username and password. Create the database/schema (for example, northstar_bank) before starting the application.

Set these environment variables locally or in Render:

| Variable | Value |
|---|---|
| TIDB_HOST | TiDB endpoint hostname only |
| TIDB_PORT | TiDB port, usually 4000 |
| TIDB_DATABASE | Existing database name, e.g. northstar_bank |
| TIDB_USER | TiDB database username from Connect |
| TIDB_PASSWORD | TiDB database password from Connect |

The application builds a JDBC URL using sslMode=VERIFY_IDENTITY. Keep the password out of Git and never paste it into source code. The tables are created automatically at application startup.

## Deploy to Render with Docker
1. Create a TiDB Cloud Starter cluster and create the northstar_bank database.
2. In TiDB Cloud, configure network access so the Render service can reach the cluster. Restrict access as much as your TiDB plan and Render networking allow.
3. In Render, choose New → Web Service, connect this repository, and select branch main.
4. Set Language/Runtime: Docker and Dockerfile path ./Dockerfile.
5. Set the five TIDB_* environment variables above in Render's Environment page. Mark the password as secret.
6. Set health check path to /health, then deploy.
7. Verify the Render URL loads the Northstar sign-in page and that registration creates a record in TiDB.

The included render.yaml can be used as a Blueprint reference. It deliberately leaves TiDB credentials unsupplied; enter them in Render's secret environment settings.

## Database notes
The web app uses TiDB/MySQL with DECIMAL(15,2) balances and transaction amounts, indexed transaction history, foreign keys, and TLS certificate/hostname verification. The desktop app continues to use SQLite when TiDB environment variables are absent.
