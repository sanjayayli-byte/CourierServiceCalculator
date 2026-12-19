import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.RoundRectangle2D;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Courier Service Calculator
 * Calculates courier charges from package weight, destination, service type and extras.
 */
public class CourierServiceCalculator extends JFrame {

    // ---------- Theme ----------
    private static final Color PRIMARY = new Color(0x4F46E5);
    private static final Color PRIMARY_DARK = new Color(0x3730A3);
    private static final Color ACCENT = new Color(0x06B6D4);
    private static final Color BG = new Color(0xF3F4F8);
    private static final Color CARD = Color.WHITE;
    private static final Color TEXT = new Color(0x1F2937);
    private static final Color MUTED = new Color(0x6B7280);
    private static final Color BORDER = new Color(0xE5E7EB);
    private static final Color SUCCESS = new Color(0x059669);
    private static final Color DANGER = new Color(0xDC2626);
    private static final String RS = "\u20B9";

    private static final Font F_TITLE = new Font("Segoe UI", Font.BOLD, 26);
    private static final Font F_SUB = new Font("Segoe UI", Font.PLAIN, 13);
    private static final Font F_H = new Font("Segoe UI", Font.BOLD, 15);
    private static final Font F_LABEL = new Font("Segoe UI", Font.BOLD, 12);
    private static final Font F_BODY = new Font("Segoe UI", Font.PLAIN, 13);

    // ---------- Pricing data ----------
    private static class Destination {
        final String name; final double base, perKg, maxKg; final int minDays, maxDays;
        Destination(String n, double b, double p, double m, int d1, int d2) {
            name = n; base = b; perKg = p; maxKg = m; minDays = d1; maxDays = d2;
        }
        @Override public String toString() { return name; }
    }

    private static final Destination[] DESTINATIONS = {
        new Destination("Local - Same City",                 40,  12, 100, 1, 1),
        new Destination("Within State",                      70,  20, 100, 1, 3),
        new Destination("Metro Cities (Delhi, Mumbai, ...)", 110, 32, 100, 2, 4),
        new Destination("Rest of India",                     140, 40, 100, 3, 6),
        new Destination("North-East / J&K / Islands",        220, 65, 60,  5, 9),
        new Destination("International - Asia",              900, 450, 30, 4, 7),
        new Destination("International - Rest of World",     1800, 800, 30, 6, 12),
    };

    private enum Service {
        STANDARD("Standard", 1.0, 0), EXPRESS("Express", 1.5, -1), OVERNIGHT("Overnight", 2.2, -2);
        final String label; final double factor; final int dayShift;
        Service(String l, double f, int d) { label = l; factor = f; dayShift = d; }
    }

    private static final double FRAGILE_FEE = 50;
    private static final double INSURANCE_RATE = 0.02;
    private static final double FUEL_RATE = 0.05;
    private static final double GST_RATE = 0.18;

    // ---------- UI components ----------
    private JTextField senderField, receiverField;
    private JSpinner weightSpinner;
    private JSlider weightSlider;
    private JComboBox<Destination> destCombo;
    private JRadioButton[] serviceButtons = new JRadioButton[Service.values().length];
    private JCheckBox fragileBox, insuranceBox;
    private JSpinner valueSpinner;
    private JLabel valueLabel;
    private JLabel totalLabel, etaLabel, statusLabel;
    private JPanel breakdownPanel;
    private DefaultTableModel historyModel;
    private boolean syncing = false;
    private Timer countTimer;
    private final DecimalFormat money = new DecimalFormat("#,##0.00");

    public CourierServiceCalculator() {
        super("Courier Service Calculator");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        getContentPane().setBackground(BG);
        setLayout(new BorderLayout());

        add(buildHeader(), BorderLayout.NORTH);

        JPanel body = new JPanel(new GridBagLayout());
        body.setBackground(BG);
        body.setBorder(new EmptyBorder(18, 20, 14, 20));
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.BOTH; c.weighty = 1; c.insets = new Insets(0, 0, 0, 9);
        c.gridx = 0; c.weightx = 0.52;
        body.add(buildFormCard(), c);
        c.gridx = 1; c.weightx = 0.48; c.insets = new Insets(0, 9, 0, 0);
        body.add(buildResultColumn(), c);
        add(body, BorderLayout.CENTER);

        statusLabel = new JLabel("  Enter package details and press Calculate.");
        statusLabel.setFont(F_SUB);
        statusLabel.setForeground(MUTED);
        statusLabel.setBorder(new EmptyBorder(6, 16, 8, 16));
        add(statusLabel, BorderLayout.SOUTH);

        wireEvents();
        updateInsuranceState();

        setMinimumSize(new Dimension(980, 700));
        setSize(1040, 760);
        setLocationRelativeTo(null);
    }

