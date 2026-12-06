package com.rishi.bank;

import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Controller
public class BankWebController {
    private final BankService bank = new BankService();

    @GetMapping("/")
    public String home(HttpSession session) {
        if (Boolean.TRUE.equals(session.getAttribute("isAdmin"))) return "redirect:/admin";
        return session.getAttribute("bankAccount") == null ? "index" : "redirect:/dashboard";
    }

    @GetMapping("/register")
    public String registerPage() { return "register"; }

    @PostMapping("/register")
    public String register(@RequestParam String name, @RequestParam String email, @RequestParam String password,
                           @RequestParam(defaultValue = "0") double openingDeposit, RedirectAttributes flash) {
        try {
            BankService.Account account = bank.createAccount(name, email, password, openingDeposit);
            flash.addFlashAttribute("success", "Account created. Sign in with your email and password. Your account number is " + account.number());
            return "redirect:/";
        } catch (Exception e) {
            flash.addFlashAttribute("error", safeMessage(e));
            return "redirect:/register";
        }
    }

    @PostMapping("/login")
    public String login(@RequestParam String email, @RequestParam String password,
                        HttpSession session, HttpServletRequest request, RedirectAttributes flash) {
        try {
            String adminEmail = System.getenv("ADMIN_EMAIL");
            String adminPassword = System.getenv("ADMIN_PASSWORD");
            if (adminEmail != null && adminPassword != null
                    && constantTimeEquals(email.trim().toLowerCase(), adminEmail.trim().toLowerCase())) {
                if (!constantTimeEquals(password, adminPassword)) {
                    flash.addFlashAttribute("error", "The email address or password is incorrect.");
                    return "redirect:/";
                }
                request.changeSessionId();
                session.removeAttribute("bankAccount");
                session.setAttribute("isAdmin", true);
                session.setAttribute("adminEmail", adminEmail.trim().toLowerCase());
                session.setMaxInactiveInterval(20 * 60);
                return "redirect:/admin";
            }
            BankService.Account account = bank.login(email, password);
            if (account == null) {
                flash.addFlashAttribute("error", "The email address or password is incorrect.");
                return "redirect:/";
            }
            request.changeSessionId();
            session.removeAttribute("isAdmin");
            session.setAttribute("bankAccount", account);
            session.setMaxInactiveInterval(20 * 60);
            return "redirect:/dashboard";
        } catch (Exception e) {
            flash.addFlashAttribute("error", "Unable to sign in. Check the account details and try again.");
            return "redirect:/";
        }
    }

    @GetMapping("/dashboard")
    public String dashboard(HttpSession session, Model model, RedirectAttributes flash) {
        BankService.Account account = current(session);
        if (account == null) return "redirect:/";
        try {
            model.addAttribute("account", account);
            model.addAttribute("balance", bank.balance(account.number()));
            List<BankService.Transaction> all = bank.history(account.number());
            model.addAttribute("transactions", all.stream().limit(6).toList());
            model.addAttribute("beneficiaries", bank.beneficiaries(account.number()));
            model.addAttribute("scheduledTransfers", bank.scheduledTransfers(account.number()));
            model.addAttribute("friends", bank.friends(account.number()));
            model.addAttribute("virtualCards", bank.virtualCards(account.number()));
            model.addAttribute("savingsGoals", bank.savingsGoals(account.number()));
            model.addAttribute("budgets", bank.monthlyBudgets(account.number()));
            addCashflowChart(model, all);
            addMonthlyOverview(model, all);
            return "dashboard";
        } catch (Exception e) {
            flash.addFlashAttribute("error", "Could not load your account. Please try again.");
            return "redirect:/";
        }
    }

    @GetMapping("/financial-tools")
    public String financialTools(HttpSession session, Model model) {
        BankService.Account account = current(session);
        if (account == null) return "redirect:/";
        try {
            model.addAttribute("account", account);
            model.addAttribute("balance", bank.balance(account.number()));
            model.addAttribute("virtualCards", bank.virtualCards(account.number()));
            model.addAttribute("savingsGoals", bank.savingsGoals(account.number()));
            model.addAttribute("budgets", bank.monthlyBudgets(account.number()));
            return "financial-tools";
        } catch (Exception e) { return "redirect:/dashboard"; }
    }

