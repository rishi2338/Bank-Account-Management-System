package com.rishi.bank;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.time.LocalDate;
import java.time.YearMonth;

public class BankService {
    public record Account(String number, String holder, double balance) {}
    public record Transaction(long id, String type, double amount, String note, String date) {}
    public record AccountSummary(String number, String holder, String email, double balance, String createdAt, String status) {}
    public record AdminTransaction(String accountNumber, String holder, String type, double amount, String note, String date) {}
    public record Beneficiary(long id, String nickname, String accountNumber) {}
    public record Friend(long id, String displayName, String accountNumber, String holderName) {}
    public record ScheduledTransfer(long id, String ownerAccount, String ownerName, String beneficiaryName, String recipientAccount, double amount, String scheduledDate, String note, String status) {}
    public record VirtualCard(long id, String nickname, String lastFour, double monthlyLimit, String status, String createdAt) {}
    public record SavingsGoal(long id, String title, double targetAmount, double savedAmount, String createdAt) {
        public double progress() { return targetAmount <= 0 ? 0 : Math.min(100, savedAmount * 100.0 / targetAmount); }
    }
    public record Budget(String category, double monthlyLimit, double spent) {
        public double remaining() { return Math.max(0, monthlyLimit - spent); }
        public double progress() { return monthlyLimit <= 0 ? 0 : Math.min(100, spent * 100.0 / monthlyLimit); }
    }
    private final SecureRandom random = new SecureRandom();
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private String hashPassword(String password) { return passwordEncoder.encode(password); }

    private boolean verifyPassword(String password, String storedHash) {
        // Legacy SHA-256 PIN hashes remain verifiable only to allow a controlled transition.
        if (storedHash != null && storedHash.matches("[0-9a-fA-F]{64}")) {
            try {
                String legacy = java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                        .digest(password.getBytes(StandardCharsets.UTF_8)));
                return MessageDigest.isEqual(legacy.getBytes(StandardCharsets.UTF_8), storedHash.getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) { throw new IllegalStateException(e); }
        }
        return storedHash != null && passwordEncoder.matches(password, storedHash);
    }

    public Account createAccount(String name, String email, String password, double openingDeposit) throws SQLException {
        if (name == null || name.trim().length() < 2) throw new IllegalArgumentException("Enter a valid name.");
        if (email == null || !email.matches("(?i)^[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}$") || email.trim().length() > 254)
            throw new IllegalArgumentException("Enter a valid email address.");
        if (password == null || password.length() < 8 || password.length() > 72)
            throw new IllegalArgumentException("Password must contain 8 to 72 characters.");
        if (!Double.isFinite(openingDeposit) || openingDeposit < 0) throw new IllegalArgumentException("Opening deposit cannot be negative.");
        String number;
        try (Connection c = Database.connect()) {
            do { number = String.valueOf(1000000000L + random.nextInt(900000000)); } while (accountExists(c, number));
            c.setAutoCommit(false);
            try (PreparedStatement p = c.prepareStatement("INSERT INTO accounts(account_no,holder_name,email,pin_hash,balance) VALUES(?,?,?,?,?)")) {
                p.setString(1, number); p.setString(2, name.trim()); p.setString(3, email.trim().toLowerCase());
                p.setString(4, hashPassword(password)); p.setDouble(5, openingDeposit); p.executeUpdate();
            }
            if (openingDeposit > 0) addTransaction(c, number, "DEPOSIT", openingDeposit, "Opening deposit");
            c.commit();
            return new Account(number, name.trim(), openingDeposit);
        }
    }