    // ---------- Header ----------
    private JComponent buildHeader() {
        JPanel h = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setPaint(new GradientPaint(0, 0, PRIMARY_DARK, getWidth(), getHeight(), ACCENT));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.setColor(new Color(255, 255, 255, 25));
                g2.fillOval(getWidth() - 160, -70, 220, 220);
                g2.fillOval(getWidth() - 300, 30, 120, 120);
                g2.dispose();
            }
        };
        h.setBorder(new EmptyBorder(20, 28, 20, 28));
        JLabel title = new JLabel("\uD83D\uDCE6  Courier Service Calculator");
        title.setFont(F_TITLE); title.setForeground(Color.WHITE);
        JLabel sub = new JLabel("Instant delivery quotes by weight, destination and service level");
        sub.setFont(F_SUB); sub.setForeground(new Color(255, 255, 255, 215));
        JPanel t = new JPanel(); t.setOpaque(false);
        t.setLayout(new BoxLayout(t, BoxLayout.Y_AXIS));
        t.add(title); t.add(Box.createVerticalStrut(4)); t.add(sub);
        h.add(t, BorderLayout.WEST);
        return h;
    }

    // ---------- Form ----------
    private JComponent buildFormCard() {
        RoundedPanel card = new RoundedPanel(18, CARD);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(new EmptyBorder(18, 20, 18, 20));

        card.add(sectionTitle("Shipment Details"));
        card.add(Box.createVerticalStrut(10));

        senderField = styledField("e.g. Rahul Sharma");
        receiverField = styledField("e.g. Priya Nair");
        JPanel names = new JPanel(new GridLayout(1, 2, 12, 0)); names.setOpaque(false);
        names.add(labeled("Sender name", senderField));
        names.add(labeled("Receiver name", receiverField));
        names.setAlignmentX(LEFT_ALIGNMENT);
        names.setMaximumSize(new Dimension(Integer.MAX_VALUE, 62));
        card.add(names);
        card.add(Box.createVerticalStrut(12));

        // weight
        weightSpinner = new JSpinner(new SpinnerNumberModel(1.0, 0.1, 100.0, 0.5));
        ((JSpinner.NumberEditor) weightSpinner.getEditor()).getFormat().setMaximumFractionDigits(2);
        weightSpinner.setFont(F_BODY);
        weightSpinner.setBorder(new LineBorder(BORDER, 1, true));
        weightSlider = new JSlider(1, 200, 2); // units of 0.5 kg
        weightSlider.setOpaque(false);
        JPanel wRow = new JPanel(new BorderLayout(12, 0)); wRow.setOpaque(false);
        weightSpinner.setPreferredSize(new Dimension(95, 32));
        wRow.add(weightSlider, BorderLayout.CENTER);
        wRow.add(weightSpinner, BorderLayout.EAST);
        card.add(labeled("Package weight (kg)", wRow));
        card.add(Box.createVerticalStrut(12));

        // destination
        destCombo = new JComboBox<>(DESTINATIONS);
        destCombo.setFont(F_BODY);
        destCombo.setBackground(Color.WHITE);
        destCombo.setPreferredSize(new Dimension(100, 34));
        card.add(labeled("Delivery destination", destCombo));
        card.add(Box.createVerticalStrut(14));

        // service type
        JLabel sl = new JLabel("SERVICE TYPE"); sl.setFont(F_LABEL); sl.setForeground(MUTED);
        sl.setAlignmentX(LEFT_ALIGNMENT);
        card.add(sl);
        card.add(Box.createVerticalStrut(6));
        JPanel sp = new JPanel(new GridLayout(1, 3, 10, 0)); sp.setOpaque(false);
        ButtonGroup bg = new ButtonGroup();
        String[] sub = {"Normal speed", "Faster, priority", "Next-day priority"};
        for (Service s : Service.values()) {
            JRadioButton rb = new JRadioButton("<html><b>" + s.label + "</b><br><span style='color:#6B7280;font-size:10px'>"
                    + sub[s.ordinal()] + "</span></html>");
            rb.setFont(F_BODY); rb.setOpaque(false); rb.setFocusPainted(false);
            rb.setBorder(new CompoundBorder(new LineBorder(BORDER, 1, true), new EmptyBorder(6, 8, 6, 8)));
            rb.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            serviceButtons[s.ordinal()] = rb;
            bg.add(rb); sp.add(rb);
        }
        serviceButtons[0].setSelected(true);
        sp.setAlignmentX(LEFT_ALIGNMENT);
        card.add(sp);
        card.add(Box.createVerticalStrut(14));

        // extras
        JLabel el = new JLabel("EXTRAS"); el.setFont(F_LABEL); el.setForeground(MUTED);
        el.setAlignmentX(LEFT_ALIGNMENT);
        card.add(el);
        card.add(Box.createVerticalStrut(4));
        fragileBox = checkbox("Fragile handling (+" + RS + (int) FRAGILE_FEE + ")");
        insuranceBox = checkbox("Insurance (2% of declared value)");
        JPanel ex = new JPanel(new GridLayout(1, 2, 10, 0)); ex.setOpaque(false);
        ex.add(fragileBox); ex.add(insuranceBox);
        ex.setAlignmentX(LEFT_ALIGNMENT);
        card.add(ex);
        card.add(Box.createVerticalStrut(8));

        valueSpinner = new JSpinner(new SpinnerNumberModel(1000.0, 100.0, 1000000.0, 500.0));
        valueSpinner.setFont(F_BODY);
        valueSpinner.setBorder(new LineBorder(BORDER, 1, true));
        valueSpinner.setPreferredSize(new Dimension(100, 32));
        JPanel vp = labeled("Declared value (" + RS + ")", valueSpinner);
        valueLabel = (JLabel) vp.getComponent(0);
        card.add(vp);

        card.add(Box.createVerticalGlue());
        card.add(Box.createVerticalStrut(16));

        JButton calc = gradientButton("Calculate Charges");
        JButton reset = outlineButton("Reset");
        calc.addActionListener(e -> calculate());
        reset.addActionListener(e -> resetForm());
        getRootPane().setDefaultButton(calc);
        JPanel btns = new JPanel(new BorderLayout(10, 0)); btns.setOpaque(false);
        btns.add(calc, BorderLayout.CENTER);
        btns.add(reset, BorderLayout.EAST);
        btns.setAlignmentX(LEFT_ALIGNMENT);
        btns.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        card.add(btns);
        return card;
    }

    // ---------- Result + history ----------
    private JComponent buildResultColumn() {
        JPanel col = new JPanel(new GridBagLayout()); col.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.BOTH; c.gridx = 0; c.weightx = 1;

        // quote card
        RoundedPanel quote = new RoundedPanel(18, CARD);
        quote.setLayout(new BorderLayout(0, 8));
        quote.setBorder(new EmptyBorder(18, 20, 16, 20));
        quote.add(sectionTitle("Your Quote"), BorderLayout.NORTH);

        JPanel mid = new JPanel(); mid.setOpaque(false);
        mid.setLayout(new BoxLayout(mid, BoxLayout.Y_AXIS));
        totalLabel = new JLabel(RS + " 0.00");
        totalLabel.setFont(new Font("Segoe UI", Font.BOLD, 38));
        totalLabel.setForeground(PRIMARY);
        totalLabel.setAlignmentX(LEFT_ALIGNMENT);
        etaLabel = new JLabel("Estimated delivery: -");
        etaLabel.setFont(F_BODY); etaLabel.setForeground(MUTED);
        etaLabel.setAlignmentX(LEFT_ALIGNMENT);
        breakdownPanel = new JPanel(); breakdownPanel.setOpaque(false);
        breakdownPanel.setLayout(new BoxLayout(breakdownPanel, BoxLayout.Y_AXIS));
        breakdownPanel.setAlignmentX(LEFT_ALIGNMENT);
        mid.add(totalLabel); mid.add(etaLabel);
        mid.add(Box.createVerticalStrut(10));
        mid.add(breakdownPanel);
        quote.add(mid, BorderLayout.CENTER);
        showPlaceholder();

        c.gridy = 0; c.weighty = 0.58; c.insets = new Insets(0, 0, 9, 0);
        col.add(quote, c);

        // history card
        RoundedPanel hist = new RoundedPanel(18, CARD);
        hist.setLayout(new BorderLayout(0, 8));
        hist.setBorder(new EmptyBorder(14, 16, 14, 16));
        JPanel top = new JPanel(new BorderLayout()); top.setOpaque(false);
        top.add(sectionTitle("Recent Quotes"), BorderLayout.WEST);
        JButton clear = new JButton("Clear");
        clear.setFont(F_SUB); clear.setForeground(PRIMARY);
        clear.setBorderPainted(false); clear.setContentAreaFilled(false); clear.setFocusPainted(false);
        clear.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        clear.addActionListener(e -> historyModel.setRowCount(0));
        top.add(clear, BorderLayout.EAST);
        hist.add(top, BorderLayout.NORTH);

        historyModel = new DefaultTableModel(new String[]{"Time", "Destination", "Kg", "Service", "Total"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable table = new JTable(historyModel);
        table.setFont(F_SUB); table.setRowHeight(26);
        table.setShowVerticalLines(false);
        table.setGridColor(BORDER);
        table.setSelectionBackground(new Color(0xE0E7FF));
        table.setSelectionForeground(TEXT);
        JTableHeader th = table.getTableHeader();
        th.setFont(F_LABEL); th.setBackground(new Color(0xF9FAFB)); th.setForeground(MUTED);
        th.setReorderingAllowed(false);
        table.getColumnModel().getColumn(1).setPreferredWidth(150);
        table.getColumnModel().getColumn(2).setPreferredWidth(40);
        DefaultTableCellRenderer right = new DefaultTableCellRenderer();
        right.setHorizontalAlignment(SwingConstants.RIGHT);
        table.getColumnModel().getColumn(4).setCellRenderer(right);
        JScrollPane sc = new JScrollPane(table);
        sc.setBorder(new LineBorder(BORDER));
        sc.getViewport().setBackground(Color.WHITE);
        hist.add(sc, BorderLayout.CENTER);

        c.gridy = 1; c.weighty = 0.42; c.insets = new Insets(0, 0, 0, 0);
        col.add(hist, c);
        return col;
    }

    // ---------- Events ----------
    private void wireEvents() {
        weightSlider.addChangeListener(e -> {
            if (syncing) return;
            syncing = true;
            weightSpinner.setValue(weightSlider.getValue() * 0.5);
            syncing = false;
        });
        weightSpinner.addChangeListener(e -> {
            if (syncing) return;
            syncing = true;
            double w = ((Number) weightSpinner.getValue()).doubleValue();
            weightSlider.setValue((int) Math.max(1, Math.round(w / 0.5)));
            syncing = false;
        });
        insuranceBox.addActionListener(e -> updateInsuranceState());
    }

    private void updateInsuranceState() {
        boolean on = insuranceBox.isSelected();
        valueSpinner.setEnabled(on);
        valueLabel.setForeground(on ? MUTED : new Color(0xB0B4BC));
    }

    // ---------- Calculation ----------
    private void calculate() {
        double weight = ((Number) weightSpinner.getValue()).doubleValue();
        Destination d = (Destination) destCombo.getSelectedItem();
        Service svc = Service.STANDARD;
        for (Service s : Service.values()) if (serviceButtons[s.ordinal()].isSelected()) svc = s;

        if (d != null && weight > d.maxKg) {
            setStatus("Weight exceeds the " + (int) d.maxKg + " kg limit for \"" + d.name + "\".", DANGER);
            Toolkit.getDefaultToolkit().beep();
            JOptionPane.showMessageDialog(this,
                    "Maximum allowed weight for this destination is " + (int) d.maxKg + " kg.\n"
                            + "Please reduce the weight or split the shipment.",
                    "Weight limit exceeded", JOptionPane.WARNING_MESSAGE);
            return;
        }

        double chargeableKg = Math.ceil(weight * 2) / 2.0;   // rounded up to nearest 0.5 kg
        double baseCharge = d.base;
        double weightCharge = chargeableKg * d.perKg;
        double subtotal = baseCharge + weightCharge;
        double serviceExtra = subtotal * (svc.factor - 1.0);
        double fragile = fragileBox.isSelected() ? FRAGILE_FEE : 0;
        double insurance = insuranceBox.isSelected()
                ? ((Number) valueSpinner.getValue()).doubleValue() * INSURANCE_RATE : 0;
        double fuel = (subtotal + serviceExtra) * FUEL_RATE;
        double taxable = subtotal + serviceExtra + fragile + insurance + fuel;
        double gst = taxable * GST_RATE;
        double total = taxable + gst;

        int min = Math.max(1, d.minDays + svc.dayShift);
        int max = Math.max(min, d.maxDays + svc.dayShift);
        String eta = (min == max ? min + " day" + (min > 1 ? "s" : "") : min + " - " + max + " days");

        breakdownPanel.removeAll();
        addRow("Base charge (" + d.name.split(" \\(")[0] + ")", baseCharge, false);
        addRow("Weight charge (" + chargeableKg + " kg x " + RS + (int) d.perKg + ")", weightCharge, false);
        if (serviceExtra > 0) addRow(svc.label + " service surcharge", serviceExtra, false);
        if (fragile > 0) addRow("Fragile handling", fragile, false);
        if (insurance > 0) addRow("Insurance", insurance, false);
        addRow("Fuel surcharge (5%)", fuel, false);
        addRow("GST (18%)", gst, false);
        breakdownPanel.add(Box.createVerticalStrut(4));
        addRow("Total payable", total, true);
        breakdownPanel.revalidate(); breakdownPanel.repaint();

        etaLabel.setText("\u23F1  Estimated delivery: " + eta + "  |  " + svc.label);
        animateTotal(total);

        String who = senderField.getText().trim().isEmpty() ? "" : " for " + senderField.getText().trim();
        setStatus("Quote calculated" + who + " - " + d.name + ", " + chargeableKg + " kg.", SUCCESS);
        historyModel.insertRow(0, new Object[]{
                new SimpleDateFormat("HH:mm:ss").format(new Date()),
                d.name.split(" \\(")[0], chargeableKg, svc.label, RS + " " + money.format(total)});
    }

    private void animateTotal(final double target) {
        if (countTimer != null && countTimer.isRunning()) countTimer.stop();
        final int steps = 25; final int[] i = {0};
        countTimer = new Timer(16, null);
        countTimer.addActionListener(e -> {
            i[0]++;
            double t = i[0] / (double) steps;
            double eased = 1 - Math.pow(1 - t, 3);
            totalLabel.setText(RS + " " + money.format(target * eased));
            if (i[0] >= steps) { totalLabel.setText(RS + " " + money.format(target)); countTimer.stop(); }
        });
        countTimer.start();
    }

    private void addRow(String label, double amount, boolean bold) {
        JPanel row = new JPanel(new BorderLayout()); row.setOpaque(false);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, bold ? 34 : 26));
        row.setAlignmentX(LEFT_ALIGNMENT);
        JLabel l = new JLabel(label), r = new JLabel(RS + " " + money.format(amount));
        Font f = bold ? F_H : F_BODY;
        l.setFont(f); r.setFont(f);
        l.setForeground(bold ? TEXT : MUTED); r.setForeground(bold ? PRIMARY : TEXT);
        if (bold) row.setBorder(new MatteBorder(1, 0, 0, 0, BORDER));
        row.add(l, BorderLayout.WEST); row.add(r, BorderLayout.EAST);
        breakdownPanel.add(row);
    }

    private void showPlaceholder() {
        breakdownPanel.removeAll();
        JLabel p = new JLabel("<html><div style='color:#9CA3AF'>Your itemised price breakdown will appear here.</div></html>");
        p.setFont(F_BODY);
        breakdownPanel.add(p);
    }

    private void resetForm() {
        senderField.setText(""); receiverField.setText("");
        weightSpinner.setValue(1.0);
        destCombo.setSelectedIndex(0);
        serviceButtons[0].setSelected(true);
        fragileBox.setSelected(false); insuranceBox.setSelected(false);
        valueSpinner.setValue(1000.0);
        updateInsuranceState();
        if (countTimer != null) countTimer.stop();
        totalLabel.setText(RS + " 0.00");
        etaLabel.setText("Estimated delivery: -");
        showPlaceholder();
        breakdownPanel.revalidate(); breakdownPanel.repaint();
        setStatus("Form reset.", MUTED);
    }

    private void setStatus(String msg, Color color) {
        statusLabel.setText("  " + msg);
        statusLabel.setForeground(color);
    }

    // ---------- UI helpers ----------
    private JLabel sectionTitle(String s) {
        JLabel l = new JLabel(s); l.setFont(F_H); l.setForeground(TEXT);
        l.setAlignmentX(LEFT_ALIGNMENT);
        return l;
    }

    private JPanel labeled(String label, JComponent comp) {
        JPanel p = new JPanel(new BorderLayout(0, 4)); p.setOpaque(false);
        JLabel l = new JLabel(label.toUpperCase()); l.setFont(F_LABEL); l.setForeground(MUTED);
        p.add(l, BorderLayout.NORTH); p.add(comp, BorderLayout.CENTER);
        p.setAlignmentX(LEFT_ALIGNMENT);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, p.getPreferredSize().height + 6));
        return p;
    }

    private JTextField styledField(String placeholder) {
        JTextField f = new JTextField() {
            @Override protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                if (getText().isEmpty() && !isFocusOwner()) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                    g2.setColor(new Color(0xA0A6B0)); g2.setFont(getFont());
                    g2.drawString(placeholder, getInsets().left, (getHeight() + g2.getFontMetrics().getAscent()
                            - g2.getFontMetrics().getDescent()) / 2);
                    g2.dispose();
                }
            }
        };
        f.setFont(F_BODY);
        f.setPreferredSize(new Dimension(100, 34));
        final Border normal = new CompoundBorder(new LineBorder(BORDER, 1, true), new EmptyBorder(2, 8, 2, 8));
        final Border focus = new CompoundBorder(new LineBorder(PRIMARY, 2, true), new EmptyBorder(1, 7, 1, 7));
        f.setBorder(normal);
        f.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { f.setBorder(focus); f.repaint(); }
            @Override public void focusLost(FocusEvent e) { f.setBorder(normal); f.repaint(); }
        });
        return f;
    }

    private JCheckBox checkbox(String text) {
        JCheckBox cb = new JCheckBox(text);
        cb.setFont(F_BODY); cb.setOpaque(false); cb.setFocusPainted(false);
        cb.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return cb;
    }

    private JButton gradientButton(String text) {
        JButton b = new JButton(text) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Color a = getModel().isPressed() ? PRIMARY_DARK : PRIMARY;
                Color z = getModel().isRollover() ? ACCENT : new Color(0x6366F1);
                g2.setPaint(new GradientPaint(0, 0, a, getWidth(), 0, z));
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 14, 14));
                g2.dispose();
                super.paintComponent(g);
            }
        };
        b.setFont(new Font("Segoe UI", Font.BOLD, 15)); b.setForeground(Color.WHITE);
        b.setContentAreaFilled(false); b.setBorderPainted(false); b.setFocusPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setPreferredSize(new Dimension(100, 44));
        return b;
    }

    private JButton outlineButton(String text) {
        JButton b = new JButton(text) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getModel().isRollover() ? new Color(0xEEF2FF) : Color.WHITE);
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, 14, 14));
                g2.setColor(PRIMARY); g2.setStroke(new BasicStroke(1.5f));
                g2.draw(new RoundRectangle2D.Float(1, 1, getWidth() - 3, getHeight() - 3, 14, 14));
                g2.dispose();
                super.paintComponent(g);
            }
        };
        b.setFont(new Font("Segoe UI", Font.BOLD, 14)); b.setForeground(PRIMARY);
        b.setContentAreaFilled(false); b.setBorderPainted(false); b.setFocusPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setPreferredSize(new Dimension(100, 44));
        return b;
    }

    /** Rounded white card with a soft shadow. */
    private static class RoundedPanel extends JPanel {
        private final int arc; private final Color fill;
        RoundedPanel(int arc, Color fill) { this.arc = arc; this.fill = fill; setOpaque(false); }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(0, 0, 0, 14));
            g2.fill(new RoundRectangle2D.Float(2, 4, getWidth() - 4, getHeight() - 4, arc, arc));
            g2.setColor(fill);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 3, getHeight() - 4, arc, arc));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    // ---------- main ----------
    public static void main(String[] args) {
        try {
            for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels())
                if ("Nimbus".equals(info.getName())) { UIManager.setLookAndFeel(info.getClassName()); break; }
            UIManager.put("control", Color.WHITE);
            UIManager.put("nimbusBase", PRIMARY);
            UIManager.put("nimbusFocus", PRIMARY);
            UIManager.put("nimbusSelectionBackground", PRIMARY);
        } catch (Exception ignored) { }
        SwingUtilities.invokeLater(() -> new CourierServiceCalculator().setVisible(true));
    }
}