    @GetMapping("/admin/products")
    public String adminProducts(HttpSession session, Model model) {
        if (!Boolean.TRUE.equals(session.getAttribute("isAdmin"))) return "redirect:/";
        model.addAttribute("adminEmail", session.getAttribute("adminEmail"));
        try {
            model.addAttribute("adminVirtualCards", bank.allVirtualCards());
            model.addAttribute("adminSavingsGoals", bank.allSavingsGoals());
            model.addAttribute("adminBudgets", bank.allMonthlyBudgets());
        } catch (Exception e) {
            model.addAttribute("adminVirtualCards", java.util.List.of());
            model.addAttribute("adminSavingsGoals", java.util.List.of());
            model.addAttribute("adminBudgets", java.util.List.of());
            model.addAttribute("adminError", "Unable to load product oversight data. Check the database connection.");
        }
        return "admin-products";
    }


    @GetMapping("/admin")
    public String admin(HttpSession session, Model model) {
        if (!Boolean.TRUE.equals(session.getAttribute("isAdmin"))) return "redirect:/";
        try {
            model.addAttribute("adminEmail", session.getAttribute("adminEmail"));
            model.addAttribute("accountCount", bank.totalAccounts());
            model.addAttribute("activeCount", bank.activeAccounts());
            model.addAttribute("suspendedCount", bank.suspendedAccounts());
            model.addAttribute("transactionCount", bank.totalTransactions());
            model.addAttribute("totalBalances", bank.totalBalances());
            model.addAttribute("accounts", bank.allAccounts());
            model.addAttribute("recentTransactions", bank.recentAdminTransactions(25));
            model.addAttribute("scheduledTransfers", bank.allScheduledTransfers());
            model.addAttribute("adminVirtualCards", bank.allVirtualCards());
            model.addAttribute("adminSavingsGoals", bank.allSavingsGoals());
            model.addAttribute("adminBudgets", bank.allMonthlyBudgets());
            return "admin";
        } catch (Exception e) {
            model.addAttribute("adminEmail", session.getAttribute("adminEmail"));
            model.addAttribute("accountCount", 0);
            model.addAttribute("activeCount", 0);
            model.addAttribute("suspendedCount", 0);
            model.addAttribute("transactionCount", 0);
            model.addAttribute("totalBalances", 0.0);
            model.addAttribute("accounts", java.util.List.of());
            model.addAttribute("recentTransactions", java.util.List.of());
            model.addAttribute("scheduledTransfers", java.util.List.of());
            model.addAttribute("adminVirtualCards", java.util.List.of());
            model.addAttribute("adminSavingsGoals", java.util.List.of());
            model.addAttribute("adminBudgets", java.util.List.of());
            model.addAttribute("adminError", "Unable to load admin data. Check the database connection.");
            return "admin";
        }
    }

    @PostMapping("/admin/account/status")
    public String adminAccountStatus(@RequestParam String accountNumber, @RequestParam String status,
                                     HttpSession session, RedirectAttributes flash) {
        if (!Boolean.TRUE.equals(session.getAttribute("isAdmin"))) return "redirect:/";
        try {
            bank.setAccountStatus(accountNumber, status);
            flash.addFlashAttribute("success", "Account status updated.");
        } catch (Exception e) { flash.addFlashAttribute("error", safeMessage(e)); }
        return "redirect:/admin";
    }


    @PostMapping("/admin/card/status")
    public String adminCardStatus(@RequestParam long id,@RequestParam String status,HttpSession session,RedirectAttributes flash) {
        if (!Boolean.TRUE.equals(session.getAttribute("isAdmin"))) return "redirect:/";
        try { bank.adminSetVirtualCardStatus(id,status); flash.addFlashAttribute("success","Virtual card status updated."); }
        catch(Exception e) { flash.addFlashAttribute("error",safeMessage(e)); }
        return "redirect:/admin/products";
    }

    @PostMapping("/admin/account/adjust")
    public String adminAdjust(@RequestParam String accountNumber, @RequestParam double amount,
                              @RequestParam String direction, @RequestParam String reason,
                              HttpSession session, RedirectAttributes flash) {
        if (!Boolean.TRUE.equals(session.getAttribute("isAdmin"))) return "redirect:/";
        try {
            if (!"CREDIT".equals(direction) && !"DEBIT".equals(direction)) throw new IllegalArgumentException("Choose a valid adjustment type.");
            bank.adminAdjustBalance(accountNumber, amount, "CREDIT".equals(direction), reason);
            flash.addFlashAttribute("success", "Adjustment recorded in the account ledger.");
        } catch (Exception e) { flash.addFlashAttribute("error", safeMessage(e)); }
        return "redirect:/admin";
    }

