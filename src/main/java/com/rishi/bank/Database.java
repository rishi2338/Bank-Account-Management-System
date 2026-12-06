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
            String beneficiaries = useTiDb()
                    ? "CREATE TABLE IF NOT EXISTS beneficiaries (id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, owner_account VARCHAR(15) NOT NULL, nickname VARCHAR(80) NOT NULL, recipient_account VARCHAR(15) NOT NULL, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, UNIQUE KEY uq_beneficiary_owner_recipient(owner_account,recipient_account), CONSTRAINT fk_beneficiary_owner FOREIGN KEY(owner_account) REFERENCES accounts(account_no), CONSTRAINT fk_beneficiary_recipient FOREIGN KEY(recipient_account) REFERENCES accounts(account_no))"
                    : "CREATE TABLE IF NOT EXISTS beneficiaries (id INTEGER PRIMARY KEY AUTOINCREMENT, owner_account TEXT NOT NULL, nickname TEXT NOT NULL, recipient_account TEXT NOT NULL, created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, UNIQUE(owner_account,recipient_account), FOREIGN KEY(owner_account) REFERENCES accounts(account_no), FOREIGN KEY(recipient_account) REFERENCES accounts(account_no))";
            String schedules = useTiDb()
                    ? "CREATE TABLE IF NOT EXISTS scheduled_transfers (id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, owner_account VARCHAR(15) NOT NULL, beneficiary_id BIGINT NOT NULL, amount DECIMAL(15,2) NOT NULL, scheduled_date DATE NOT NULL, note VARCHAR(160), status VARCHAR(16) NOT NULL DEFAULT 'PENDING', created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, INDEX idx_scheduled_status_date(status,scheduled_date), CONSTRAINT fk_schedule_owner FOREIGN KEY(owner_account) REFERENCES accounts(account_no), CONSTRAINT fk_schedule_beneficiary FOREIGN KEY(beneficiary_id) REFERENCES beneficiaries(id))"
                    : "CREATE TABLE IF NOT EXISTS scheduled_transfers (id INTEGER PRIMARY KEY AUTOINCREMENT, owner_account TEXT NOT NULL, beneficiary_id INTEGER NOT NULL, amount REAL NOT NULL CHECK(amount > 0), scheduled_date TEXT NOT NULL, note TEXT, status TEXT NOT NULL DEFAULT 'PENDING', created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(owner_account) REFERENCES accounts(account_no), FOREIGN KEY(beneficiary_id) REFERENCES beneficiaries(id))";
            statement.execute(beneficiaries);
            statement.execute(schedules);
            String friends = useTiDb()
                    ? "CREATE TABLE IF NOT EXISTS friends (id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, owner_account VARCHAR(15) NOT NULL, friend_account VARCHAR(15) NOT NULL, display_name VARCHAR(80) NOT NULL, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, UNIQUE KEY uq_friend_owner_account(owner_account,friend_account), CONSTRAINT fk_friend_owner FOREIGN KEY(owner_account) REFERENCES accounts(account_no), CONSTRAINT fk_friend_account FOREIGN KEY(friend_account) REFERENCES accounts(account_no))"
                    : "CREATE TABLE IF NOT EXISTS friends (id INTEGER PRIMARY KEY AUTOINCREMENT, owner_account TEXT NOT NULL, friend_account TEXT NOT NULL, display_name TEXT NOT NULL, created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, UNIQUE(owner_account,friend_account), FOREIGN KEY(owner_account) REFERENCES accounts(account_no), FOREIGN KEY(friend_account) REFERENCES accounts(account_no))";
            statement.execute(friends);
            String virtualCards = useTiDb()
                    ? "CREATE TABLE IF NOT EXISTS virtual_cards (id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, owner_account VARCHAR(15) NOT NULL, nickname VARCHAR(60) NOT NULL, last_four CHAR(4) NOT NULL, monthly_limit DECIMAL(15,2) NOT NULL, status VARCHAR(12) NOT NULL DEFAULT 'ACTIVE', created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, INDEX idx_virtual_cards_owner(owner_account), CONSTRAINT fk_virtual_card_owner FOREIGN KEY(owner_account) REFERENCES accounts(account_no))"
                    : "CREATE TABLE IF NOT EXISTS virtual_cards (id INTEGER PRIMARY KEY AUTOINCREMENT, owner_account TEXT NOT NULL, nickname TEXT NOT NULL, last_four TEXT NOT NULL, monthly_limit REAL NOT NULL, status TEXT NOT NULL DEFAULT 'ACTIVE', created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(owner_account) REFERENCES accounts(account_no))";
            String savingsGoals = useTiDb()
                    ? "CREATE TABLE IF NOT EXISTS savings_goals (id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, owner_account VARCHAR(15) NOT NULL, title VARCHAR(60) NOT NULL, target_amount DECIMAL(15,2) NOT NULL, saved_amount DECIMAL(15,2) NOT NULL DEFAULT 0, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, INDEX idx_savings_owner(owner_account), CONSTRAINT fk_savings_owner FOREIGN KEY(owner_account) REFERENCES accounts(account_no))"
                    : "CREATE TABLE IF NOT EXISTS savings_goals (id INTEGER PRIMARY KEY AUTOINCREMENT, owner_account TEXT NOT NULL, title TEXT NOT NULL, target_amount REAL NOT NULL, saved_amount REAL NOT NULL DEFAULT 0, created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(owner_account) REFERENCES accounts(account_no))";
            String monthlyBudgets = useTiDb()
                    ? "CREATE TABLE IF NOT EXISTS monthly_budgets (id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, owner_account VARCHAR(15) NOT NULL, category VARCHAR(20) NOT NULL, monthly_limit DECIMAL(15,2) NOT NULL, UNIQUE KEY uq_budget_owner_category(owner_account,category), CONSTRAINT fk_budget_owner FOREIGN KEY(owner_account) REFERENCES accounts(account_no))"
                    : "CREATE TABLE IF NOT EXISTS monthly_budgets (id INTEGER PRIMARY KEY AUTOINCREMENT, owner_account TEXT NOT NULL, category TEXT NOT NULL, monthly_limit REAL NOT NULL, UNIQUE(owner_account,category), FOREIGN KEY(owner_account) REFERENCES accounts(account_no))";
            statement.execute(virtualCards);
            statement.execute(savingsGoals);
            statement.execute(monthlyBudgets);
            ensureEmailIndex(connection);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not initialize database: " + e.getMessage(), e);
        }
    }
}
