package src.main.java.com.smartgrid.ui;

import src.main.java.com.smartgrid.exception.GridOverloadException;
import src.main.java.com.smartgrid.exception.InvalidTelemetryException;
import src.main.java.com.smartgrid.model.*;
import src.main.java.com.smartgrid.pattern.*;
import src.main.java.com.smartgrid.service.SimulationController;
import src.main.java.com.smartgrid.util.DataSeeder;
import src.main.java.com.smartgrid.util.IdGenerator;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.text.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.*;
import java.util.List;
import javax.swing.Timer;

/**
 * Interactive Live Microgrid Map (Node-Graph Topology) Control Room.
 */
public class MicrogridGuiDashboard extends JFrame {
    private final SimulationController controller;

    // Color Palette
    private static final Color BG_DARK = new Color(9, 14, 26);
    private static final Color SURFACE = new Color(20, 29, 47);
    private static final Color SURFACE_ALT = new Color(14, 21, 36);
    private static final Color BORDER_COLOR = new Color(48, 64, 90);
    private static final Color ACCENT_CYAN = new Color(56, 189, 248);
    private static final Color ACCENT_GREEN = new Color(34, 197, 94);
    private static final Color ACCENT_AMBER = new Color(245, 158, 11);
    private static final Color ACCENT_RED = new Color(239, 68, 68);
    private static final Color ACCENT_INDIGO = new Color(99, 102, 241);
    private static final Color TEXT_PRIMARY = new Color(248, 250, 252);
    private static final Color TEXT_MUTED = new Color(148, 163, 184);

    // Header KPI Pills
    private PillLabel freqPill, supplyPill, demandPill, pricePill;
    private PillLabel scenarioPill, solarPill, timePill;
    private boolean wasCriticalStress = false;

    // Center Topology Map
    private TopologyMapPanel mapPanel;
    private String selectedNodeId = null;

    // Right Side Drawer: Inspector + Tabbed Details
    private JPanel inspectorContentPanel;
    private JLabel inspectorTitleLabel, inspectorSubLabel;
    private JTextPane buyBookPane, sellBookPane;
    private PillLabel orderBookModePill;
    private JTextPane logPane;
    private StyledDocument logDoc;
    private final List<LogEntry> allLogs = new ArrayList<>();
    private String currentLogFilter = "ALL";
    private PowerTrendChartPanel trendChartPanel;

    // Playback & Strategy
    private Timer autoPlayTimer;
    private Timer animationTimer;
    private ModernButton autoPlayBtn;
    private JComboBox<String> speedCombo;
    private JComboBox<String> strategyCombo;

    private List<TradeRecord> latestTrades = List.of();

    private record LogEntry(String text, Color color, String category) {}

    public MicrogridGuiDashboard(SimulationController controller) {
        this.controller = controller;
        initWindow();
        initTimers();
        buildLayout();
        registerKeyboardShortcuts();
        recordChartPoint();
        refreshDashboard();
    }

    private void initWindow() {
        setTitle("Smart Microgrid — Live Topology & P2P Energy Exchange");
        setIconImage(createEnergyBoltIcon());
        setSize(1320, 840);
        setMinimumSize(new Dimension(1140, 740));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        getContentPane().setBackground(BG_DARK);
        setLayout(new BorderLayout(12, 12));
    }

    private Image createEnergyBoltIcon() {
        int size = 64;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = img.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(BG_DARK);
        g2.fillRoundRect(2, 2, size - 4, size - 4, 16, 16);
        g2.setColor(ACCENT_CYAN);
        g2.setStroke(new BasicStroke(2.5f));
        g2.drawRoundRect(2, 2, size - 4, size - 4, 16, 16);

        Path2D bolt = new Path2D.Float();
        bolt.moveTo(36, 10);
        bolt.lineTo(17, 35);
        bolt.lineTo(31, 35);
        bolt.lineTo(27, 54);
        bolt.lineTo(47, 29);
        bolt.lineTo(33, 29);
        bolt.closePath();
        g2.setPaint(new GradientPaint(18, 10, ACCENT_CYAN, 46, 54, ACCENT_GREEN));
        g2.fill(bolt);
        g2.dispose();
        return img;
    }

    private void initTimers() {
        autoPlayTimer = new Timer(1500, e -> handleStepHour());
        animationTimer = new Timer(33, e -> {
            if (mapPanel != null) mapPanel.advanceAnimation();
        });
        animationTimer.start();
    }