    @PostMapping("/beneficiaries/add")
    public String addBeneficiary(@RequestParam String nickname,@RequestParam String recipientAccount,HttpSession session,RedirectAttributes flash) {
        BankService.Account account=current(session);if(account==null)return "redirect:/";
        try{bank.addBeneficiary(account.number(),recipientAccount.trim(),nickname);flash.addFlashAttribute("success","Beneficiary saved.");}
        catch(Exception e){flash.addFlashAttribute("error",safeMessage(e));}return "redirect:/dashboard";
    }
    @PostMapping("/beneficiaries/remove")
    public String removeBeneficiary(@RequestParam long id,HttpSession session,RedirectAttributes flash) {
        BankService.Account account=current(session);if(account==null)return "redirect:/";
        try{bank.removeBeneficiary(account.number(),id);flash.addFlashAttribute("success","Beneficiary removed.");}
        catch(Exception e){flash.addFlashAttribute("error",safeMessage(e));}return "redirect:/dashboard";
    }
    @PostMapping("/transfer/schedule")
    public String scheduleTransfer(@RequestParam long friendId,@RequestParam double amount,@RequestParam String scheduledDate,@RequestParam(defaultValue="") String note,HttpSession session,RedirectAttributes flash) {
        BankService.Account account=current(session);if(account==null)return "redirect:/";
        try{bank.scheduleTransfer(account.number(),friendId,amount,scheduledDate,note);flash.addFlashAttribute("success","Transfer instruction queued. No funds have moved.");}
        catch(Exception e){flash.addFlashAttribute("error",safeMessage(e));}return "redirect:/dashboard";
    }
    @PostMapping("/transfer/schedule/cancel")
    public String cancelScheduledTransfer(@RequestParam long id,HttpSession session,RedirectAttributes flash) {
        BankService.Account account=current(session);if(account==null)return "redirect:/";
        try{bank.cancelScheduledTransfer(account.number(),id);flash.addFlashAttribute("success","Scheduled transfer cancelled.");}
        catch(Exception e){flash.addFlashAttribute("error",safeMessage(e));}return "redirect:/dashboard";
    }

    @PostMapping("/friends/add")
    public String addFriend(@RequestParam String displayName,@RequestParam String friendEmail,HttpSession session,RedirectAttributes flash) {
        BankService.Account account=current(session);if(account==null)return "redirect:/";
        try{bank.addFriendByIdentity(account.number(),displayName,friendEmail);flash.addFlashAttribute("success","Friend added to your list.");}
        catch(Exception e){flash.addFlashAttribute("error",safeMessage(e));}
        return "redirect:/dashboard";
    }
    @PostMapping("/friends/remove")
    public String removeFriend(@RequestParam long id,HttpSession session,RedirectAttributes flash) {
        BankService.Account account=current(session);if(account==null)return "redirect:/";
        try{bank.removeFriend(account.number(),id);flash.addFlashAttribute("success","Friend removed from your list.");}
        catch(Exception e){flash.addFlashAttribute("error",safeMessage(e));}
        return "redirect:/dashboard";
    }