    private boolean accountExists(Connection c, String number) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT 1 FROM accounts WHERE account_no=?")) {
            p.setString(1, number); try (ResultSet r = p.executeQuery()) { return r.next(); }
        }
    }

    public Account login(String email, String password) throws SQLException {
        if (email == null || password == null) return null;
        try (Connection c = Database.connect(); PreparedStatement p = c.prepareStatement(
                "SELECT account_no,holder_name,balance,pin_hash,account_status FROM accounts WHERE LOWER(email)=LOWER(?)")) {
            p.setString(1, email.trim());
            try (ResultSet r = p.executeQuery()) {
                if (!r.next() || !"ACTIVE".equalsIgnoreCase(r.getString("account_status")) || !verifyPassword(password, r.getString("pin_hash"))) return null;
                String hash = r.getString("pin_hash");
                if (hash != null && hash.matches("[0-9a-fA-F]{64}")) {
                    try (PreparedStatement update = c.prepareStatement("UPDATE accounts SET pin_hash=? WHERE account_no=?")) {
                        update.setString(1, hashPassword(password)); update.setString(2, r.getString("account_no")); update.executeUpdate();
                    }
                }
                return new Account(r.getString("account_no"), r.getString("holder_name"), r.getDouble("balance"));
            }
        }
    }

    public long totalAccounts() throws SQLException { return scalar("SELECT COUNT(*) FROM accounts"); }
    public long totalTransactions() throws SQLException { return scalar("SELECT COUNT(*) FROM transactions"); }
    public double totalBalances() throws SQLException {
        try (Connection c=Database.connect(); Statement s=c.createStatement(); ResultSet r=s.executeQuery("SELECT COALESCE(SUM(balance),0) FROM accounts")) {
            return r.next()?r.getDouble(1):0;
        }
    }
    private long scalar(String sql) throws SQLException {
        try(Connection c=Database.connect();Statement s=c.createStatement();ResultSet r=s.executeQuery(sql)){return r.next()?r.getLong(1):0;}
    }
    public List<AccountSummary> allAccounts() throws SQLException {
        List<AccountSummary> rows=new ArrayList<>();
        try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement(
                "SELECT account_no,holder_name,email,balance,created_at,account_status FROM accounts ORDER BY created_at DESC");
            ResultSet r=p.executeQuery()){
            while(r.next()) rows.add(new AccountSummary(r.getString(1),r.getString(2),r.getString(3),r.getDouble(4),r.getString(5),r.getString(6)));
        }
        return rows;
    }

    public long activeAccounts() throws SQLException { return scalar("SELECT COUNT(*) FROM accounts WHERE account_status='ACTIVE'"); }
    public long suspendedAccounts() throws SQLException { return scalar("SELECT COUNT(*) FROM accounts WHERE account_status='SUSPENDED'"); }
    public List<AdminTransaction> recentAdminTransactions(int limit) throws SQLException {
        List<AdminTransaction> rows = new ArrayList<>();
        try (Connection c = Database.connect(); PreparedStatement p = c.prepareStatement(
                "SELECT t.account_no,a.holder_name,t.type,t.amount,t.note,t.created_at FROM transactions t JOIN accounts a ON a.account_no=t.account_no ORDER BY t.id DESC LIMIT ?")) {
            p.setInt(1, Math.max(1, Math.min(limit, 500)));
            try (ResultSet r = p.executeQuery()) {
                while (r.next()) rows.add(new AdminTransaction(r.getString(1),r.getString(2),r.getString(3),r.getDouble(4),r.getString(5),r.getString(6)));
            }
        }
        return rows;
    }
    public void setAccountStatus(String number, String status) throws SQLException {
        if (!"ACTIVE".equals(status) && !"SUSPENDED".equals(status)) throw new IllegalArgumentException("Invalid account status.");
        try (Connection c = Database.connect(); PreparedStatement p = c.prepareStatement("UPDATE accounts SET account_status=? WHERE account_no=?")) {
            p.setString(1,status); p.setString(2,number);
            if (p.executeUpdate()!=1) throw new IllegalArgumentException("Account not found.");
        }
    }
    public void adminAdjustBalance(String number, double amount, boolean credit, String reason) throws SQLException {
        validateAmount(amount);
        if (reason == null || reason.trim().length()<5 || reason.trim().length()>180) throw new IllegalArgumentException("Enter an adjustment reason between 5 and 180 characters.");
        try (Connection c=Database.connect()) {
            c.setAutoCommit(false);
            String sql=credit ? "UPDATE accounts SET balance=balance+? WHERE account_no=?" : "UPDATE accounts SET balance=balance-? WHERE account_no=? AND balance>=?";
            try (PreparedStatement p=c.prepareStatement(sql)) {
                p.setDouble(1,amount); p.setString(2,number); if(!credit) p.setDouble(3,amount);
                if(p.executeUpdate()!=1) throw new IllegalArgumentException("Account not found or insufficient balance.");
            }
            addTransaction(c,number,credit?"ADMIN_CREDIT":"ADMIN_DEBIT",amount,"Admin adjustment: "+reason.trim());
            c.commit();
        }
    }
    public boolean isAccountActive(String number) throws SQLException {
        try (Connection c=Database.connect(); PreparedStatement p=c.prepareStatement("SELECT account_status FROM accounts WHERE account_no=?")) {
            p.setString(1,number);
            try(ResultSet r=p.executeQuery()){ return r.next() && "ACTIVE".equalsIgnoreCase(r.getString(1)); }
        }
    }
    public double balance(String number) throws SQLException {
        try (Connection c = Database.connect(); PreparedStatement p = c.prepareStatement("SELECT balance FROM accounts WHERE account_no=?")) {
            p.setString(1, number); try (ResultSet r = p.executeQuery()) {
                if (!r.next()) throw new IllegalArgumentException("Account not found."); return r.getDouble(1);
            }
        }
    }
    public void deposit(String number, double amount) throws SQLException {
        validateAmount(amount);
        try (Connection c = Database.connect()) {
            c.setAutoCommit(false);
            try (PreparedStatement p = c.prepareStatement("UPDATE accounts SET balance=balance+? WHERE account_no=?")) {
                p.setDouble(1, amount); p.setString(2, number);
                if (p.executeUpdate() != 1) throw new IllegalArgumentException("Account not found.");
            }
            addTransaction(c, number, "DEPOSIT", amount, "Cash deposit"); c.commit();
        }
    }
    public void transfer(String sender, String recipient, double amount) throws SQLException {
        validateAmount(amount);
        if (sender == null || recipient == null || sender.equals(recipient)) throw new IllegalArgumentException("Choose a different recipient account.");
        try (Connection c=Database.connect()) {
            c.setAutoCommit(false);
            try (PreparedStatement check=c.prepareStatement("SELECT account_status FROM accounts WHERE account_no=?")) {
                check.setString(1,recipient);
                try(ResultSet r=check.executeQuery()) {
                    if(!r.next() || !"ACTIVE".equalsIgnoreCase(r.getString(1))) throw new IllegalArgumentException("Recipient account is unavailable.");
                }
            }
            try (PreparedStatement debit=c.prepareStatement("UPDATE accounts SET balance=balance-? WHERE account_no=? AND account_status='ACTIVE' AND balance>=?")) {
                debit.setDouble(1,amount); debit.setString(2,sender); debit.setDouble(3,amount);
                if(debit.executeUpdate()!=1) throw new IllegalArgumentException("Insufficient balance or account unavailable.");
            }
            try (PreparedStatement credit=c.prepareStatement("UPDATE accounts SET balance=balance+? WHERE account_no=? AND account_status='ACTIVE'")) {
                credit.setDouble(1,amount); credit.setString(2,recipient);
                if(credit.executeUpdate()!=1) throw new IllegalArgumentException("Recipient account is unavailable.");
            }
            addTransaction(c,sender,"TRANSFER_OUT",amount,"Transfer to account •••• "+recipient.substring(Math.max(0,recipient.length()-4)));
            addTransaction(c,recipient,"TRANSFER_IN",amount,"Transfer from account •••• "+sender.substring(Math.max(0,sender.length()-4)));
            c.commit();
        }
    }
    public long withdraw(String number, double amount) throws SQLException {
        validateAmount(amount);
        try (Connection c = Database.connect()) {
            c.setAutoCommit(false);
            try (PreparedStatement p = c.prepareStatement("UPDATE accounts SET balance=balance-? WHERE account_no=? AND balance>=?")) {
                p.setDouble(1, amount); p.setString(2, number); p.setDouble(3, amount);
                if (p.executeUpdate() != 1) throw new IllegalArgumentException("Insufficient balance or account not found.");
            }
            long transactionId = addTransaction(c, number, "WITHDRAWAL", amount, "Cash withdrawal");
            c.commit();
            return transactionId;
        }
    }
    public List<Beneficiary> beneficiaries(String owner) throws SQLException {
        List<Beneficiary> rows=new ArrayList<>();
        try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement("SELECT b.id,b.nickname,b.recipient_account FROM beneficiaries b JOIN accounts a ON a.account_no=b.recipient_account WHERE b.owner_account=? AND a.account_status='ACTIVE' ORDER BY b.nickname")) {
            p.setString(1,owner);try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new Beneficiary(r.getLong(1),r.getString(2),r.getString(3)));}
        }return rows;
    }
    public void addBeneficiary(String owner,String recipient,String nickname)throws SQLException {
        if(recipient==null||!recipient.matches("[0-9]{10,15}")||recipient.equals(owner))throw new IllegalArgumentException("Enter a different valid recipient account number.");
        if(nickname==null||nickname.trim().length()<2||nickname.trim().length()>80)throw new IllegalArgumentException("Beneficiary name must be 2 to 80 characters.");
        try(Connection c=Database.connect();PreparedStatement check=c.prepareStatement("SELECT account_status FROM accounts WHERE account_no=?")) {
            check.setString(1,recipient);try(ResultSet r=check.executeQuery()){if(!r.next()||!"ACTIVE".equalsIgnoreCase(r.getString(1)))throw new IllegalArgumentException("Recipient account is unavailable or inactive.");}
            try(PreparedStatement p=c.prepareStatement("INSERT INTO beneficiaries(owner_account,nickname,recipient_account) VALUES(?,?,?)")){p.setString(1,owner);p.setString(2,nickname.trim());p.setString(3,recipient);p.executeUpdate();}
            catch(SQLException e){if(e.getMessage()!=null&&e.getMessage().toLowerCase().contains("unique"))throw new IllegalArgumentException("This account is already saved as a beneficiary.");throw e;}
        }
    }
    public void removeBeneficiary(String owner,long id)throws SQLException {
        try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement("DELETE FROM beneficiaries WHERE owner_account=? AND id=?")){p.setString(1,owner);p.setLong(2,id);if(p.executeUpdate()!=1)throw new IllegalArgumentException("Beneficiary not found.");}
    }
    public void scheduleTransfer(String owner,long friendId,double amount,String date,String note)throws SQLException {
        validateAmount(amount);
        if(amount>10000000)throw new IllegalArgumentException("Scheduled transfer exceeds the project transfer limit.");
        LocalDate scheduled;try{scheduled=LocalDate.parse(date);}catch(Exception e){throw new IllegalArgumentException("Choose a valid transfer date.");}
        if(!scheduled.isAfter(LocalDate.now())||scheduled.isAfter(LocalDate.now().plusDays(365)))throw new IllegalArgumentException("Choose a date within the next 365 days.");
        if(note!=null&&note.trim().length()>160)throw new IllegalArgumentException("Payment note must be 160 characters or fewer.");
        try(Connection c=Database.connect()) {
            c.setAutoCommit(false);
            try {
                String recipient,name;
                try(PreparedStatement p=c.prepareStatement("SELECT f.friend_account,f.display_name FROM friends f JOIN accounts a ON a.account_no=f.friend_account WHERE f.id=? AND f.owner_account=? AND a.account_status='ACTIVE'")) {
                    p.setLong(1,friendId);p.setString(2,owner);
                    try(ResultSet r=p.executeQuery()){if(!r.next())throw new IllegalArgumentException("Choose an active contact from your friends list.");recipient=r.getString(1);name=r.getString(2);}
                }
                long beneficiaryId=-1;
                try(PreparedStatement p=c.prepareStatement("SELECT id FROM beneficiaries WHERE owner_account=? AND recipient_account=?")) {
                    p.setString(1,owner);p.setString(2,recipient);try(ResultSet r=p.executeQuery()){if(r.next())beneficiaryId=r.getLong(1);}
                }
                if(beneficiaryId<0) {
                    try(PreparedStatement p=c.prepareStatement("INSERT INTO beneficiaries(owner_account,nickname,recipient_account) VALUES(?,?,?)",java.sql.Statement.RETURN_GENERATED_KEYS)) {
                        p.setString(1,owner);p.setString(2,name);p.setString(3,recipient);p.executeUpdate();
                        try(ResultSet keys=p.getGeneratedKeys()){if(!keys.next())throw new SQLException("Could not create the scheduled payment recipient.");beneficiaryId=keys.getLong(1);}
                    }
                }
                try(PreparedStatement p=c.prepareStatement("INSERT INTO scheduled_transfers(owner_account,beneficiary_id,amount,scheduled_date,note,status) VALUES(?,?,?,?,?,'PENDING')")) {
                    p.setString(1,owner);p.setLong(2,beneficiaryId);p.setDouble(3,amount);p.setString(4,scheduled.toString());p.setString(5,note==null?"":note.trim());p.executeUpdate();
                }
                c.commit();
            } catch(Exception e) {
                c.rollback();
                if(e instanceof SQLException sql)throw sql;
                if(e instanceof RuntimeException runtime)throw runtime;
                throw new SQLException(e);
            } finally {c.setAutoCommit(true);}
        }
    }
    public List<ScheduledTransfer> scheduledTransfers(String owner)throws SQLException {
        List<ScheduledTransfer> rows=new ArrayList<>();
        try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement("SELECT s.id,s.owner_account,o.holder_name,b.nickname,a.account_no,s.amount,s.scheduled_date,s.note,s.status FROM scheduled_transfers s JOIN accounts o ON o.account_no=s.owner_account JOIN beneficiaries b ON b.id=s.beneficiary_id JOIN accounts a ON a.account_no=b.recipient_account WHERE s.owner_account=? ORDER BY s.scheduled_date,s.id")) {
            p.setString(1,owner);try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new ScheduledTransfer(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getDouble(6),r.getString(7),r.getString(8),r.getString(9)));}
        }return rows;
    }
    public void cancelScheduledTransfer(String owner,long id)throws SQLException {
        try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement("UPDATE scheduled_transfers SET status='CANCELLED' WHERE owner_account=? AND id=? AND status='PENDING'")){p.setString(1,owner);p.setLong(2,id);if(p.executeUpdate()!=1)throw new IllegalArgumentException("Only pending scheduled transfers can be cancelled.");}
    }
    public List<ScheduledTransfer> allScheduledTransfers()throws SQLException {
        List<ScheduledTransfer> rows=new ArrayList<>();
        try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement("SELECT s.id,s.owner_account,o.holder_name,b.nickname,a.account_no,s.amount,s.scheduled_date,s.note,s.status FROM scheduled_transfers s JOIN accounts o ON o.account_no=s.owner_account JOIN beneficiaries b ON b.id=s.beneficiary_id JOIN accounts a ON a.account_no=b.recipient_account ORDER BY s.scheduled_date,s.id DESC");ResultSet r=p.executeQuery()){
            while(r.next())rows.add(new ScheduledTransfer(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getDouble(6),r.getString(7),r.getString(8),r.getString(9)));
        }return rows;
    }
    public List<Friend> friends(String owner) throws SQLException {
        List<Friend> rows=new ArrayList<>();
        try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement("SELECT f.id,f.display_name,f.friend_account,a.holder_name FROM friends f JOIN accounts a ON a.account_no=f.friend_account WHERE f.owner_account=? AND a.account_status='ACTIVE' ORDER BY f.display_name")) {
            p.setString(1,owner);
            try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new Friend(r.getLong(1),r.getString(2),r.getString(3),r.getString(4)));}
        }
        return rows;
    }
    public void addFriendByIdentity(String owner,String displayName,String friendEmail)throws SQLException {
        String name=displayName==null?"":displayName.trim();
        String email=friendEmail==null?"":friendEmail.trim().toLowerCase(java.util.Locale.ROOT);
        if(name.length()<2||name.length()>120)throw new IllegalArgumentException("Enter the friend's full name (2 to 120 characters).");
        if(email.length()>254||!email.matches("^[A-Z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?(?:\\.[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?)+$"))throw new IllegalArgumentException("Enter a valid registered email address.");
        try(Connection c=Database.connect()) {
            String friendAccount=null,accountName=null;
            try(PreparedStatement p=c.prepareStatement("SELECT account_no,holder_name FROM accounts WHERE LOWER(TRIM(holder_name))=LOWER(?) AND LOWER(email)=LOWER(?) AND account_status='ACTIVE'")) {
                p.setString(1,name);p.setString(2,email);
                try(ResultSet r=p.executeQuery()){
                    if(!r.next())throw new IllegalArgumentException("No active account matches that exact name and registered email.");
                    friendAccount=r.getString(1);accountName=r.getString(2);
                    if(r.next())throw new IllegalArgumentException("More than one account matches. Ask the recipient to contact support.");
                }
            }
            if(friendAccount.equals(owner))throw new IllegalArgumentException("You cannot add your own account.");
            try(PreparedStatement p=c.prepareStatement("INSERT INTO friends(owner_account,friend_account,display_name) VALUES(?,?,?)")) {
                p.setString(1,owner);p.setString(2,friendAccount);p.setString(3,accountName);
                p.executeUpdate();
            } catch(SQLException e){if(e.getMessage()!=null&&e.getMessage().toLowerCase().contains("unique"))throw new IllegalArgumentException("This account is already in your friends list.");throw e;}
        }
    }
    public void removeFriend(String owner,long id)throws SQLException {
        try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement("DELETE FROM friends WHERE owner_account=? AND id=?")) {
            p.setString(1,owner);p.setLong(2,id);if(p.executeUpdate()!=1)throw new IllegalArgumentException("Friend not found in your list.");
        }
    }


    public List<VirtualCard> virtualCards(String owner) throws SQLException {
        List<VirtualCard> rows=new ArrayList<>();
        try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement("SELECT id,nickname,last_four,monthly_limit,status,created_at FROM virtual_cards WHERE owner_account=? ORDER BY id DESC")) {
            p.setString(1,owner);
            try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new VirtualCard(r.getLong(1),r.getString(2),r.getString(3),r.getDouble(4),r.getString(5),r.getString(6)));}
        }
        return rows;
    }
    public void createVirtualCard(String owner,String nickname,double monthlyLimit)throws SQLException {
        String label=nickname==null?"":nickname.trim();
        validateAmount(monthlyLimit);
        if(label.length()<2||label.length()>60)throw new IllegalArgumentException("Card name must be 2 to 60 characters.");
        try(Connection c=Database.connect()) {
            try(PreparedStatement count=c.prepareStatement("SELECT COUNT(*) FROM virtual_cards WHERE owner_account=?")) {
                count.setString(1,owner);try(ResultSet r=count.executeQuery()){if(r.next()&&r.getInt(1)>=3)throw new IllegalArgumentException("You can create up to three virtual cards.");}
            }
            String lastFour=String.format(java.util.Locale.ROOT,"%04d",random.nextInt(10000));
            try(PreparedStatement p=c.prepareStatement("INSERT INTO virtual_cards(owner_account,nickname,last_four,monthly_limit,status) VALUES(?,?,?,?, 'ACTIVE')")) {
                p.setString(1,owner);p.setString(2,label);p.setString(3,lastFour);p.setDouble(4,monthlyLimit);p.executeUpdate();
            }
        }
    }
    public void setVirtualCardStatus(String owner,long id,String status)throws SQLException {
        if(!"ACTIVE".equals(status)&&!"FROZEN".equals(status))throw new IllegalArgumentException("Choose a valid card status.");
        try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement("UPDATE virtual_cards SET status=? WHERE owner_account=? AND id=?")) {
            p.setString(1,status);p.setString(2,owner);p.setLong(3,id);
            if(p.executeUpdate()!=1)throw new IllegalArgumentException("Virtual card not found.");
        }
    }
    public void updateVirtualCardLimit(String owner,long id,double limit)throws SQLException {
        validateAmount(limit);
        try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement("UPDATE virtual_cards SET monthly_limit=? WHERE owner_account=? AND id=?")) {
            p.setDouble(1,limit);p.setString(2,owner);p.setLong(3,id);
            if(p.executeUpdate()!=1)throw new IllegalArgumentException("Virtual card not found.");
        }
    }
    public List<SavingsGoal> savingsGoals(String owner)throws SQLException {
        List<SavingsGoal> rows=new ArrayList<>();
        try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement("SELECT id,title,target_amount,saved_amount,created_at FROM savings_goals WHERE owner_account=? ORDER BY id DESC")) {
            p.setString(1,owner);try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new SavingsGoal(r.getLong(1),r.getString(2),r.getDouble(3),r.getDouble(4),r.getString(5)));}
        }
        return rows;
    }
    public void createSavingsGoal(String owner,String title,double target)throws SQLException {
        String name=title==null?"":title.trim();validateAmount(target);
        if(name.length()<2||name.length()>60)throw new IllegalArgumentException("Goal name must be 2 to 60 characters.");
        try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement("INSERT INTO savings_goals(owner_account,title,target_amount,saved_amount) VALUES(?,?,?,0)")) {
            p.setString(1,owner);p.setString(2,name);p.setDouble(3,target);p.executeUpdate();
        }
    }
    public void contributeToSavingsGoal(String owner,long id,double amount)throws SQLException {
        validateAmount(amount);
        try(Connection c=Database.connect()) {
            c.setAutoCommit(false);
            try(PreparedStatement goal=c.prepareStatement("UPDATE savings_goals SET saved_amount=saved_amount+? WHERE owner_account=? AND id=? AND saved_amount+?<=target_amount")) {
                goal.setDouble(1,amount);goal.setString(2,owner);goal.setLong(3,id);goal.setDouble(4,amount);
                if(goal.executeUpdate()!=1)throw new IllegalArgumentException("Goal not found or contribution exceeds the remaining target.");
            }
            try(PreparedStatement debit=c.prepareStatement("UPDATE accounts SET balance=balance-? WHERE account_no=? AND account_status='ACTIVE' AND balance>=?")) {
                debit.setDouble(1,amount);debit.setString(2,owner);debit.setDouble(3,amount);
                if(debit.executeUpdate()!=1)throw new IllegalArgumentException("Insufficient available balance.");
            }
            addTransaction(c,owner,"SAVINGS_ADD",amount,"Contribution to savings goal");
            c.commit();
        }
    }
    public void withdrawFromSavingsGoal(String owner,long id,double amount)throws SQLException {
        validateAmount(amount);
        try(Connection c=Database.connect()) {
            c.setAutoCommit(false);
            try(PreparedStatement goal=c.prepareStatement("UPDATE savings_goals SET saved_amount=saved_amount-? WHERE owner_account=? AND id=? AND saved_amount>=?")) {
                goal.setDouble(1,amount);goal.setString(2,owner);goal.setLong(3,id);goal.setDouble(4,amount);
                if(goal.executeUpdate()!=1)throw new IllegalArgumentException("Goal not found or withdrawal exceeds the saved amount.");
            }
            try(PreparedStatement credit=c.prepareStatement("UPDATE accounts SET balance=balance+? WHERE account_no=? AND account_status='ACTIVE'")) {
                credit.setDouble(1,amount);credit.setString(2,owner);
                if(credit.executeUpdate()!=1)throw new IllegalArgumentException("Account is unavailable.");
            }
            addTransaction(c,owner,"SAVINGS_RELEASE",amount,"Funds released from savings goal");
            c.commit();
        }
    }
    public void deleteSavingsGoal(String owner,long id)throws SQLException {
        try(Connection c=Database.connect()) {
            c.setAutoCommit(false);
            double saved;
            try(PreparedStatement p=c.prepareStatement("SELECT saved_amount FROM savings_goals WHERE owner_account=? AND id=?")) {
                p.setString(1,owner);p.setLong(2,id);try(ResultSet r=p.executeQuery()){if(!r.next())throw new IllegalArgumentException("Savings goal not found.");saved=r.getDouble(1);}
            }
            if(saved>0) {
                try(PreparedStatement p=c.prepareStatement("UPDATE accounts SET balance=balance+? WHERE account_no=? AND account_status='ACTIVE'")) {p.setDouble(1,saved);p.setString(2,owner);if(p.executeUpdate()!=1)throw new IllegalArgumentException("Account is unavailable.");}
                addTransaction(c,owner,"SAVINGS_RELEASE",saved,"Remaining funds returned when savings goal was closed");
            }
            try(PreparedStatement p=c.prepareStatement("DELETE FROM savings_goals WHERE owner_account=? AND id=?")) {p.setString(1,owner);p.setLong(2,id);p.executeUpdate();}
            c.commit();
        }
    }
    public void saveMonthlyBudget(String owner,String category,double limit)throws SQLException {
        validateAmount(limit);
        String key=category==null?"":category.trim().toUpperCase(java.util.Locale.ROOT);
        if(!List.of("WITHDRAWALS","TRANSFERS","OTHER").contains(key))throw new IllegalArgumentException("Choose a valid budget category.");
        try(Connection c=Database.connect()) {
            boolean sqlite=c.getMetaData().getDatabaseProductName().toLowerCase(java.util.Locale.ROOT).contains("sqlite");
            String sql=sqlite
                    ? "INSERT INTO monthly_budgets(owner_account,category,monthly_limit) VALUES(?,?,?) ON CONFLICT(owner_account,category) DO UPDATE SET monthly_limit=excluded.monthly_limit"
                    : "INSERT INTO monthly_budgets(owner_account,category,monthly_limit) VALUES(?,?,?) ON DUPLICATE KEY UPDATE monthly_limit=VALUES(monthly_limit)";
            try(PreparedStatement p=c.prepareStatement(sql)) {
                p.setString(1,owner);p.setString(2,key);p.setDouble(3,limit);p.executeUpdate();
            }
        }
    }
    public List<Budget> monthlyBudgets(String owner)throws SQLException {
        List<Budget> rows=new ArrayList<>();
        String start=YearMonth.now().atDay(1).toString();
        String sql="SELECT b.category,b.monthly_limit,COALESCE(SUM(CASE " +
                "WHEN b.category='WITHDRAWALS' AND t.type='WITHDRAWAL' THEN t.amount " +
                "WHEN b.category='TRANSFERS' AND t.type='TRANSFER_OUT' THEN t.amount " +
                "WHEN b.category='OTHER' AND t.type='ADMIN_DEBIT' THEN t.amount ELSE 0 END),0) " +
                "FROM monthly_budgets b LEFT JOIN transactions t ON t.account_no=b.owner_account AND t.created_at>=? " +
                "WHERE b.owner_account=? GROUP BY b.category,b.monthly_limit ORDER BY b.category";
        try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement(sql)) {
            p.setString(1,start);p.setString(2,owner);
            try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new Budget(r.getString(1),r.getDouble(2),r.getDouble(3)));}
        }
        return rows;
    }


    public record AdminVirtualCard(long id,String ownerAccount,String ownerName,String nickname,String lastFour,double monthlyLimit,String status,String createdAt) {}
    public record AdminSavingsGoal(long id,String ownerAccount,String ownerName,String title,double targetAmount,double savedAmount,String createdAt) {
        public double progress(){return targetAmount<=0?0:Math.min(100,savedAmount*100.0/targetAmount);}
    }
    public record AdminBudget(String ownerAccount,String ownerName,String category,double monthlyLimit,double spent) {
        public double remaining(){return Math.max(0,monthlyLimit-spent);}
    }
    public List<AdminVirtualCard> allVirtualCards()throws SQLException {
        List<AdminVirtualCard> rows=new ArrayList<>();
        String sql="SELECT v.id,v.owner_account,a.holder_name,v.nickname,v.last_four,v.monthly_limit,v.status,v.created_at FROM virtual_cards v JOIN accounts a ON a.account_no=v.owner_account ORDER BY v.created_at DESC";
        try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement(sql);ResultSet r=p.executeQuery()){
            while(r.next())rows.add(new AdminVirtualCard(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getDouble(6),r.getString(7),r.getString(8)));
        }return rows;
    }
    public void adminSetVirtualCardStatus(long id,String status)throws SQLException {
        if(!"ACTIVE".equals(status)&&!"FROZEN".equals(status))throw new IllegalArgumentException("Choose a valid card status.");
        try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement("UPDATE virtual_cards SET status=? WHERE id=?")){
            p.setString(1,status);p.setLong(2,id);if(p.executeUpdate()!=1)throw new IllegalArgumentException("Virtual card not found.");
        }
    }
    public List<AdminSavingsGoal> allSavingsGoals()throws SQLException {
        List<AdminSavingsGoal> rows=new ArrayList<>();
        String sql="SELECT g.id,g.owner_account,a.holder_name,g.title,g.target_amount,g.saved_amount,g.created_at FROM savings_goals g JOIN accounts a ON a.account_no=g.owner_account ORDER BY g.created_at DESC";
        try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement(sql);ResultSet r=p.executeQuery()){
            while(r.next())rows.add(new AdminSavingsGoal(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getDouble(5),r.getDouble(6),r.getString(7)));
        }return rows;
    }
    public List<AdminBudget> allMonthlyBudgets()throws SQLException {
        List<AdminBudget> rows=new ArrayList<>();
        String start=YearMonth.now().atDay(1).toString();
        String sql="SELECT b.owner_account,a.holder_name,b.category,b.monthly_limit,COALESCE(SUM(CASE " +
                "WHEN b.category='WITHDRAWALS' AND t.type='WITHDRAWAL' THEN t.amount " +
                "WHEN b.category='TRANSFERS' AND t.type='TRANSFER_OUT' THEN t.amount " +
                "WHEN b.category='OTHER' AND t.type='ADMIN_DEBIT' THEN t.amount ELSE 0 END),0) " +
                "FROM monthly_budgets b JOIN accounts a ON a.account_no=b.owner_account " +
                "LEFT JOIN transactions t ON t.account_no=b.owner_account AND t.created_at>=? " +
                "GROUP BY b.owner_account,a.holder_name,b.category,b.monthly_limit ORDER BY a.holder_name,b.category";
        try(Connection c=Database.connect();PreparedStatement p=c.prepareStatement(sql)){
            p.setString(1,start);try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new AdminBudget(r.getString(1),r.getString(2),r.getString(3),r.getDouble(4),r.getDouble(5)));}
        }return rows;
    }
    private void validateAmount(double amount) {
        if (!Double.isFinite(amount) || amount <= 0) throw new IllegalArgumentException("Amount must be greater than zero.");
    }
    private long addTransaction(Connection c, String number, String type, double amount, String note) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("INSERT INTO transactions(account_no,type,amount,note) VALUES(?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
            p.setString(1, number); p.setString(2, type); p.setDouble(3, amount); p.setString(4, note); p.executeUpdate();
            try (ResultSet keys = p.getGeneratedKeys()) {
                if (keys.next()) return keys.getLong(1);
            }
        }
        try (PreparedStatement p = c.prepareStatement("SELECT MAX(id) FROM transactions WHERE account_no=?")) {
            p.setString(1, number);
            try (ResultSet r = p.executeQuery()) { if (r.next()) return r.getLong(1); }
        }
        throw new SQLException("Transaction was saved but its receipt reference could not be retrieved.");
    }
    public Transaction transaction(String accountNumber, long transactionId) throws SQLException {
        try (Connection c=Database.connect(); PreparedStatement p=c.prepareStatement(
                "SELECT id,type,amount,note,created_at FROM transactions WHERE account_no=? AND id=?")) {
            p.setString(1,accountNumber); p.setLong(2,transactionId);
            try(ResultSet r=p.executeQuery()) {
                if(!r.next()) return null;
                return new Transaction(r.getLong(1),r.getString(2),r.getDouble(3),r.getString(4),r.getString(5));
            }
        }
    }
    public List<Transaction> history(String number) throws SQLException {
        List<Transaction> list = new ArrayList<>();
        try (Connection c = Database.connect(); PreparedStatement p = c.prepareStatement(
                "SELECT id,type,amount,note,created_at FROM transactions WHERE account_no=? ORDER BY id DESC")) {
            p.setString(1, number);
            try (ResultSet r = p.executeQuery()) {
                while (r.next()) list.add(new Transaction(r.getLong(1), r.getString(2), r.getDouble(3), r.getString(4), r.getString(5)));
            }
        }
        return list;
    }
}