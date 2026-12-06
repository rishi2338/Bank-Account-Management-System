package com.rishi.bank;

import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class BankWebController {
    private final BankService bank = new BankService();

    @GetMapping("/")
    public String home(HttpSession session) {
        return session.getAttribute("bankAccount") == null ? "index" : "redirect:/dashboard";
    }

    @GetMapping("/register")
    public String registerPage() { return "register"; }

    @PostMapping("/register")
    public String register(@RequestParam String name, @RequestParam String email, @RequestParam String pin,
                           @RequestParam(defaultValue = "0") double openingDeposit,
                           RedirectAttributes flash) {
        try {
            BankService.Account account = bank.createAccount(name, email, pin, openingDeposit);
            flash.addFlashAttribute("success", "Account created. Your account number is " + account.number());
            return "redirect:/";
        } catch (Exception e) {
            flash.addFlashAttribute("error", safeMessage(e));
            return "redirect:/register";
        }
    }

    @PostMapping("/login")
    public String login(@RequestParam String email, @RequestParam String pin,
                        HttpSession session, HttpServletRequest request, RedirectAttributes flash) {
        try {
            BankService.Account account = bank.login(email, pin);
            if (account == null) {
                flash.addFlashAttribute("error", "The email address or PIN is incorrect.");
                return "redirect:/";
            }
            request.changeSessionId();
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
            model.addAttribute("transactions", bank.history(account.number()).stream().limit(6).toList());
            return "dashboard";
        } catch (Exception e) {
            flash.addFlashAttribute("error", "Could not load your account. Please try again.");
            return "redirect:/";
        }
    }

    @PostMapping("/deposit")
    public String deposit(@RequestParam double amount, HttpSession session, RedirectAttributes flash) {
        return transact(amount, session, flash, true);
    }

    @PostMapping("/withdraw")
    public String withdraw(@RequestParam double amount, HttpSession session, RedirectAttributes flash) {
        return transact(amount, session, flash, false);
    }

    private String transact(double amount, HttpSession session, RedirectAttributes flash, boolean deposit) {
        BankService.Account account = current(session);
        if (account == null) return "redirect:/";
        try {
            if (deposit) bank.deposit(account.number(), amount);
            else bank.withdraw(account.number(), amount);
            flash.addFlashAttribute("success", deposit ? "Deposit completed successfully." : "Withdrawal completed successfully.");
        } catch (Exception e) {
            flash.addFlashAttribute("error", safeMessage(e));
        }
        return "redirect:/dashboard";
    }

    @GetMapping("/transactions")
    public String transactions(HttpSession session, Model model) {
        BankService.Account account = current(session);
        if (account == null) return "redirect:/";
        try {
            model.addAttribute("account", account);
            model.addAttribute("transactions", bank.history(account.number()));
            return "transactions";
        } catch (Exception e) {
            return "redirect:/dashboard";
        }
    }

    @PostMapping("/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/";
    }

    @GetMapping("/health")
    @ResponseBody
    public String health() { return "ok"; }

    private BankService.Account current(HttpSession session) {
        Object value = session.getAttribute("bankAccount");
        return value instanceof BankService.Account account ? account : null;
    }

    private String safeMessage(Exception e) {
        if (e instanceof IllegalArgumentException) return e.getMessage();
        return "The request could not be completed. Please try again.";
    }
}