    @PostMapping("/cards/create")
    public String createVirtualCard(@RequestParam String nickname,@RequestParam double monthlyLimit,HttpSession session,RedirectAttributes flash) {
        BankService.Account account=current(session);if(account==null)return "redirect:/";
        try{bank.createVirtualCard(account.number(),nickname,monthlyLimit);flash.addFlashAttribute("success","Virtual card created.");}
        catch(Exception e){flash.addFlashAttribute("error",safeMessage(e));}
        return "redirect:/financial-tools";
    }
    @PostMapping("/cards/status")
    public String virtualCardStatus(@RequestParam long id,@RequestParam String status,HttpSession session,RedirectAttributes flash) {
        BankService.Account account=current(session);if(account==null)return "redirect:/";
        try{bank.setVirtualCardStatus(account.number(),id,status);flash.addFlashAttribute("success","Virtual card status updated.");}
        catch(Exception e){flash.addFlashAttribute("error",safeMessage(e));}
        return "redirect:/financial-tools";
    }
    @PostMapping("/cards/limit")
    public String virtualCardLimit(@RequestParam long id,@RequestParam double monthlyLimit,HttpSession session,RedirectAttributes flash) {
        BankService.Account account=current(session);if(account==null)return "redirect:/";
        try{bank.updateVirtualCardLimit(account.number(),id,monthlyLimit);flash.addFlashAttribute("success","Virtual card spending limit updated.");}
        catch(Exception e){flash.addFlashAttribute("error",safeMessage(e));}
        return "redirect:/financial-tools";
    }
    @PostMapping("/savings/create")
    public String createSavingsGoal(@RequestParam String title,@RequestParam double targetAmount,HttpSession session,RedirectAttributes flash) {
        BankService.Account account=current(session);if(account==null)return "redirect:/";
        try{bank.createSavingsGoal(account.number(),title,targetAmount);flash.addFlashAttribute("success","Savings goal created.");}
        catch(Exception e){flash.addFlashAttribute("error",safeMessage(e));}
        return "redirect:/financial-tools";
    }
    @PostMapping("/savings/contribute")
    public String contributeSavings(@RequestParam long id,@RequestParam double amount,HttpSession session,RedirectAttributes flash) {
        BankService.Account account=current(session);if(account==null)return "redirect:/";
        try{bank.contributeToSavingsGoal(account.number(),id,amount);flash.addFlashAttribute("success","Funds moved from your available balance into the savings goal.");}
        catch(Exception e){flash.addFlashAttribute("error",safeMessage(e));}
        return "redirect:/financial-tools";
    }
    @PostMapping("/savings/withdraw")
    public String withdrawSavings(@RequestParam long id,@RequestParam double amount,HttpSession session,RedirectAttributes flash) {
        BankService.Account account=current(session);if(account==null)return "redirect:/";
        try{bank.withdrawFromSavingsGoal(account.number(),id,amount);flash.addFlashAttribute("success","Savings returned to your available balance.");}
        catch(Exception e){flash.addFlashAttribute("error",safeMessage(e));}
        return "redirect:/financial-tools";
    }
    @PostMapping("/savings/delete")
    public String deleteSavings(@RequestParam long id,HttpSession session,RedirectAttributes flash) {
        BankService.Account account=current(session);if(account==null)return "redirect:/";
        try{bank.deleteSavingsGoal(account.number(),id);flash.addFlashAttribute("success","Savings goal closed and remaining funds returned to your balance.");}
        catch(Exception e){flash.addFlashAttribute("error",safeMessage(e));}
        return "redirect:/financial-tools";
    }
    @PostMapping("/budgets/save")
    public String saveBudget(@RequestParam String category,@RequestParam double monthlyLimit,HttpSession session,RedirectAttributes flash) {
        BankService.Account account=current(session);if(account==null)return "redirect:/";
        try{bank.saveMonthlyBudget(account.number(),category,monthlyLimit);flash.addFlashAttribute("success","Monthly budget saved.");}
        catch(Exception e){flash.addFlashAttribute("error",safeMessage(e));}
        return "redirect:/financial-tools";
    }

    @PostMapping("/admin/logout")
    public String adminLogout(HttpSession session) {
        session.invalidate();
        return "redirect:/";
    }

