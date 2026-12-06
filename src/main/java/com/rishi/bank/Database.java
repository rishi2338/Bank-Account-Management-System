package com.rishi.bank;

import java.sql.*;

public final class Database {
    private Database() {}

    private static boolean useTiDb() {
        String direct = System.getenv("DB_URL");
        if (direct != null && direct.startsWith("jdbc:mysql:")) return true;
        return System.getenv("TIDB_HOST") != null && !System.getenv("TIDB_HOST").isBlank();
    }

    private static String jdbcUrl() {
        String direct = System.getenv("DB_URL");
        if (direct != null && !direct.isBlank()) return direct;
        if (!useTiDb()) return "jdbc:sqlite:bank.db";
        String host = required("TIDB_HOST");
        String port = env("TIDB_PORT", "4000");
        String database = required("TIDB_DATABASE");
        return "jdbc:mysql://" + host + ":" + port + "/" + database
                + "?sslMode=VERIFY_IDENTITY&connectionTimeZone=UTC&characterEncoding=UTF-8";
    }

    private static String env(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String required(String key) {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) throw new IllegalStateException("Missing environment variable: " + key);
        return value;
    }

    public static Connection connect() throws SQLException {
        String url = jdbcUrl();
        Connection connection;
        if (url.startsWith("jdbc:sqlite:")) {
            connection = DriverManager.getConnection(url);
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA foreign_keys = ON");
            }
            return connection;
        }
        String user = env("TIDB_USER", env("DB_USERNAME", ""));
        String password = env("TIDB_PASSWORD", env("DB_PASSWORD", ""));
        if (user.isBlank() || password.isBlank()) {
            throw new IllegalStateException("Set TIDB_USER and TIDB_PASSWORD in the environment.");
        }
        return DriverManager.getConnection(url, user, password);
    }

    private static void ensureEmailIndex(Connection connection) throws SQLException {
        boolean found = false;
        try (ResultSet indexes = connection.getMetaData().getIndexInfo(connection.getCatalog(), null, "accounts", true, false)) {
            while (indexes.next()) {
                if ("idx_accounts_email".equalsIgnoreCase(indexes.getString("INDEX_NAME"))) { found = true; break; }
            }
        }
        if (!found) try (Statement create = connection.createStatement()) {
            create.execute("CREATE UNIQUE INDEX idx_accounts_email ON accounts(email)");
        }
    }

    public static void initialize() {
        String accounts;
        String transactions;
        if (useTiDb()) {
            accounts = "CREATE TABLE IF NOT EXISTS accounts (" +
                    "account_no VARCHAR(15) PRIMARY KEY, holder_name VARCHAR(120) NOT NULL, " +
                    "email VARCHAR(254), pin_hash VARCHAR(255) NOT NULL, balance DECIMAL(15,2) NOT NULL DEFAULT 0, account_status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE', " +
                    "created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)";
            transactions = "CREATE TABLE IF NOT EXISTS transactions (" +
                    "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, account_no VARCHAR(15) NOT NULL, " +
                    "type VARCHAR(20) NOT NULL, amount DECIMAL(15,2) NOT NULL, note VARCHAR(255), " +
                    "created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                    "INDEX idx_transactions_account_date(account_no, created_at), " +
                    "CONSTRAINT fk_transactions_account FOREIGN KEY(account_no) REFERENCES accounts(account_no))";
        } else {
            accounts = "CREATE TABLE IF NOT EXISTS accounts (" +
                    "account_no TEXT PRIMARY KEY, holder_name TEXT NOT NULL, email TEXT, pin_hash TEXT NOT NULL, " +
                    "balance REAL NOT NULL DEFAULT 0 CHECK(balance >= 0), account_status TEXT NOT NULL DEFAULT 'ACTIVE', created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)";
            transactions = "CREATE TABLE IF NOT EXISTS transactions (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, account_no TEXT NOT NULL, type TEXT NOT NULL, " +
                    "amount REAL NOT NULL CHECK(amount > 0), note TEXT, created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                    "FOREIGN KEY(account_no) REFERENCES accounts(account_no))";
        }
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            statement.execute(accounts);
            statement.execute(transactions);
            try (Statement check = connection.createStatement()) {
                try { check.executeQuery("SELECT email FROM accounts LIMIT 0").close(); }
                catch (SQLException missing) { check.execute(useTiDb() ? "ALTER TABLE accounts ADD COLUMN email VARCHAR(254)" : "ALTER TABLE accounts ADD COLUMN email TEXT"); }
            }
            try (Statement check = connection.createStatement()) {
                try { check.executeQuery("SELECT account_status FROM accounts LIMIT 0").close(); }
                catch (SQLException missing) { check.execute(useTiDb() ? "ALTER TABLE accounts ADD COLUMN account_status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE'" : "ALTER TABLE accounts ADD COLUMN account_status TEXT NOT NULL DEFAULT 'ACTIVE'"); }
            }
            ensureEmailIndex(connection);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not initialize database: " + e.getMessage(), e);
        }
    }
}
