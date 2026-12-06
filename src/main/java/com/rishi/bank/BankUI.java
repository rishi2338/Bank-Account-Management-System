package com.rishi.bank;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

public class BankUI extends JFrame {
    private final BankService service = new BankService();
    private final Color background = new Color(10, 16, 29);
    private final Color surface = new Color(18, 27, 44);
    private final Color surfaceLight = new Color(25, 37, 58);
    private final Color accent = new Color(67, 151, 255);
    private final Color teal = new Color(55, 211, 177);
    private final Color muted = new Color(145, 160, 183);
    private final Color white = new Color(238, 244, 252);
    private final NumberFormat money = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
    private BankService.Account current;

    public BankUI() {
        setTitle("Northstar Bank | Digital Banking");
        setSize(1180, 760);
        setMinimumSize(new Dimension(940, 650));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); }
        catch (Exception ignored) {}
        showWelcome();
    }

    private Font font(int size, int style) { return new Font("Segoe UI", style, size); }

    private JPanel page(String title, String subtitle) {
        JPanel root = new JPanel(new BorderLayout(20, 20));
        root.setBackground(background);
        root.setBorder(new EmptyBorder(34, 42, 34, 42));
        JPanel heading = new JPanel();
        heading.setOpaque(false);
        heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));
        JLabel titleLabel = new JLabel(title);
        titleLabel.setFont(font(28, Font.BOLD));
        titleLabel.setForeground(white);
        JLabel subLabel = new JLabel(subtitle);
        subLabel.setFont(font(13, Font.PLAIN));
        subLabel.setForeground(muted);
        heading.add(titleLabel);
        heading.add(Box.createVerticalStrut(7));
        heading.add(subLabel);
        root.add(heading, BorderLayout.NORTH);
        return root;
    }

    private RoundedPanel panel(Color color, int radius) {
        return new RoundedPanel(color, radius);
    }

    private JButton button(String text) {
        JButton b = new JButton(text);
        b.setFont(font(13, Font.BOLD));
        b.setForeground(Color.WHITE);
        b.setBackground(accent);
        b.setFocusPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setBorder(new EmptyBorder(12, 20, 12, 20));
        b.setOpaque(true);
        b.setBorderPainted(false);
        b.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) { b.setBackground(new Color(91, 169, 255)); }
            public void mouseExited(MouseEvent e) { b.setBackground(accent); }
        });
        return b;
    }

    private JButton quietButton(String text) {
        JButton b = button(text);
        b.setBackground(surfaceLight);
        b.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) { b.setBackground(new Color(42, 58, 82)); }
            public void mouseExited(MouseEvent e) { b.setBackground(surfaceLight); }
        });
        return b;
    }

    private JTextField field(int columns) {
        JTextField f = new JTextField(columns);
        f.setFont(font(14, Font.PLAIN));
        f.setForeground(white);
        f.setCaretColor(white);
        f.setBackground(surfaceLight);
        f.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(49, 66, 91)),
                new EmptyBorder(10, 12, 10, 12)));
        f.setPreferredSize(new Dimension(300, 42));
        return f;
    }

    private void install(JComponent view) {
        view.setOpaque(true);
        setContentPane(view);
        revalidate();
        repaint();
        view.setVisible(false);
        Timer reveal = new Timer(18, null);
        final int[] step = {0};
        reveal.addActionListener(e -> {
            step[0]++;
            view.setVisible(true);
            if (step[0] >= 5) reveal.stop();
        });
        reveal.start();
    }

    private void showWelcome() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(background);
        root.setBorder(new EmptyBorder(34, 48, 34, 48));

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        JLabel brand = new JLabel("NORTHSTAR");
        brand.setFont(font(18, Font.BOLD));
        brand.setForeground(white);
        JLabel tag = new JLabel("DIGITAL BANKING");
        tag.setFont(font(10, Font.BOLD));
        tag.setForeground(teal);
        top.add(brand, BorderLayout.WEST);
        top.add(tag, BorderLayout.EAST);
        root.add(top, BorderLayout.NORTH);

        JPanel center = new JPanel(new GridBagLayout());
        center.setOpaque(false);
        RoundedPanel hero = panel(surface, 28);
        hero.setLayout(new BoxLayout(hero, BoxLayout.Y_AXIS));
        hero.setBorder(new EmptyBorder(48, 54, 48, 54));
        hero.setPreferredSize(new Dimension(540, 430));

        JLabel eyebrow = new JLabel("BANKING, REIMAGINED");
        eyebrow.setFont(font(11, Font.BOLD));
        eyebrow.setForeground(teal);
        eyebrow.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel title = new JLabel("<html><div style='text-align:center'>Your money.<br>Moving forward.</div></html>");
        title.setFont(font(35, Font.BOLD));
        title.setForeground(white);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel desc = new JLabel("<html><div style='text-align:center'>A clearer view of your finances, with everyday banking<br>tools in one secure place.</div></html>");
        desc.setFont(font(13, Font.PLAIN));
        desc.setForeground(muted);
        desc.setAlignmentX(Component.CENTER_ALIGNMENT);
        JButton login = button("Sign in to your account");
        login.setAlignmentX(Component.CENTER_ALIGNMENT);
        JButton create = quietButton("Open a new account");
        create.setAlignmentX(Component.CENTER_ALIGNMENT);
        login.addActionListener(e -> showLogin());
        create.addActionListener(e -> showCreate());

        hero.add(Box.createVerticalGlue());
        hero.add(eyebrow);
        hero.add(Box.createVerticalStrut(20));
        hero.add(title);
        hero.add(Box.createVerticalStrut(16));
        hero.add(desc);
        hero.add(Box.createVerticalStrut(32));
        hero.add(login);
        hero.add(Box.createVerticalStrut(12));
        hero.add(create);
        hero.add(Box.createVerticalGlue());
        center.add(hero);
        root.add(center, BorderLayout.CENTER);

        JLabel footer = new JLabel("NORTHSTAR BANK  •  SIMPLE, SECURE, PERSONAL");
        footer.setFont(font(10, Font.BOLD));
        footer.setForeground(new Color(91, 108, 133));
        root.add(footer, BorderLayout.SOUTH);
        install(root);
    }

    private void showLogin() {
        JPanel root = page("Welcome back", "Sign in with your email address and secure PIN.");
        JPanel wrap = new JPanel(new GridBagLayout());
        wrap.setOpaque(false);
        RoundedPanel form = panel(surface, 22);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.setBorder(new EmptyBorder(30, 34, 30, 34));
        form.setPreferredSize(new Dimension(440, 310));

        JTextField account = field(22);
        JPasswordField pin = new JPasswordField(22);
        stylePassword(pin);
        addStackedField(form, "EMAIL ADDRESS", account);
        addStackedField(form, "4-DIGIT PIN", pin);
        JButton signIn = button("Sign in");
        JButton back = quietButton("Back");
        signIn.setAlignmentX(Component.LEFT_ALIGNMENT);
        back.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.add(Box.createVerticalStrut(18));
        form.add(signIn);
        form.add(Box.createVerticalStrut(10));
        form.add(back);
        signIn.addActionListener(e -> {
            try {
                current = service.login(account.getText().trim(), new String(pin.getPassword()));
                if (current == null) message("The email address or PIN is incorrect.", JOptionPane.ERROR_MESSAGE);
                else showDashboard();
            } catch (Exception ex) { error(ex); }
        });
        pin.addActionListener(e -> signIn.doClick());
        back.addActionListener(e -> showWelcome());
        wrap.add(form);
        root.add(wrap, BorderLayout.CENTER);
        install(root);
    }

    private void showCreate() {
        JPanel root = page("Open an account", "Create your Northstar account in a few simple steps.");
        JPanel wrap = new JPanel(new GridBagLayout());
        wrap.setOpaque(false);
        RoundedPanel form = panel(surface, 22);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.setBorder(new EmptyBorder(28, 34, 28, 34));
        form.setPreferredSize(new Dimension(470, 450));

        JTextField name = field(22);
        JTextField email = field(22);
        JPasswordField pin = new JPasswordField(22);
        stylePassword(pin);
        JTextField opening = field(22);
        opening.setText("0");
        addStackedField(form, "ACCOUNT HOLDER NAME", name);
        addStackedField(form, "EMAIL ADDRESS", email);
        addStackedField(form, "CREATE 4-DIGIT PIN", pin);
        addStackedField(form, "OPENING DEPOSIT (INR)", opening);
        JButton create = button("Create account");
        JButton back = quietButton("Back");
        create.setAlignmentX(Component.LEFT_ALIGNMENT);
        back.setAlignmentX(Component.LEFT_ALIGNMENT);
        form.add(Box.createVerticalStrut(14));
        form.add(create);
        form.add(Box.createVerticalStrut(10));
        form.add(back);
        create.addActionListener(e -> {
            try {
                BankService.Account a = service.createAccount(name.getText(), email.getText(), new String(pin.getPassword()),
                        Double.parseDouble(opening.getText().trim()));
                JOptionPane.showMessageDialog(this,
                        "Your account is ready.\n\nAccount number: " + a.number()
                                + "\n\nKeep this number safe; you will need it to sign in.",
                        "Account created", JOptionPane.INFORMATION_MESSAGE);
                showLogin();
            } catch (Exception ex) { error(ex); }
        });
        back.addActionListener(e -> showWelcome());
        wrap.add(form);
        root.add(wrap, BorderLayout.CENTER);
        install(root);
    }

    private void stylePassword(JPasswordField field) {
        field.setFont(font(14, Font.PLAIN));
        field.setForeground(white);
        field.setCaretColor(white);
        field.setBackground(surfaceLight);
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(49, 66, 91)),
                new EmptyBorder(10, 12, 10, 12)));
        field.setPreferredSize(new Dimension(300, 42));
    }

    private void addStackedField(JPanel panel, String label, JComponent input) {
        JLabel l = new JLabel(label);
        l.setFont(font(10, Font.BOLD));
        l.setForeground(muted);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        input.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(l);
        panel.add(Box.createVerticalStrut(7));
        panel.add(input);
        panel.add(Box.createVerticalStrut(17));
    }

    private void showDashboard() {
        JPanel shell = new JPanel(new BorderLayout());
        shell.setBackground(background);

        JPanel sidebar = new JPanel();
        sidebar.setBackground(new Color(13, 21, 36));
        sidebar.setPreferredSize(new Dimension(220, 0));
        sidebar.setBorder(new EmptyBorder(28, 18, 24, 18));
        sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));

        JLabel brand = new JLabel("NORTHSTAR");
        brand.setFont(font(17, Font.BOLD));
        brand.setForeground(white);
        JLabel bank = new JLabel("PRIVATE BANKING");
        bank.setFont(font(9, Font.BOLD));
        bank.setForeground(teal);
        sidebar.add(brand);
        sidebar.add(Box.createVerticalStrut(5));
        sidebar.add(bank);
        sidebar.add(Box.createVerticalStrut(48));
        sidebar.add(navLabel("OVERVIEW"));
        sidebar.add(Box.createVerticalStrut(12));
        JButton overview = navButton("◈   Dashboard", true);
        JButton deposit = navButton("＋   Deposit money", false);
        JButton withdraw = navButton("↗   Withdraw money", false);
        JButton history = navButton("▤   Transactions", false);
        sidebar.add(overview);
        sidebar.add(Box.createVerticalStrut(8));
        sidebar.add(deposit);
        sidebar.add(Box.createVerticalStrut(8));
        sidebar.add(withdraw);
        sidebar.add(Box.createVerticalStrut(8));
        sidebar.add(history);
        sidebar.add(Box.createVerticalGlue());

        RoundedPanel accountChip = panel(surfaceLight, 14);
        accountChip.setLayout(new BoxLayout(accountChip, BoxLayout.Y_AXIS));
        accountChip.setBorder(new EmptyBorder(14, 14, 14, 14));
        JLabel accountName = new JLabel(current.holder());
        accountName.setFont(font(12, Font.BOLD));
        accountName.setForeground(white);
        JLabel accountNo = new JLabel("A/C  " + maskAccount(current.number()));
        accountNo.setFont(font(10, Font.PLAIN));
        accountNo.setForeground(muted);
        accountChip.add(accountName);
        accountChip.add(Box.createVerticalStrut(5));
        accountChip.add(accountNo);
        sidebar.add(accountChip);
        sidebar.add(Box.createVerticalStrut(16));
        JButton logout = navButton("↪   Sign out", false);
        logout.addActionListener(e -> { current = null; showWelcome(); });
        sidebar.add(logout);

        JPanel main = new JPanel(new BorderLayout(0, 24));
        main.setOpaque(false);
        main.setBorder(new EmptyBorder(30, 34, 30, 34));
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JPanel heading = new JPanel();
        heading.setOpaque(false);
        heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));
        JLabel greeting = new JLabel("Good to see you, " + current.holder());
        greeting.setFont(font(25, Font.BOLD));
        greeting.setForeground(white);
        JLabel dateLine = new JLabel("Here is your account overview.");
        dateLine.setFont(font(12, Font.PLAIN));
        dateLine.setForeground(muted);
        heading.add(greeting);
        heading.add(Box.createVerticalStrut(6));
        heading.add(dateLine);
        JLabel status = new JLabel("●  ACCOUNT ACTIVE");
        status.setFont(font(10, Font.BOLD));
        status.setForeground(teal);
        header.add(heading, BorderLayout.WEST);
        header.add(status, BorderLayout.EAST);
        main.add(header, BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(0, 18));
        body.setOpaque(false);
        RoundedPanel balanceCard = new RoundedPanel(new Color(26, 75, 129), 22) {
            protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setPaint(new GradientPaint(0, 0, new Color(33, 105, 177), getWidth(), getHeight(), new Color(20, 55, 99)));
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 22, 22);
                g.dispose();
                super.paintChildren(graphics);
            }
        };
        balanceCard.setLayout(new BorderLayout());
        balanceCard.setBorder(new EmptyBorder(24, 28, 24, 28));
        JPanel balanceInfo = new JPanel();
        balanceInfo.setOpaque(false);
        balanceInfo.setLayout(new BoxLayout(balanceInfo, BoxLayout.Y_AXIS));
        JLabel balanceCaption = new JLabel("TOTAL AVAILABLE BALANCE");
        balanceCaption.setFont(font(10, Font.BOLD));
        balanceCaption.setForeground(new Color(207, 225, 246));
        JLabel balanceValue = new JLabel(money.format(serviceBalance()));
        balanceValue.setFont(font(34, Font.BOLD));
        balanceValue.setForeground(Color.WHITE);
        JLabel number = new JLabel("ACCOUNT  " + maskAccount(current.number()));
        number.setFont(font(11, Font.PLAIN));
        number.setForeground(new Color(207, 225, 246));
        balanceInfo.add(balanceCaption);
        balanceInfo.add(Box.createVerticalStrut(10));
        balanceInfo.add(balanceValue);
        balanceInfo.add(Box.createVerticalStrut(10));
        balanceInfo.add(number);
        balanceCard.add(balanceInfo, BorderLayout.CENTER);
        JLabel mark = new JLabel("N");
        mark.setFont(font(54, Font.BOLD));
        mark.setForeground(new Color(255, 255, 255, 65));
        balanceCard.add(mark, BorderLayout.EAST);
        body.add(balanceCard, BorderLayout.NORTH);

        JPanel lower = new JPanel(new GridLayout(1, 2, 18, 0));
        lower.setOpaque(false);
        JPanel actions = panel(surface, 20);
        actions.setLayout(new BoxLayout(actions, BoxLayout.Y_AXIS));
        actions.setBorder(new EmptyBorder(20, 20, 20, 20));
        JLabel actionTitle = sectionTitle("Quick actions");
        JLabel actionSub = mutedLabel("Manage your money");
        actions.add(actionTitle);
        actions.add(Box.createVerticalStrut(5));
        actions.add(actionSub);
        actions.add(Box.createVerticalStrut(22));
        actions.add(actionTile("Deposit money", "Add funds to your account", "＋", () -> amountAction(true)));
        actions.add(Box.createVerticalStrut(12));
        actions.add(actionTile("Withdraw money", "Take out available funds", "↗", () -> amountAction(false)));
        actions.add(Box.createVerticalStrut(12));
        actions.add(actionTile("View transactions", "Review your account activity", "▤", this::showHistory));
        lower.add(actions);

        RoundedPanel recent = panel(surface, 20);
        recent.setLayout(new BorderLayout(0, 14));
        recent.setBorder(new EmptyBorder(20, 20, 20, 20));
        JPanel recentHeader = new JPanel(new BorderLayout());
        recentHeader.setOpaque(false);
        recentHeader.add(sectionTitle("Recent activity"), BorderLayout.WEST);
        JButton seeAll = quietButton("View all");
        seeAll.setFont(font(10, Font.BOLD));
        seeAll.setBorder(new EmptyBorder(7, 10, 7, 10));
        seeAll.addActionListener(e -> showHistory());
        recentHeader.add(seeAll, BorderLayout.EAST);
        recent.add(recentHeader, BorderLayout.NORTH);
        recent.add(recentTable(), BorderLayout.CENTER);
        lower.add(recent);
        body.add(lower, BorderLayout.CENTER);
        main.add(body, BorderLayout.CENTER);

        shell.add(sidebar, BorderLayout.WEST);
        shell.add(main, BorderLayout.CENTER);
        overview.addActionListener(e -> showDashboard());
        deposit.addActionListener(e -> amountAction(true));
        withdraw.addActionListener(e -> amountAction(false));
        history.addActionListener(e -> showHistory());
        install(shell);
    }

    private double serviceBalance() {
        try { return service.balance(current.number()); }
        catch (Exception ex) { error(ex); return current.balance(); }
    }

    private String maskAccount(String number) {
        if (number == null || number.length() < 4) return number;
        return "•••• •••• " + number.substring(number.length() - 4);
    }

    private JLabel navLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(font(9, Font.BOLD));
        label.setForeground(new Color(100, 119, 148));
        return label;
    }

    private JButton navButton(String text, boolean selected) {
        JButton b = new JButton(text);
        b.setHorizontalAlignment(SwingConstants.LEFT);
        b.setFont(font(12, Font.BOLD));
        b.setForeground(selected ? Color.WHITE : muted);
        b.setBackground(selected ? new Color(32, 69, 111) : new Color(13, 21, 36));
        b.setBorder(new EmptyBorder(12, 12, 12, 8));
        b.setFocusPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        b.setAlignmentX(Component.LEFT_ALIGNMENT);
        b.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) { if (!selected) b.setForeground(white); }
            public void mouseExited(MouseEvent e) { if (!selected) b.setForeground(muted); }
        });
        return b;
    }

    private JLabel sectionTitle(String text) {
        JLabel label = new JLabel(text);
        label.setFont(font(15, Font.BOLD));
        label.setForeground(white);
        return label;
    }

    private JLabel mutedLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(font(11, Font.PLAIN));
        label.setForeground(muted);
        return label;
    }

    private JPanel actionTile(String title, String subtitle, String symbol, Runnable action) {
        JPanel tile = new JPanel(new BorderLayout(12, 0));
        tile.setOpaque(false);
        JLabel icon = new JLabel(symbol, SwingConstants.CENTER);
        icon.setFont(font(20, Font.BOLD));
        icon.setForeground(teal);
        icon.setPreferredSize(new Dimension(42, 42));
        icon.setOpaque(true);
        icon.setBackground(new Color(27, 63, 73));
        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        JLabel name = new JLabel(title);
        name.setFont(font(12, Font.BOLD));
        name.setForeground(white);
        JLabel desc = mutedLabel(subtitle);
        text.add(name);
        text.add(Box.createVerticalStrut(5));
        text.add(desc);
        JButton open = quietButton("Open  →");
        open.setFont(font(10, Font.BOLD));
        open.setBorder(new EmptyBorder(8, 10, 8, 10));
        open.addActionListener(e -> action.run());
        tile.add(icon, BorderLayout.WEST);
        tile.add(text, BorderLayout.CENTER);
        tile.add(open, BorderLayout.EAST);
        tile.setBorder(new EmptyBorder(8, 0, 8, 0));
        tile.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        tile.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) { tile.setBackground(surfaceLight); tile.setOpaque(true); tile.repaint(); }
            public void mouseExited(MouseEvent e) { tile.setOpaque(false); tile.repaint(); }
            public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 1) action.run(); }
        });
        return tile;
    }

    private JScrollPane recentTable() {
        try {
            List<BankService.Transaction> rows = service.history(current.number());
            DefaultTableModel model = new DefaultTableModel(new String[]{"TYPE", "AMOUNT", "DATE"}, 0) {
                public boolean isCellEditable(int r, int c) { return false; }
            };
            int limit = Math.min(6, rows.size());
            for (int i = 0; i < limit; i++) {
                BankService.Transaction t = rows.get(i);
                model.addRow(new Object[]{t.type(), money.format(t.amount()), t.date()});
            }
            JTable table = styledTable(model);
            table.getColumnModel().getColumn(0).setPreferredWidth(80);
            table.getColumnModel().getColumn(1).setPreferredWidth(105);
            table.getColumnModel().getColumn(2).setPreferredWidth(125);
            return tableScroll(table, 230);
        } catch (Exception ex) {
            error(ex);
            return new JScrollPane(new JLabel("Activity is temporarily unavailable."));
        }
    }

    private JTable styledTable(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setFont(font(11, Font.PLAIN));
        table.setForeground(white);
        table.setBackground(surface);
        table.setSelectionBackground(new Color(35, 67, 103));
        table.setSelectionForeground(Color.WHITE);
        table.setGridColor(new Color(37, 51, 72));
        table.setRowHeight(34);
        table.setShowVerticalLines(false);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setFont(font(9, Font.BOLD));
        table.getTableHeader().setForeground(muted);
        table.getTableHeader().setBackground(surfaceLight);
        table.getTableHeader().setBorder(new EmptyBorder(8, 5, 8, 5));
        table.setIntercellSpacing(new Dimension(0, 1));
        DefaultTableCellRenderer renderer = new DefaultTableCellRenderer();
        renderer.setBackground(surface);
        renderer.setForeground(white);
        renderer.setBorder(new EmptyBorder(0, 7, 0, 7));
        for (int i = 0; i < table.getColumnCount(); i++) table.getColumnModel().getColumn(i).setCellRenderer(renderer);
        return table;
    }

    private JScrollPane tableScroll(JTable table, int height) {
        JScrollPane scroll = new JScrollPane(table);
        scroll.setPreferredSize(new Dimension(400, height));
        scroll.getViewport().setBackground(surface);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(38, 53, 75)));
        return scroll;
    }

    private void amountAction(boolean deposit) {
        JTextField amountField = field(16);
        JPanel form = new JPanel();
        form.setBackground(surface);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        JLabel prompt = new JLabel(deposit ? "Enter the amount to deposit (INR)" : "Enter the amount to withdraw (INR)");
        prompt.setFont(font(12, Font.PLAIN));
        prompt.setForeground(white);
        form.add(prompt);
        form.add(Box.createVerticalStrut(12));
        form.add(amountField);
        int result = JOptionPane.showConfirmDialog(this, form, deposit ? "Deposit funds" : "Withdraw funds",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) return;
        try {
            double amount = Double.parseDouble(amountField.getText().trim());
            if (deposit) service.deposit(current.number(), amount);
            else service.withdraw(current.number(), amount);
            JOptionPane.showMessageDialog(this,
                    (deposit ? "Deposit" : "Withdrawal") + " completed successfully.\nUpdated balance: "
                            + money.format(service.balance(current.number())),
                    "Transaction complete", JOptionPane.INFORMATION_MESSAGE);
            showDashboard();
        } catch (Exception ex) { error(ex); }
    }

    private void showBalance() {
        try {
            JOptionPane.showMessageDialog(this, "Available balance: " + money.format(service.balance(current.number())),
                    "Account balance", JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) { error(ex); }
    }

    private void showHistory() {
        try {
            List<BankService.Transaction> rows = service.history(current.number());
            DefaultTableModel model = new DefaultTableModel(new String[]{"DATE", "TYPE", "AMOUNT", "DESCRIPTION"}, 0) {
                public boolean isCellEditable(int r, int c) { return false; }
            };
            for (BankService.Transaction t : rows)
                model.addRow(new Object[]{t.date(), t.type(), money.format(t.amount()), t.note()});
            JTable table = styledTable(model);
            table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
            JScrollPane scroll = tableScroll(table, 420);
            scroll.setPreferredSize(new Dimension(850, 430));
            JPanel wrapper = new JPanel(new BorderLayout(0, 12));
            wrapper.setBackground(background);
            JLabel subtitle = mutedLabel("A complete record of deposits and withdrawals.");
            wrapper.add(subtitle, BorderLayout.NORTH);
            wrapper.add(scroll, BorderLayout.CENTER);
            JOptionPane.showMessageDialog(this, wrapper, "Transaction history", JOptionPane.PLAIN_MESSAGE);
        } catch (Exception ex) { error(ex); }
    }

    private void error(Exception ex) {
        String msg = ex.getMessage() == null ? "An unexpected error occurred." : ex.getMessage();
        if (ex instanceof NumberFormatException) msg = "Enter a valid numeric amount.";
        message(msg, JOptionPane.ERROR_MESSAGE);
    }

    private void message(String msg, int type) {
        JOptionPane.showMessageDialog(this, msg, "Northstar Bank", type);
    }

    private static class RoundedPanel extends JPanel {
        private final Color fill;
        private final int radius;
        RoundedPanel(Color fill, int radius) {
            this.fill = fill;
            this.radius = radius;
            setOpaque(false);
        }
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(fill);
            g.fillRoundRect(0, 0, getWidth(), getHeight(), radius, radius);
            g.dispose();
            super.paintComponent(graphics);
        }
    }
}