    @PostMapping("/deposit")
    public String deposit(@RequestParam double amount, HttpSession session, RedirectAttributes flash) {
        return transact(amount, session, flash, true);
    }
    @PostMapping("/transfer")
    public String transfer(@RequestParam String recipientAccount, @RequestParam double amount,
                           HttpSession session, RedirectAttributes flash) {
        BankService.Account account = current(session);
        if (account == null) return "redirect:/";
        try {
            bank.transfer(account.number(), recipientAccount.trim(), amount);
            flash.addFlashAttribute("success", "Transfer completed and recorded in the simulated ledger.");
        } catch (Exception e) { flash.addFlashAttribute("error", safeMessage(e)); }
        return "redirect:/dashboard";
    }
    @PostMapping("/withdraw")
    public String withdraw(@RequestParam double amount, HttpSession session, RedirectAttributes flash) {
        return transact(amount, session, flash, false);
    }
    private String transact(double amount, HttpSession session, RedirectAttributes flash, boolean deposit) {
        BankService.Account account = current(session);
        if (account == null) return "redirect:/";
        try {
            if (deposit) {
                bank.deposit(account.number(), amount);
                flash.addFlashAttribute("success", "Deposit completed successfully.");
            } else {
                long transactionId = bank.withdraw(account.number(), amount);
                flash.addFlashAttribute("success", "Withdrawal completed. Your receipt is ready to download.");
                return "redirect:/receipt/" + transactionId;
            }
        } catch (Exception e) { flash.addFlashAttribute("error", safeMessage(e)); }
        return "redirect:/dashboard";
    }
    @GetMapping("/transactions")
    public String transactions(HttpSession session, Model model) {
        BankService.Account account = current(session);
        if (account == null) return "redirect:/";
        try {
            model.addAttribute("account", account);
            List<BankService.Transaction> history = bank.history(account.number());
            model.addAttribute("transactions", history);
            model.addAttribute("transactionCount", history.size());
            model.addAttribute("totalCredits", history.stream().filter(tx -> isCredit(tx.type())).mapToDouble(BankService.Transaction::amount).sum());
            model.addAttribute("totalDebits", history.stream().filter(tx -> !isCredit(tx.type())).mapToDouble(BankService.Transaction::amount).sum());
            return "transactions";
        } catch (Exception e) { return "redirect:/dashboard"; }
    }
    @GetMapping(value="/admin/ledger.csv", produces="text/csv")
    @ResponseBody
    public String adminLedgerCsv(HttpSession session, HttpServletResponse response) {
        if (!Boolean.TRUE.equals(session.getAttribute("isAdmin"))) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return "Administrator sign-in required";
        }
        try {
            response.setHeader("Content-Disposition", "attachment; filename=northstar-admin-ledger.csv");
            StringBuilder out = new StringBuilder("Date,Account,Customer,Type,Description,Amount (INR)").append((char)10);
            for (BankService.AdminTransaction tx : bank.recentAdminTransactions(5000)) {
                out.append(csvField(tx.date())).append(",")
                   .append(csvField("•••• " + tx.accountNumber().substring(Math.max(0, tx.accountNumber().length() - 4)))).append(",")
                   .append(csvField(tx.holder())).append(",")
                   .append(csvField(tx.type())).append(",")
                   .append(csvField(tx.note())).append(",")
                   .append(String.format(Locale.US, "%.2f", tx.amount())).append((char)10);
            }
            return out.toString();
        } catch (Exception e) {
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            return "Unable to export ledger";
        }
    }

    private boolean isCredit(String type) {
        String value = type == null ? "" : type.toUpperCase(Locale.ROOT);
        return value.equals("DEPOSIT") || value.equals("ADMIN_CREDIT") || value.equals("TRANSFER_IN") || value.equals("SAVINGS_RELEASE");
    }

    @GetMapping(value="/statement.csv", produces="text/csv")
    @ResponseBody
    public String statementCsv(HttpSession session, HttpServletResponse response) {
        BankService.Account account = current(session);
        if (account == null) { response.setStatus(401); return "Sign in required"; }
        try {
            response.setHeader("Content-Disposition", "attachment; filename=northstar-account-statement.csv");
            StringBuilder out = new StringBuilder("Transaction ID,Date,Type,Description,Amount (INR)").append((char)10);
            for (BankService.Transaction tx : bank.history(account.number())) {
                out.append(tx.id()).append(",").append(csvField(tx.date())).append(",").append(tx.type()).append(",").append(csvField(tx.note())).append(",").append(String.format(java.util.Locale.US, "%.2f", tx.amount())).append((char)10);
            }
            return out.toString();
        } catch (Exception e) { response.setStatus(500); return "Unable to generate statement"; }
    }
    private String csvField(String value) {
        String quote = String.valueOf((char)34);
        String safe = value == null ? "" : value.replace(quote, quote + quote).replace((char)13, (char)32).replace((char)10, (char)32);
        return quote + safe + quote;
    }
    @GetMapping("/receipt/{id}")
    public String receipt(@PathVariable long id, HttpSession session, Model model) {
        BankService.Account account = current(session);
        if (account == null) return "redirect:/";
        try {
            BankService.Transaction tx = bank.transaction(account.number(), id);
            if (tx == null) return "redirect:/transactions";
            model.addAttribute("account", account);
            model.addAttribute("transaction", tx);
            model.addAttribute("balance", bank.balance(account.number()));
            String digits = tx.date().replaceAll("[^0-9]", "");
            model.addAttribute("receiptNumber", "NS-" + digits.substring(0, Math.min(8, digits.length())) + "-" + tx.id());
            return "receipt";
        } catch (Exception e) { return "redirect:/transactions"; }
    }

    @GetMapping("/receipt/{id}/pdf")
    public void downloadReceiptPdf(@PathVariable long id, HttpSession session, HttpServletResponse response) throws IOException {
        BankService.Account account = current(session);
        if (account == null) { response.sendError(HttpServletResponse.SC_UNAUTHORIZED); return; }
        try {
            BankService.Transaction tx = bank.transaction(account.number(), id);
            if (tx == null) { response.sendError(HttpServletResponse.SC_NOT_FOUND); return; }
            double currentBalance = bank.balance(account.number());
            String digits = tx.date() == null ? "" : tx.date().replaceAll("[^0-9]", "");
            String receiptNumber = "NS-" + digits.substring(0, Math.min(8, digits.length())) + "-" + tx.id();
            byte[] pdf;
            try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                PDPage page = new PDPage(PDRectangle.LETTER);
                document.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    pdfLine(content, new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 22, 58, 735, "NORTHSTAR ACCOUNT PORTAL");
                    pdfLine(content, new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10, 58, 714, "SIMULATED TRANSACTION RECEIPT");
                    pdfLine(content, new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 16, 58, 670,
                            tx.type().equalsIgnoreCase("WITHDRAWAL") ? "WITHDRAWAL SUCCESSFUL" : "TRANSACTION CONFIRMATION");
                    pdfLine(content, new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 21, 58, 632,
                            "INR " + String.format(Locale.US, "%,.2f", tx.amount()));
                    pdfLine(content, new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 11, 58, 580, "RECEIPT DETAILS");
                    PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
                    float y = 550;
                    String[][] rows = {
                        {"Receipt reference", receiptNumber},
                        {"Transaction ID", String.valueOf(tx.id())},
                        {"Account holder", account.holder()},
                        {"Account number", "Ending " + account.number().substring(Math.max(0, account.number().length() - 4))},
                        {"Transaction type", tx.type()},
                        {"Date and time", tx.date()},
                        {"Description", tx.note()},
                        {"Current balance at generation", "INR " + String.format(Locale.US, "%,.2f", currentBalance)}
                    };
                    for (String[] row : rows) {
                        pdfLine(content, regular, 10, 58, y, row[0]);
                        pdfLine(content, new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 10, 245, y, pdfSafe(row[1]));
                        y -= 27;
                    }
                    pdfLine(content, regular, 9, 58, 260, "This is an academic software simulation, not a bank-issued receipt or proof of real payment.");
                    pdfLine(content, regular, 9, 58, 244, "Generated electronically. No signature required.");
                }
                document.save(output);
                pdf = output.toByteArray();
            }
            response.setContentType("application/pdf");
            response.setHeader("Content-Disposition", "attachment; filename=Northstar-Withdrawal-Receipt-" + id + ".pdf");
            response.setHeader("Cache-Control", "no-store");
            response.setContentLength(pdf.length);
            response.getOutputStream().write(pdf);
        } catch (Exception e) {
            if (!response.isCommitted()) response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Unable to generate receipt PDF.");
        }
    }

    private void pdfLine(PDPageContentStream content, PDType1Font font, float size,
                         float x, float y, String value) throws IOException {
        content.beginText();
        content.setFont(font, size);
        content.newLineAtOffset(x, y);
        content.showText(pdfSafe(value));
        content.endText();
    }

    private String pdfSafe(String value) {
        return value == null ? "" : value.replaceAll("[^\\x20-\\x7E]", "?");
    }


    public record CategorySpend(String label, double amount, String color, int percent) {}

    private void addMonthlyOverview(Model model, List<BankService.Transaction> transactions) {
        String currentMonth = YearMonth.now().toString();
        double income = 0, expenses = 0;
        Map<String,Double> categories = new LinkedHashMap<>();
        categories.put("Transfers", 0.0);
        categories.put("Withdrawals", 0.0);
        categories.put("Other debits", 0.0);
        for (BankService.Transaction tx : transactions) {
            try {
                String date = tx.date();
                if (date == null || date.length() < 7 || !date.substring(0,7).equals(currentMonth)) continue;
                String type = tx.type() == null ? "" : tx.type().toUpperCase(Locale.ROOT);
                double amount = Math.max(0, tx.amount());
                if (type.equals("DEPOSIT") || type.equals("ADMIN_CREDIT") || type.equals("TRANSFER_IN") || type.equals("SAVINGS_RELEASE")) {
                    income += amount;
                } else if (type.equals("WITHDRAWAL") || type.equals("ADMIN_DEBIT") || type.equals("TRANSFER_OUT") || type.equals("SAVINGS_ADD")) {
                    expenses += amount;
                    if (type.equals("TRANSFER_OUT")) categories.merge("Transfers", amount, Double::sum);
                    else if (type.equals("WITHDRAWAL")) categories.merge("Withdrawals", amount, Double::sum);
                    else categories.merge("Other debits", amount, Double::sum);
                }
            } catch (Exception ignored) { }
        }
        double total = categories.values().stream().mapToDouble(Double::doubleValue).sum();
        List<CategorySpend> spend = new ArrayList<>();
        String[] colors = {"#35c9f4", "#32dfa9", "#ffbd4a"};
        int index = 0;
        for (Map.Entry<String,Double> entry : categories.entrySet()) {
            int percent = total > 0 ? (int)Math.round(entry.getValue() / total * 100) : 0;
            spend.add(new CategorySpend(entry.getKey(), entry.getValue(), colors[index++], percent));
        }
        model.addAttribute("monthIncome", income);
        model.addAttribute("monthExpenses", expenses);
        model.addAttribute("categorySpend", spend);
        model.addAttribute("hasMonthlyActivity", income > 0 || expenses > 0);
    }

    public record ChartMonth(String label, double credits, double debits, int creditHeight, int debitHeight) {}

    private void addCashflowChart(Model model, List<BankService.Transaction> transactions) {
        Map<YearMonth,double[]> monthly = new TreeMap<>();
        YearMonth now = YearMonth.now();
        for (int i=5;i>=0;i--) monthly.put(now.minusMonths(i), new double[2]);
        for (BankService.Transaction tx : transactions) {
            try {
                String date = tx.date();
                if (date == null || date.length() < 7) continue;
                YearMonth month = YearMonth.parse(date.substring(0,7));
                double[] sums = monthly.get(month);
                if (sums == null) continue;
                String type = tx.type() == null ? "" : tx.type().toUpperCase(Locale.ROOT);
                if (type.equals("DEPOSIT") || type.equals("ADMIN_CREDIT") || type.equals("TRANSFER_IN") || type.equals("SAVINGS_RELEASE")) sums[0] += tx.amount();
                else if (type.equals("WITHDRAWAL") || type.equals("ADMIN_DEBIT") || type.equals("TRANSFER_OUT") || type.equals("SAVINGS_ADD")) sums[1] += tx.amount();
            } catch (Exception ignored) { }
        }
        double max = monthly.values().stream().mapToDouble(v -> Math.max(v[0], v[1])).max().orElse(0);
        if (max <= 0) max = 1;
        List<ChartMonth> chart = new ArrayList<>();
        for (Map.Entry<YearMonth,double[]> entry : monthly.entrySet()) {
            double credits = entry.getValue()[0], debits = entry.getValue()[1];
            int creditHeight = credits > 0 ? Math.max(3, (int)Math.round(credits / max * 100)) : 0;
            int debitHeight = debits > 0 ? Math.max(3, (int)Math.round(debits / max * 100)) : 0;
            chart.add(new ChartMonth(entry.getKey().format(DateTimeFormatter.ofPattern("MMM yy")), credits, debits, creditHeight, debitHeight));
        }
        model.addAttribute("chartMonths", chart);
        model.addAttribute("hasCashflow", chart.stream().anyMatch(m -> m.credits() > 0 || m.debits() > 0));
    }
    @PostMapping("/logout")
    public String logout(HttpSession session) { session.invalidate(); return "redirect:/"; }

    @GetMapping("/health")
    @ResponseBody
    public String health() { return "ok"; }

    private BankService.Account current(HttpSession session) {
        Object value = session.getAttribute("bankAccount");
        if (value instanceof BankService.Account account) {
            try { if (bank.isAccountActive(account.number())) return account; }
            catch (Exception ignored) { }
            session.removeAttribute("bankAccount");
        }
        return null;
    }
    private boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
    private String safeMessage(Exception e) {
        if (e instanceof IllegalArgumentException) return e.getMessage();
        return "The request could not be completed. Please try again.";
    }
}