    private void registerKeyboardShortcuts() {
        JRootPane root = getRootPane();
        InputMap im = root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap am = root.getActionMap();

        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), "toggleAutoPlay");
        am.put("toggleAutoPlay", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner() instanceof JTextField) return;
                toggleAutoPlay();
            }
        });

        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_S, 0), "stepHour");
        am.put("stepHour", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner() instanceof JTextField) return;
                handleStepHour();
            }
        });
    }

    private void buildLayout() {
        ((JPanel) getContentPane()).setBorder(new EmptyBorder(12, 14, 12, 14));

        add(buildTopBar(), BorderLayout.NORTH);

        // Center: Live Topology Map (left/center) + Right Inspector & Market Drawer
        JPanel centerContainer = new JPanel(new BorderLayout(12, 0));
        centerContainer.setOpaque(false);

        mapPanel = new TopologyMapPanel();
        centerContainer.add(buildMapWrapper(), BorderLayout.CENTER);
        centerContainer.add(buildRightDrawer(), BorderLayout.EAST);

        add(centerContainer, BorderLayout.CENTER);
        add(buildControlBar(), BorderLayout.SOUTH);
    }

    private JPanel buildTopBar() {
        RoundedPanel header = new RoundedPanel(SURFACE, BORDER_COLOR, 12);
        header.setLayout(new BorderLayout(12, 0));
        header.setBorder(new EmptyBorder(10, 16, 10, 16));

        // Left: Brand + Inline Live KPIs
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        left.setOpaque(false);

        JLabel title = new JLabel("⚡ Smart Microgrid");
        title.setFont(new Font("SansSerif", Font.BOLD, 15));
        title.setForeground(TEXT_PRIMARY);
        left.add(title);

        freqPill = new PillLabel("50.00 Hz · NORMAL", ACCENT_GREEN);
        supplyPill = new PillLabel("Supply 0.0 kW", ACCENT_CYAN);
        demandPill = new PillLabel("Demand 0.0 kW", ACCENT_AMBER);
        pricePill = new PillLabel("$0.15/kWh", TEXT_PRIMARY);

        left.add(freqPill);
        left.add(supplyPill);
        left.add(demandPill);
        left.add(pricePill);

        // Right: Clock, Solar, Strategy, Export, Reset
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);

        scenarioPill = new PillLabel("", ACCENT_RED);
        scenarioPill.setVisible(false);
        solarPill = new PillLabel("☀ 62%", ACCENT_AMBER);
        timePill = new PillLabel("🕒 Day 1 · 08:00", ACCENT_CYAN);

        strategyCombo = createStyledCombo(new String[]{
                "Peak Surge",
                "Flat Tariff",
                "Green Subsidy"
        });
        strategyCombo.setToolTipText("Switch pricing strategy at runtime");
        strategyCombo.addActionListener(e -> {
            switch (strategyCombo.getSelectedIndex()) {
                case 0 -> controller.getMarketEngine().setPricingStrategy(new PeakSurgePricingStrategy());
                case 1 -> controller.getMarketEngine().setPricingStrategy(new FlatTariffStrategy());
                case 2 -> controller.getMarketEngine().setPricingStrategy(new GreenSubsidyStrategy());
            }
            appendLog("⚙ Switched pricing to " + controller.getMarketEngine().getPricingStrategy().getName(), ACCENT_CYAN, "INFO");
            refreshDashboard();
        });

        ModernButton exportBtn = new ModernButton("Export CSV", SURFACE_ALT, TEXT_PRIMARY, BORDER_COLOR);
        exportBtn.addActionListener(e -> exportCsvReport());

        ModernButton resetBtn = new ModernButton("Reset", SURFACE_ALT, TEXT_MUTED, BORDER_COLOR);
        resetBtn.addActionListener(e -> {
            if (autoPlayTimer.isRunning()) toggleAutoPlay();
            controller.resetNeighborhood(DataSeeder.createDefaultNeighborhood());
            latestTrades = List.of();
            selectedNodeId = null;
            scenarioPill.setVisible(false);
            wasCriticalStress = false;
            trendChartPanel.clearHistory();
            recordChartPoint();
            appendLog("🔄 Neighborhood reset to default seeded nodes.", TEXT_MUTED, "INFO");
            refreshDashboard();
        });

        right.add(scenarioPill);
        right.add(solarPill);
        right.add(timePill);
        right.add(strategyCombo);
        right.add(exportBtn);
        right.add(resetBtn);

        header.add(left, BorderLayout.WEST);
        header.add(right, BorderLayout.EAST);
        return header;
    }

    private JPanel buildMapWrapper() {
        RoundedPanel wrapper = new RoundedPanel(SURFACE, BORDER_COLOR, 12);
        wrapper.setLayout(new BorderLayout(0, 8));
        wrapper.setBorder(new EmptyBorder(12, 14, 12, 14));

        JPanel mapHeader = new JPanel(new BorderLayout());
        mapHeader.setOpaque(false);

        JPanel titleStack = new JPanel();
        titleStack.setLayout(new BoxLayout(titleStack, BoxLayout.Y_AXIS));
        titleStack.setOpaque(false);
        JLabel title = new JLabel("Live Microgrid Topology");
        title.setFont(new Font("SansSerif", Font.BOLD, 14));
        title.setForeground(TEXT_PRIMARY);
        JLabel hint = new JLabel("Click any node to inspect or toggle appliances · Drag nodes to rearrange");
        hint.setFont(new Font("SansSerif", Font.PLAIN, 11));
        hint.setForeground(TEXT_MUTED);
        titleStack.add(title);
        titleStack.add(hint);

        JPanel mapActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        mapActions.setOpaque(false);
        ModernButton addNodeBtn = new ModernButton("+ Add Grid Node", ACCENT_INDIGO, TEXT_PRIMARY, null);
        addNodeBtn.setToolTipText("Connect a new node and queue its order in the PriorityQueue");
        addNodeBtn.addActionListener(e -> openAddNodeDialog());
        mapActions.add(addNodeBtn);

        mapHeader.add(titleStack, BorderLayout.WEST);
        mapHeader.add(mapActions, BorderLayout.EAST);

        wrapper.add(mapHeader, BorderLayout.NORTH);
        wrapper.add(mapPanel, BorderLayout.CENTER);
        return wrapper;
    }

    private JPanel buildRightDrawer() {
        JPanel drawer = new JPanel(new BorderLayout(0, 12));
        drawer.setOpaque(false);
        drawer.setPreferredSize(new Dimension(385, 600));

        // TOP: Selected Node Inspector Card
        RoundedPanel inspectorCard = new RoundedPanel(SURFACE, BORDER_COLOR, 12);
        inspectorCard.setLayout(new BorderLayout(0, 8));
        inspectorCard.setPreferredSize(new Dimension(385, 250));
        inspectorCard.setBorder(new EmptyBorder(12, 14, 12, 14));

        JPanel inspHeader = new JPanel(new BorderLayout());
        inspHeader.setOpaque(false);
        JPanel inspTitles = new JPanel();
        inspTitles.setLayout(new BoxLayout(inspTitles, BoxLayout.Y_AXIS));
        inspTitles.setOpaque(false);
        inspectorTitleLabel = new JLabel("Node Inspector");
        inspectorTitleLabel.setFont(new Font("SansSerif", Font.BOLD, 14));
        inspectorTitleLabel.setForeground(TEXT_PRIMARY);
        inspectorSubLabel = new JLabel("Click a node on the map to inspect");
        inspectorSubLabel.setFont(new Font("SansSerif", Font.PLAIN, 11));
        inspectorSubLabel.setForeground(TEXT_MUTED);
        inspTitles.add(inspectorTitleLabel);
        inspTitles.add(inspectorSubLabel);
        inspHeader.add(inspTitles, BorderLayout.WEST);
        inspectorCard.add(inspHeader, BorderLayout.NORTH);

        inspectorContentPanel = new JPanel(new BorderLayout(0, 8));
        inspectorContentPanel.setOpaque(false);
        inspectorCard.add(inspectorContentPanel, BorderLayout.CENTER);

        // BOTTOM: Tabbed Panel (Order Book | Live Activity | 24h Trend)
        RoundedPanel tabsCard = new RoundedPanel(SURFACE, BORDER_COLOR, 12);
        tabsCard.setLayout(new BorderLayout(0, 6));
        tabsCard.setBorder(new EmptyBorder(10, 12, 12, 12));

        JTabbedPane tabs = new JTabbedPane();
        tabs.setBackground(SURFACE);
        tabs.setForeground(TEXT_PRIMARY);
        tabs.setFont(new Font("SansSerif", Font.BOLD, 11));

        tabs.addTab("Order Book", buildOrderBookTab());
        tabs.addTab("Live Activity", buildActivityTab());
        trendChartPanel = new PowerTrendChartPanel();
        tabs.addTab("24h Trend", trendChartPanel);

        tabsCard.add(tabs, BorderLayout.CENTER);

        drawer.add(inspectorCard, BorderLayout.NORTH);
        drawer.add(tabsCard, BorderLayout.CENTER);
        return drawer;
    }

    private JPanel buildOrderBookTab() {
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setBackground(SURFACE);
        panel.setBorder(new EmptyBorder(8, 4, 4, 4));

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        JLabel title = new JLabel("Dual PriorityQueue");
        title.setFont(new Font("SansSerif", Font.BOLD, 12));
        title.setForeground(TEXT_PRIMARY);
        orderBookModePill = new PillLabel("LAST CYCLE", ACCENT_CYAN);
        top.add(title, BorderLayout.WEST);
        top.add(orderBookModePill, BorderLayout.EAST);
        panel.add(top, BorderLayout.NORTH);

        JPanel cols = new JPanel(new GridLayout(1, 2, 8, 0));
        cols.setOpaque(false);
        buyBookPane = createOrderBookPane();
        sellBookPane = createOrderBookPane();
        cols.add(wrapOrderBookColumn("BUY (Max-Heap)", ACCENT_GREEN, buyBookPane));
        cols.add(wrapOrderBookColumn("SELL (Min-Heap)", ACCENT_AMBER, sellBookPane));
        panel.add(cols, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildActivityTab() {
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setBackground(SURFACE);
        panel.setBorder(new EmptyBorder(8, 4, 4, 4));

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        JLabel title = new JLabel("Trades & Grid Alerts");
        title.setFont(new Font("SansSerif", Font.BOLD, 12));
        title.setForeground(TEXT_PRIMARY);

        JComboBox<String> logFilter = createStyledCombo(new String[]{"All Events", "Trades Only", "Alerts Only"});
        logFilter.addActionListener(e -> {
            int idx = logFilter.getSelectedIndex();
            currentLogFilter = idx == 1 ? "TRADE" : (idx == 2 ? "ALERT" : "ALL");
            rebuildLogDisplay();
        });
        top.add(title, BorderLayout.WEST);
        top.add(logFilter, BorderLayout.EAST);
        panel.add(top, BorderLayout.NORTH);

        logPane = new JTextPane();
        logPane.setEditable(false);
        logPane.setBackground(SURFACE_ALT);
        logPane.setFont(new Font("SansSerif", Font.PLAIN, 12));
        logPane.setBorder(new EmptyBorder(8, 10, 8, 10));
        logDoc = logPane.getStyledDocument();
        appendLog("System ready. Press 'Step +1h (S)' or 'Auto-Run (Space)'.", TEXT_MUTED, "INFO");

        JScrollPane scroll = new JScrollPane(logPane);
        scroll.getViewport().setBackground(SURFACE_ALT);
        scroll.setBorder(BorderFactory.createLineBorder(BORDER_COLOR));
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private JTextPane createOrderBookPane() {
        JTextPane pane = new JTextPane();
        pane.setEditable(false);
        pane.setBackground(SURFACE_ALT);
        pane.setFont(new Font("Monospaced", Font.PLAIN, 11));
        pane.setBorder(new EmptyBorder(6, 8, 6, 8));
        return pane;
    }

    private JPanel wrapOrderBookColumn(String headerText, Color accent, JTextPane pane) {
        JPanel col = new JPanel(new BorderLayout(0, 4));
        col.setOpaque(false);
        JLabel header = new JLabel(headerText);
        header.setFont(new Font("SansSerif", Font.BOLD, 11));
        header.setForeground(accent);
        JScrollPane scroll = new JScrollPane(pane);
        scroll.getViewport().setBackground(SURFACE_ALT);
        scroll.setBorder(BorderFactory.createLineBorder(BORDER_COLOR));
        col.add(header, BorderLayout.NORTH);
        col.add(scroll, BorderLayout.CENTER);
        return col;
    }

    private JPanel buildControlBar() {
        RoundedPanel container = new RoundedPanel(SURFACE, BORDER_COLOR, 12);
        container.setLayout(new BorderLayout(12, 0));
        container.setBorder(new EmptyBorder(10, 16, 10, 16));

        JPanel leftControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        leftControls.setOpaque(false);

        ModernButton stepBtn = new ModernButton("⏭ Step +1h (S)", ACCENT_GREEN, BG_DARK, null);
        stepBtn.addActionListener(e -> handleStepHour());

        autoPlayBtn = new ModernButton("▶ Auto-Run (Space)", ACCENT_CYAN, BG_DARK, null);
        autoPlayBtn.addActionListener(e -> toggleAutoPlay());

        speedCombo = createStyledCombo(new String[]{"1x Speed", "2x Speed", "5x Speed"});
        speedCombo.addActionListener(e -> {
            int delay = switch (speedCombo.getSelectedIndex()) {
                case 1 -> 750;
                case 2 -> 300;
                default -> 1500;
            };
            autoPlayTimer.setDelay(delay);
        });

        leftControls.add(stepBtn);
        leftControls.add(autoPlayBtn);
        leftControls.add(speedCombo);

        JPanel rightControls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        rightControls.setOpaque(false);

        JLabel scenLabel = new JLabel("Scenarios:");
        scenLabel.setFont(new Font("SansSerif", Font.BOLD, 11));
        scenLabel.setForeground(TEXT_MUTED);

        ModernButton heatwaveBtn = new ModernButton("🔥 Heatwave", ACCENT_RED, TEXT_PRIMARY, null);
        heatwaveBtn.addActionListener(e -> {
            controller.triggerHeatwaveEvent();
            scenarioPill.setText("🔥 Heatwave");
            scenarioPill.setAccent(ACCENT_RED);
            scenarioPill.setVisible(true);
            appendLog("🔥 [SCENARIO] Heatwave triggered — AC load doubled.", ACCENT_AMBER, "ALERT");
            if (controller.getMonitor().getStatus() == GridStatus.CRITICAL_STRESS) {
                wasCriticalStress = true;
                appendLog("🛡 [LOAD SHED] Non-essential appliances shed to stabilize frequency.", ACCENT_RED, "ALERT");
            }
            recordChartPoint();
            refreshDashboard();
        });

        ModernButton cloudBtn = new ModernButton("☁ Cloud Cover", SURFACE_ALT, TEXT_PRIMARY, BORDER_COLOR);
        cloudBtn.addActionListener(e -> {
            controller.triggerCloudCoverEvent();
            scenarioPill.setText("☁ Cloud Cover");
            scenarioPill.setAccent(ACCENT_AMBER);
            scenarioPill.setVisible(true);
            appendLog("☁ [SCENARIO] Heavy cloud cover — Solar output dropped to 15%.", ACCENT_AMBER, "ALERT");
            recordChartPoint();
            refreshDashboard();
        });

        ModernButton eveningBtn = new ModernButton("🌙 Evening Peak", SURFACE_ALT, TEXT_PRIMARY, BORDER_COLOR);
        eveningBtn.addActionListener(e -> {
            controller.fastForwardToEveningPeak();
            scenarioPill.setText("🌙 Peak 19:00");
            scenarioPill.setAccent(ACCENT_CYAN);
            scenarioPill.setVisible(true);
            appendLog("🌙 [SCENARIO] Fast-forwarded to 19:00 Evening Peak (0% Solar).", ACCENT_CYAN, "INFO");
            recordChartPoint();
            refreshDashboard();
        });

        rightControls.add(scenLabel);
        rightControls.add(heatwaveBtn);
        rightControls.add(cloudBtn);
        rightControls.add(eveningBtn);

        container.add(leftControls, BorderLayout.WEST);
        container.add(rightControls, BorderLayout.EAST);
        return container;
    }

    private JComboBox<String> createStyledCombo(String[] items) {
        JComboBox<String> combo = new JComboBox<>(items);
        combo.setBackground(SURFACE_ALT);
        combo.setForeground(TEXT_PRIMARY);
        combo.setFont(new Font("SansSerif", Font.BOLD, 12));
        combo.setFocusable(false);
        combo.setBorder(BorderFactory.createLineBorder(BORDER_COLOR));
        return combo;
    }

    private void toggleAutoPlay() {
        if (autoPlayTimer.isRunning()) {
            autoPlayTimer.stop();
            autoPlayBtn.setText("▶ Auto-Run (Space)");
            autoPlayBtn.setBaseColor(ACCENT_CYAN);
        } else {
            autoPlayTimer.start();
            autoPlayBtn.setText("⏸ Pause (Space)");
            autoPlayBtn.setBaseColor(ACCENT_AMBER);
        }
    }

    private void handleStepHour() {
        try {
            scenarioPill.setVisible(false);
            List<TradeRecord> trades = controller.stepOneHour();
            this.latestTrades = trades;
            appendLog(String.format("— %s —", controller.getClock().getFormattedTime()), TEXT_PRIMARY, "INFO");

            GridStatus st = controller.getMonitor().getStatus();
            if (st == GridStatus.CRITICAL_STRESS) {
                wasCriticalStress = true;
                appendLog("⚠ [BROWNOUT] Freq < 49.2 Hz — Load shedding active.", ACCENT_RED, "ALERT");
            } else if (wasCriticalStress && st == GridStatus.NORMAL) {
                wasCriticalStress = false;
                appendLog("✅ [RECOVERY] Frequency stabilized — Sheddable appliances restored!", ACCENT_GREEN, "INFO");
            }
            if (trades.isEmpty()) {
                appendLog("• No P2P trades cleared this hour.", TEXT_MUTED, "INFO");
            } else {
                for (TradeRecord t : trades) {
                    appendLog("✓ " + t, ACCENT_GREEN, "TRADE");
                }
            }
            recordChartPoint();
            refreshDashboard();
        } catch (GridOverloadException ex) {
            if (autoPlayTimer.isRunning()) toggleAutoPlay();
            appendLog("🚨 OVERLOAD: " + ex.getMessage(), ACCENT_RED, "ALERT");
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Grid Overload", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openAddNodeDialog() {
        JDialog dialog = new JDialog(this, "Connect New Grid Node", true);
        dialog.setSize(420, 300);
        dialog.setLocationRelativeTo(this);
        dialog.getContentPane().setBackground(BG_DARK);
        dialog.setLayout(new GridLayout(5, 2, 10, 12));
        ((JPanel) dialog.getContentPane()).setBorder(new EmptyBorder(18, 18, 18, 18));

        JComboBox<String> typeBox = createStyledCombo(new String[]{"Solar Producer", "Residential Home", "Battery Storage"});
        JTextField ownerField = createDarkTextField("Green Tech Villa");
        JTextField walletField = createDarkTextField("60.0");
        JTextField specField = createDarkTextField("45.0");

        dialog.add(createFormLabel("Node Type"));
        dialog.add(typeBox);
        dialog.add(createFormLabel("Owner Name"));
        dialog.add(ownerField);
        dialog.add(createFormLabel("Initial Wallet ($)"));
        dialog.add(walletField);
        dialog.add(createFormLabel("Area (m²) / Cap (kWh)"));
        dialog.add(specField);

        ModernButton cancelBtn = new ModernButton("Cancel", SURFACE, TEXT_MUTED, BORDER_COLOR);
        cancelBtn.addActionListener(e -> dialog.dispose());

        ModernButton createBtn = new ModernButton("Connect to Grid", ACCENT_INDIGO, TEXT_PRIMARY, null);
        createBtn.addActionListener(e -> {
            try {
                String owner = ownerField.getText().trim();
                double wallet = Double.parseDouble(walletField.getText().trim());
                double spec = Double.parseDouble(specField.getText().trim());
                String id = IdGenerator.nextNodeId();
                String selected = (String) typeBox.getSelectedItem();

                GridNode node;
                if ("Solar Producer".equals(selected)) {
                    SolarProducerNode solar = new SolarProducerNode(id, owner, wallet, spec, 0.10);
                    solar.setSolarIrradiance(controller.getClock().getCurrentSolarIrradiance());
                    node = solar;
                } else if ("Battery Storage".equals(selected)) {
                    node = new BatteryStorageNode(id, owner, wallet, spec, spec * 0.7, 12.0);
                } else {
                    ResidentialConsumerNode home = new ResidentialConsumerNode(id, owner, wallet);
                    home.addAppliance(new Appliance("Fridge & Lights", 0.6, true));
                    home.addAppliance(new Appliance("EV Charger", 6.5, false));
                    node = home;
                    controller.getMonitor().registerObserver(home);
                }

                controller.getSubstation().registerNode(node);
                if (node instanceof EnergyTradable tradable) {
                    double supply = controller.getSubstation().getTotalSupplyKw();
                    double demand = controller.getSubstation().getTotalDemandKw();
                    double price = controller.getMarketEngine().getPricingStrategy().calculateMarketPrice(supply, demand);
                    controller.getMarketEngine().submitOrder(tradable.createOrder(price));
                }
                selectedNodeId = id;
                appendLog("➕ Connected " + id + " (" + owner + ") — joined PriorityQueue", ACCENT_CYAN, "INFO");
                refreshDashboard();
                dialog.dispose();
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(dialog, "Please enter valid numeric values.", "Input Error", JOptionPane.ERROR_MESSAGE);
            } catch (InvalidTelemetryException ex) {
                JOptionPane.showMessageDialog(dialog, "Validation Error: " + ex.getMessage(), "Invalid Telemetry", JOptionPane.ERROR_MESSAGE);
            }
        });

        dialog.add(cancelBtn);
        dialog.add(createBtn);
        dialog.setVisible(true);
    }

    private void exportCsvReport() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Export Microgrid CSV Report");
        chooser.setSelectedFile(new java.io.File("microgrid_report.csv"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;

        try (PrintWriter out = new PrintWriter(new FileWriter(chooser.getSelectedFile()))) {
            out.println("=== MICROGRID NODES ===");
            out.println("NodeId,Owner,Online,NetPowerKw,WalletBalance");
            for (GridNode n : controller.getSubstation().getConnectedNodes()) {
                out.printf("%s,%s,%s,%.2f,%.2f%n",
                        n.getNodeId(), n.getOwnerName().replace(",", " "),
                        n.isOnline(), n.calculateNetEnergyKw(), n.getWalletBalance());
            }
            out.println();
            out.println("=== TRADE HISTORY ===");
            out.println("Timestamp,Seller,Buyer,KwhTraded,ClearingPrice,TotalCost");
            for (TradeRecord t : controller.getTradeRepository().findAll()) {
                out.printf("%s,%s,%s,%.2f,%.2f,%.2f%n",
                        t.getTimestamp(), t.getSellerId(), t.getBuyerId(),
                        t.getKwhTraded(), t.getClearingPrice(), t.getTotalCost());
            }
            appendLog("📄 Exported CSV report to " + chooser.getSelectedFile().getName(), ACCENT_CYAN, "INFO");
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Export failed: " + ex.getMessage(), "Export Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private JLabel createFormLabel(String text) {
        JLabel l = new JLabel(text);
        l.setForeground(TEXT_MUTED);
        l.setFont(new Font("SansSerif", Font.BOLD, 12));
        return l;
    }

    private JTextField createDarkTextField(String initial) {
        JTextField tf = new JTextField(initial);
        tf.setBackground(SURFACE_ALT);
        tf.setForeground(TEXT_PRIMARY);
        tf.setCaretColor(TEXT_PRIMARY);
        tf.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_COLOR),
                new EmptyBorder(4, 8, 4, 8)
        ));
        return tf;
    }

    private void recordChartPoint() {
        var sub = controller.getSubstation();
        String hourLabel = String.format("%02d:00", controller.getClock().getCurrentHour());
        trendChartPanel.addDataPoint(hourLabel, sub.getTotalSupplyKw(), sub.getTotalDemandKw());
    }

    public void refreshDashboard() {
        var sub = controller.getSubstation();
        var mon = controller.getMonitor();
        double supply = sub.getTotalSupplyKw();
        double demand = sub.getTotalDemandKw();
        double price = controller.getMarketEngine().getPricingStrategy().calculateMarketPrice(supply, demand);

        timePill.setText("🕒 " + controller.getClock().getFormattedTime());
        solarPill.setText(String.format("☀ %.0f%%", controller.getClock().getCurrentSolarIrradiance() * 100));

        double freq = mon.getCurrentFrequencyHz();
        Color freqColor = switch (mon.getStatus()) {
            case NORMAL -> ACCENT_GREEN;
            case WARNING -> ACCENT_AMBER;
            case CRITICAL_STRESS -> ACCENT_RED;
        };
        freqPill.setText(String.format("%.2f Hz · %s", freq, mon.getStatus()));
        freqPill.setAccent(freqColor);
        supplyPill.setText(String.format("Supply %.1f kW", supply));
        demandPill.setText(String.format("Demand %.1f kW", demand));
        pricePill.setText(String.format("$%.2f/kWh (%d trades)", price, controller.getMarketEngine().getTotalTradesCleared()));

        if (selectedNodeId == null && !sub.getConnectedNodes().isEmpty()) {
            selectedNodeId = sub.getConnectedNodes().get(0).getNodeId();
        }
        refreshInspectorDrawer();
        refreshOrderBookTicker();
        mapPanel.repaint();
    }

    private void refreshInspectorDrawer() {
        inspectorContentPanel.removeAll();
        GridNode target = controller.getSubstation().getConnectedNodes().stream()
                .filter(n -> n.getNodeId().equals(selectedNodeId))
                .findFirst().orElse(null);

        if (target == null) {
            inspectorTitleLabel.setText("Node Inspector");
            inspectorSubLabel.setText("Click any node on the map to inspect");
            inspectorContentPanel.revalidate();
            inspectorContentPanel.repaint();
            return;
        }

        inspectorTitleLabel.setText(target.getOwnerName());
        inspectorSubLabel.setText(String.format("%s · Wallet $%.2f · Net %+.2f kW",
                target.getNodeId(), target.getWalletBalance(), target.isOnline() ? target.calculateNetEnergyKw() : 0.0));

        RoundedPanel body = new RoundedPanel(SURFACE_ALT, BORDER_COLOR, 8);
        body.setLayout(new BorderLayout(0, 6));
        body.setBorder(new EmptyBorder(8, 10, 8, 10));

        if (target instanceof ResidentialConsumerNode home) {
            JPanel list = new JPanel();
            list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
            list.setOpaque(false);
            for (Appliance a : home.getAppliances()) {
                String tag = a.isEssential() ? "ESSENTIAL" : "SHEDDABLE";
                JCheckBox cb = new JCheckBox(String.format("%s (%.1f kW · %s)", a.getName(), a.getRatedPowerKw(), tag), a.isActive());
                cb.setOpaque(false);
                cb.setForeground(a.isActive() ? TEXT_PRIMARY : ACCENT_AMBER);
                cb.setFont(new Font("SansSerif", Font.PLAIN, 11));
                cb.addActionListener(ev -> {
                    a.setActive(cb.isSelected());
                    controller.getMonitor().evaluateGridHealth(
                            controller.getSubstation().getTotalSupplyKw(),
                            controller.getSubstation().getTotalDemandKw());
                    appendLog("🎛 " + target.getNodeId() + " " + a.getName() + " → " + (cb.isSelected() ? "ON" : "OFF"), ACCENT_CYAN, "INFO");
                    refreshDashboard();
                });
                list.add(cb);
            }
            JScrollPane sp = new JScrollPane(list);
            sp.getViewport().setBackground(SURFACE_ALT);
            sp.setBorder(null);
            body.add(sp, BorderLayout.CENTER);
        } else if (target instanceof BatteryStorageNode bat) {
            double pct = (bat.getCurrentChargeKwh() / bat.getCapacityKwh()) * 100.0;
            JLabel lbl = new JLabel(String.format("State of Charge: %.1f / %.1f kWh (%.0f%%)",
                    bat.getCurrentChargeKwh(), bat.getCapacityKwh(), pct));
            lbl.setForeground(ACCENT_GREEN);
            lbl.setFont(new Font("SansSerif", Font.BOLD, 12));
            SmoothProgressBar bar = new SmoothProgressBar(ACCENT_GREEN);
            bar.setValue((int) Math.round(pct * 1.5));
            body.add(lbl, BorderLayout.NORTH);
            body.add(bar, BorderLayout.CENTER);
        } else if (target instanceof SolarProducerNode solar) {
            JLabel lbl = new JLabel(String.format("Solar Array: %.1f m² · Irradiance: %.0f%%",
                    solar.getPanelAreaSqM(), solar.getSolarIrradiance() * 100));
            lbl.setForeground(ACCENT_CYAN);
            lbl.setFont(new Font("SansSerif", Font.BOLD, 12));
            body.add(lbl, BorderLayout.CENTER);
        }

        JPanel actions = new JPanel(new GridLayout(1, 2, 8, 0));
        actions.setOpaque(false);
        ModernButton toggleBtn = new ModernButton(
                target.isOnline() ? "Go Offline" : "Go Online",
                target.isOnline() ? ACCENT_AMBER : ACCENT_GREEN, BG_DARK, null);
        toggleBtn.addActionListener(e -> {
            target.setOnline(!target.isOnline());
            appendLog("🔌 " + target.getNodeId() + " set to " + (target.isOnline() ? "ONLINE" : "OFFLINE"), ACCENT_AMBER, "ALERT");
            refreshDashboard();
        });
        ModernButton removeBtn = new ModernButton("Remove", ACCENT_RED, TEXT_PRIMARY, null);
        removeBtn.addActionListener(e -> {
            controller.removeNode(target.getNodeId());
            appendLog("🗑 Removed " + target.getNodeId() + " (" + target.getOwnerName() + ")", ACCENT_RED, "ALERT");
            selectedNodeId = null;
            refreshDashboard();
        });
        actions.add(toggleBtn);
        actions.add(removeBtn);

        inspectorContentPanel.add(body, BorderLayout.CENTER);
        inspectorContentPanel.add(actions, BorderLayout.SOUTH);
        inspectorContentPanel.revalidate();
        inspectorContentPanel.repaint();
    }

    private void refreshOrderBookTicker() {
        var engine = controller.getMarketEngine();
        List<EnergyOrder> liveBuys = engine.getLiveBuyOrders();
        List<EnergyOrder> liveSells = engine.getLiveSellOrders();
        boolean isLive = !liveBuys.isEmpty() || !liveSells.isEmpty();

        orderBookModePill.setText(isLive ? "LIVE QUEUE" : "LAST CYCLE");
        List<EnergyOrder> buys = isLive ? liveBuys : engine.getLastBuyBook();
        List<EnergyOrder> sells = isLive ? liveSells : engine.getLastSellBook();

        renderOrderList(buyBookPane, buys, ACCENT_GREEN, "No buy bids");
        renderOrderList(sellBookPane, sells, ACCENT_AMBER, "No sell offers");
    }

    private void renderOrderList(JTextPane pane, List<EnergyOrder> orders, Color color, String emptyMsg) {
        pane.setText("");
        StyledDocument doc = pane.getStyledDocument();
        SimpleAttributeSet attrs = new SimpleAttributeSet();
        if (orders.isEmpty()) {
            StyleConstants.setForeground(attrs, TEXT_MUTED);
            try { doc.insertString(0, emptyMsg, attrs); } catch (BadLocationException ignored) {}
            return;
        }
        StyleConstants.setForeground(attrs, color);
        StringBuilder sb = new StringBuilder();
        for (EnergyOrder o : orders) {
            sb.append(String.format("%-8s $%.2f %.1fkW%n", o.getNodeId(), o.getPricePerKwh(), o.getQuantityKwh()));
        }
        try { doc.insertString(0, sb.toString().trim(), attrs); } catch (BadLocationException ignored) {}
    }

    private void appendLog(String text, Color color, String category) {
        allLogs.add(new LogEntry(text, color, category));
        if ("ALL".equals(currentLogFilter) || currentLogFilter.equals(category)) {
            insertStyledText(text + "\n", color);
        }
    }

    private void rebuildLogDisplay() {
        logPane.setText("");
        for (LogEntry entry : allLogs) {
            if ("ALL".equals(currentLogFilter) || currentLogFilter.equals(entry.category)) {
                insertStyledText(entry.text + "\n", entry.color);
            }
        }
    }

    private void insertStyledText(String text, Color color) {
        SimpleAttributeSet attrs = new SimpleAttributeSet();
        StyleConstants.setForeground(attrs, color);
        try {
            logDoc.insertString(logDoc.getLength(), text, attrs);
            logPane.setCaretPosition(logDoc.getLength());
        } catch (BadLocationException ignored) {}
    }

    // ==================== INTERACTIVE TOPOLOGY MAP CANVAS ====================

    private class TopologyMapPanel extends JPanel {
        private final Map<String, Point2D.Double> nodePositions = new HashMap<>();
        private String hoveredNodeId = null;
        private String draggedNodeId = null;
        private double phase = 0.0;

        public TopologyMapPanel() {
            setBackground(SURFACE_ALT);
            setBorder(BorderFactory.createLineBorder(BORDER_COLOR));

            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    String hit = hitTestNode(e.getX(), e.getY());
                    if (hit != null) {
                        selectedNodeId = hit;
                        draggedNodeId = hit;
                        refreshInspectorDrawer();
                        repaint();
                    }
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    draggedNodeId = null;
                }
            });

            addMouseMotionListener(new MouseMotionAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    String hit = hitTestNode(e.getX(), e.getY());
                    if (!Objects.equals(hit, hoveredNodeId)) {
                        hoveredNodeId = hit;
                        setCursor(hit != null ? new Cursor(Cursor.HAND_CURSOR) : new Cursor(Cursor.DEFAULT_CURSOR));
                        repaint();
                    }
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    if (draggedNodeId != null) {
                        double nx = Math.max(75, Math.min(getWidth() - 75, e.getX()));
                        double ny = Math.max(55, Math.min(getHeight() - 55, e.getY()));
                        nodePositions.put(draggedNodeId, new Point2D.Double(nx, ny));
                        repaint();
                    }
                }
            });
        }

        public void advanceAnimation() {
            phase = (phase + 0.02) % 1.0;
            repaint();
        }

        private String hitTestNode(int mx, int my) {
            for (GridNode n : controller.getSubstation().getConnectedNodes()) {
                Point2D.Double p = nodePositions.get(n.getNodeId());
                if (p != null && Math.abs(mx - p.x) <= 64 && Math.abs(my - p.y) <= 34) {
                    return n.getNodeId();
                }
            }
            return null;
        }

        private void ensureLayout() {
            List<GridNode> nodes = controller.getSubstation().getConnectedNodes();
            int w = Math.max(400, getWidth());
            int h = Math.max(300, getHeight());
            double cx = w / 2.0;
            double cy = h / 2.0;
            double rx = Math.min(w * 0.36, 290);
            double ry = Math.min(h * 0.36, 200);

            int count = nodes.size();
            for (int i = 0; i < count; i++) {
                final int idx = i;
                GridNode n = nodes.get(i);
                nodePositions.computeIfAbsent(n.getNodeId(), k -> {
                    double angle = -Math.PI / 2 + (2 * Math.PI * idx) / Math.max(1, count);
                    return new Point2D.Double(cx + rx * Math.cos(angle), cy + ry * Math.sin(angle));
                });
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            ensureLayout();
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            // Subtle dot grid background
            g2.setColor(new Color(50, 65, 88, 55));
            for (int x = 24; x < getWidth(); x += 28) {
                for (int y = 24; y < getHeight(); y += 28) {
                    g2.fillOval(x, y, 2, 2);
                }
            }

            double cx = getWidth() / 2.0;
            double cy = getHeight() / 2.0;
            List<GridNode> nodes = controller.getSubstation().getConnectedNodes();

            // 1. Draw Substation -> Node power lines & animated flow particles
            for (GridNode n : nodes) {
                Point2D.Double p = nodePositions.get(n.getNodeId());
                if (p == null) continue;
                double net = n.isOnline() ? n.calculateNetEnergyKw() : 0.0;
                Color lineCol = !n.isOnline() ? BORDER_COLOR : (net >= 0 ? ACCENT_CYAN : ACCENT_AMBER);

                g2.setColor(new Color(lineCol.getRed(), lineCol.getGreen(), lineCol.getBlue(), n.isOnline() ? 80 : 35));
                g2.setStroke(new BasicStroke(n.isOnline() ? 2.0f : 1.2f));
                g2.draw(new Line2D.Double(cx, cy, p.x, p.y));

                if (n.isOnline() && Math.abs(net) > 0.1) {
                    // Producers flow inward (p -> hub), Consumers flow outward (hub -> p)
                    double t = net >= 0 ? phase : (1.0 - phase);
                    for (int k = 0; k < 2; k++) {
                        double tk = (t + k * 0.5) % 1.0;
                        double px = p.x + (cx - p.x) * tk;
                        double py = p.y + (cy - p.y) * tk;
                        g2.setColor(lineCol);
                        g2.fill(new Ellipse2D.Double(px - 4, py - 4, 8, 8));
                    }
                }
            }

            // 2. Draw direct P2P Trade arcs from latest hour
            for (TradeRecord tr : latestTrades) {
                Point2D.Double sPos = nodePositions.get(tr.getSellerId());
                Point2D.Double bPos = nodePositions.get(tr.getBuyerId());
                if (sPos == null || bPos == null) continue;

                g2.setColor(new Color(34, 197, 94, 140));
                g2.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 0, new float[]{6f, 6f}, (float) (phase * 24)));
                QuadCurve2D arc = new QuadCurve2D.Double(sPos.x, sPos.y, (sPos.x + bPos.x) / 2, (sPos.y + bPos.y) / 2 - 45, bPos.x, bPos.y);
                g2.draw(arc);
            }

            // 3. Draw Central Substation Hub
            GridStatus status = controller.getMonitor().getStatus();
            Color hubColor = status == GridStatus.NORMAL ? ACCENT_GREEN : (status == GridStatus.WARNING ? ACCENT_AMBER : ACCENT_RED);
            g2.setColor(new Color(hubColor.getRed(), hubColor.getGreen(), hubColor.getBlue(), 35));
            g2.fill(new Ellipse2D.Double(cx - 56, cy - 56, 112, 112));
            g2.setColor(SURFACE);
            g2.fill(new Ellipse2D.Double(cx - 44, cy - 44, 88, 88));
            g2.setColor(hubColor);
            g2.setStroke(new BasicStroke(2.5f));
            g2.draw(new Ellipse2D.Double(cx - 44, cy - 44, 88, 88));

            g2.setFont(new Font("SansSerif", Font.BOLD, 11));
            g2.setColor(TEXT_MUTED);
            drawCenteredString(g2, "SUBSTATION", (int) cx, (int) cy - 12);
            g2.setFont(new Font("SansSerif", Font.BOLD, 14));
            g2.setColor(hubColor);
            drawCenteredString(g2, String.format("%.2f Hz", controller.getMonitor().getCurrentFrequencyHz()), (int) cx, (int) cy + 6);
            g2.setFont(new Font("SansSerif", Font.BOLD, 10));
            drawCenteredString(g2, status.name(), (int) cx, (int) cy + 22);

            // 4. Draw Node Cards
            for (GridNode n : nodes) {
                Point2D.Double p = nodePositions.get(n.getNodeId());
                if (p == null) continue;
                drawNodeCard(g2, n, (int) p.x, (int) p.y);
            }

            g2.dispose();
        }

        private void drawNodeCard(Graphics2D g2, GridNode n, int x, int y) {
            int w = 134, h = 66;
            int left = x - w / 2, top = y - h / 2;

            boolean isSelected = n.getNodeId().equals(selectedNodeId);
            boolean isHovered = n.getNodeId().equals(hoveredNodeId);
            boolean isShedding = n.isOnline() && n instanceof ResidentialConsumerNode home
                    && home.getAppliances().stream().anyMatch(a -> !a.isActive());

            Color accent = !n.isOnline() ? TEXT_MUTED
                    : isShedding ? ACCENT_RED
                    : (n instanceof SolarProducerNode ? ACCENT_CYAN
                    : n instanceof BatteryStorageNode ? ACCENT_GREEN : ACCENT_AMBER);

            if (isSelected) {
                g2.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 55));
                g2.fillRoundRect(left - 4, top - 4, w + 8, h + 8, 14, 14);
            }

            g2.setColor(SURFACE);
            g2.fillRoundRect(left, top, w, h, 12, 12);
            g2.setColor(isSelected || isHovered ? accent : BORDER_COLOR);
            g2.setStroke(new BasicStroke(isSelected ? 2.2f : 1.2f));
            g2.drawRoundRect(left, top, w, h, 12, 12);

            String icon = n instanceof SolarProducerNode ? "☀" : (n instanceof BatteryStorageNode ? "🔋" : "🏠");
            g2.setFont(new Font("SansSerif", Font.BOLD, 11));
            g2.setColor(accent);
            g2.drawString(icon + " " + n.getNodeId(), left + 10, top + 18);

            g2.setFont(new Font("SansSerif", Font.PLAIN, 11));
            g2.setColor(TEXT_PRIMARY);
            String owner = n.getOwnerName().length() > 16 ? n.getOwnerName().substring(0, 15) + "…" : n.getOwnerName();
            g2.drawString(owner, left + 10, top + 34);

            double net = n.isOnline() ? n.calculateNetEnergyKw() : 0.0;
            g2.setFont(new Font("SansSerif", Font.BOLD, 11));
            g2.setColor(!n.isOnline() ? ACCENT_RED : (net >= 0 ? ACCENT_GREEN : ACCENT_AMBER));
            String netStr = !n.isOnline() ? "OFFLINE" : String.format("%+.2f kW", net);
            g2.drawString(netStr, left + 10, top + 53);

            g2.setColor(TEXT_MUTED);
            g2.setFont(new Font("SansSerif", Font.PLAIN, 10));
            String wallet = String.format("$%.0f", n.getWalletBalance());
            int ww = g2.getFontMetrics().stringWidth(wallet);
            g2.drawString(wallet, left + w - ww - 10, top + 53);
        }

        private void drawCenteredString(Graphics2D g2, String text, int x, int y) {
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(text, x - fm.stringWidth(text) / 2, y);
        }
    }

    // ==================== SHARED SMOOTH COMPONENTS ====================

    private static class RoundedPanel extends JPanel {
        private final Color bgColor;
        private final Color borderColor;
        private final int radius;

        public RoundedPanel(Color bgColor, Color borderColor, int radius) {
            this.bgColor = bgColor;
            this.borderColor = borderColor;
            this.radius = radius;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Shape shape = new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1f, getHeight() - 1f, radius, radius);
            if (bgColor != null) { g2.setColor(bgColor); g2.fill(shape); }
            if (borderColor != null) { g2.setColor(borderColor); g2.draw(shape); }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static class PillLabel extends JLabel {
        private Color accent;

        public PillLabel(String text, Color accent) {
            super(text, SwingConstants.CENTER);
            this.accent = accent;
            setFont(new Font("SansSerif", Font.BOLD, 11));
            setForeground(accent);
            setBorder(new EmptyBorder(4, 10, 4, 10));
            setOpaque(false);
        }

        public void setAccent(Color accent) {
            this.accent = accent;
            setForeground(accent);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 38));
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, getHeight(), getHeight());
            g2.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 100));
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, getHeight(), getHeight());
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static class ModernButton extends JButton {
        private Color baseColor;
        private final Color borderColor;
        private boolean hovered = false;

        public ModernButton(String text, Color baseColor, Color fg, Color borderColor) {
            super(text);
            this.baseColor = baseColor;
            this.borderColor = borderColor;
            setForeground(fg);
            setFont(new Font("SansSerif", Font.BOLD, 12));
            setFocusPainted(false);
            setContentAreaFilled(false);
            setBorder(new EmptyBorder(7, 13, 7, 13));
            setCursor(new Cursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hovered = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hovered = false; repaint(); }
            });
        }

        public void setBaseColor(Color c) { this.baseColor = c; repaint(); }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(hovered ? baseColor.brighter() : baseColor);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
            if (borderColor != null) {
                g2.setColor(borderColor);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static class SmoothProgressBar extends JComponent {
        private final Color accent;
        private int value = 0;

        public SmoothProgressBar(Color accent) {
            this.accent = accent;
            setPreferredSize(new Dimension(100, 8));
        }

        public void setValue(int v) { this.value = Math.max(0, Math.min(150, v)); repaint(); }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(BG_DARK);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
            int fillW = (int) ((value / 150.0) * getWidth());
            if (fillW > 0) {
                g2.setColor(accent);
                g2.fillRoundRect(0, 0, Math.max(fillW, getHeight()), getHeight(), getHeight(), getHeight());
            }
            g2.dispose();
        }
    }

    private static class PowerTrendChartPanel extends JPanel {
        private final LinkedList<String> timeHistory = new LinkedList<>();
        private final LinkedList<Double> supplyHistory = new LinkedList<>();
        private final LinkedList<Double> demandHistory = new LinkedList<>();
        private static final int MAX_POINTS = 24;
        private int hoverIndex = -1;

        public PowerTrendChartPanel() {
            setBackground(SURFACE);
            addMouseMotionListener(new MouseMotionAdapter() {
                @Override public void mouseMoved(MouseEvent e) { updateHover(e.getX()); }
            });
            addMouseListener(new MouseAdapter() {
                @Override public void mouseExited(MouseEvent e) { hoverIndex = -1; repaint(); }
            });
        }

        private void updateHover(int mouseX) {
            int padX = 16;
            int w = getWidth() - (padX * 2);
            if (supplyHistory.isEmpty() || w <= 0) return;
            float ratio = Math.max(0f, Math.min(1f, (mouseX - padX) / (float) w));
            int idx = Math.round(ratio * (MAX_POINTS - 1));
            hoverIndex = (idx >= 0 && idx < supplyHistory.size()) ? idx : -1;
            repaint();
        }

        public void addDataPoint(String hourLabel, double supply, double demand) {
            if (supplyHistory.size() >= MAX_POINTS) {
                timeHistory.removeFirst();
                supplyHistory.removeFirst();
                demandHistory.removeFirst();
            }
            timeHistory.add(hourLabel);
            supplyHistory.add(supply);
            demandHistory.add(demand);
            repaint();
        }

        public void clearHistory() {
            timeHistory.clear();
            supplyHistory.clear();
            demandHistory.clear();
            hoverIndex = -1;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            g2.setFont(new Font("SansSerif", Font.BOLD, 11));
            g2.setColor(ACCENT_CYAN);
            g2.fillOval(12, 12, 8, 8);
            g2.drawString("Supply (kW)", 24, 20);
            g2.setColor(ACCENT_AMBER);
            g2.fillOval(105, 12, 8, 8);
            g2.drawString("Demand (kW)", 117, 20);

            int padX = 10, padTop = 30, padBottom = 10;
            int w = getWidth() - (padX * 2);
            int h = getHeight() - padTop - padBottom;

            g2.setColor(SURFACE_ALT);
            g2.fillRoundRect(padX, padTop, w, h, 8, 8);
            g2.setColor(BORDER_COLOR);
            g2.drawRoundRect(padX, padTop, w, h, 8, 8);

            if (supplyHistory.size() >= 2) {
                double maxVal = 40.0;
                for (double v : supplyHistory) maxVal = Math.max(maxVal, v * 1.15);
                for (double v : demandHistory) maxVal = Math.max(maxVal, v * 1.15);

                int px = padX + 6, py = padTop + 6, pw = w - 12, ph = h - 12;
                drawSeries(g2, supplyHistory, ACCENT_CYAN, px, py, pw, ph, maxVal);
                drawSeries(g2, demandHistory, ACCENT_AMBER, px, py, pw, ph, maxVal);

                if (hoverIndex >= 0 && hoverIndex < supplyHistory.size()) {
                    int hx = px + Math.round((hoverIndex * (float) pw) / (MAX_POINTS - 1));
                    g2.setColor(new Color(248, 250, 252, 90));
                    g2.drawLine(hx, padTop + 2, hx, padTop + h - 2);
                    String tip = String.format("%s | S: %.1f | D: %.1f",
                            timeHistory.get(hoverIndex), supplyHistory.get(hoverIndex), demandHistory.get(hoverIndex));
                    int tw = g2.getFontMetrics().stringWidth(tip) + 12;
                    int tx = Math.min(getWidth() - tw - 12, Math.max(padX + 4, hx - tw / 2));
                    g2.setColor(BG_DARK);
                    g2.fillRoundRect(tx, padTop + 4, tw, 20, 6, 6);
                    g2.setColor(TEXT_PRIMARY);
                    g2.drawString(tip, tx + 6, padTop + 18);
                }
            }
            g2.dispose();
        }

        private void drawSeries(Graphics2D g2, List<Double> data, Color color, int x0, int y0, int w, int h, double maxVal) {
            Path2D.Float line = new Path2D.Float();
            for (int i = 0; i < data.size(); i++) {
                float x = x0 + (i * (float) w) / (MAX_POINTS - 1);
                float y = y0 + h - (float) ((data.get(i) / maxVal) * h);
                if (i == 0) line.moveTo(x, y); else line.lineTo(x, y);
            }
            g2.setColor(color);
            g2.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(line);
        }
    }
}
