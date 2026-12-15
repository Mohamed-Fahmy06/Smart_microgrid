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
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.plaf.basic.BasicSplitPaneDivider;
import javax.swing.plaf.basic.BasicSplitPaneUI;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import javax.swing.text.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

/**
 * Clean, modern Control Room dashboard for the Smart Microgrid & P2P Energy Exchange.
 */
public class MicrogridGuiDashboard extends JFrame {
    private final SimulationController controller;

    // Refined Dark Slate Palette (matches Figma Control Room design)
    private static final Color BG_DARK = new Color(11, 17, 32);
    private static final Color SURFACE = new Color(24, 33, 52);
    private static final Color SURFACE_ALT = new Color(17, 24, 39);
    private static final Color BORDER_COLOR = new Color(50, 65, 88);
    private static final Color ACCENT_CYAN = new Color(56, 189, 248);
    private static final Color ACCENT_GREEN = new Color(34, 197, 94);
    private static final Color ACCENT_AMBER = new Color(245, 158, 11);
    private static final Color ACCENT_RED = new Color(239, 68, 68);
    private static final Color ACCENT_INDIGO = new Color(99, 102, 241);
    private static final Color TEXT_PRIMARY = new Color(248, 250, 252);
    private static final Color TEXT_MUTED = new Color(148, 163, 184);

    // Header & KPI Controls
    private PillLabel scenarioPill;
    private PillLabel solarPill;
    private PillLabel timePill;
    private JLabel freqValueLabel, freqStatusLabel;
    private JLabel priceValueLabel, priceStrategySubLabel;
    private JLabel supplyValueLabel, demandValueLabel;
    private SmoothProgressBar supplyBar, demandBar;
    private boolean wasCriticalStress = false;

    // Table, Filter & Chart
    private DefaultTableModel nodeTableModel;
    private JTable nodeTable;
    private PlaceholderTextField searchField;
    private JComboBox<String> typeFilterCombo;
    private PowerTrendChartPanel trendChartPanel;

    // Live Order Book Ticker
    private JTextPane buyBookPane, sellBookPane;
    private PillLabel orderBookModePill;

    // Live Activity Feed
    private JTextPane logPane;
    private StyledDocument logDoc;
    private final List<LogEntry> allLogs = new ArrayList<>();
    private String currentLogFilter = "ALL";

    // Simulation Playback & Strategy
    private Timer autoPlayTimer;
    private ModernButton autoPlayBtn;
    private JComboBox<String> speedCombo;
    private JComboBox<String> strategyCombo;

    private record LogEntry(String text, Color color, String category) {}

    public MicrogridGuiDashboard(SimulationController controller) {
        this.controller = controller;
        initWindow();
        initTimer();
        buildLayout();
        registerKeyboardShortcuts();
        recordChartPoint();
        refreshDashboard();
    }

    private void initWindow() {
        setTitle("Smart Microgrid — Autonomous P2P Energy Exchange");
        setIconImage(createEnergyBoltIcon());
        setSize(1280, 820);
        setMinimumSize(new Dimension(1120, 740));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        getContentPane().setBackground(BG_DARK);
        setLayout(new BorderLayout(14, 14));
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

    private void initTimer() {
        autoPlayTimer = new Timer(1500, e -> handleStepHour());
    }

    private void buildLayout() {
        ((JPanel) getContentPane()).setBorder(new EmptyBorder(12, 16, 12, 16));

        // TOP: Header + KPI Grid
        JPanel topContainer = new JPanel(new BorderLayout(0, 10));
        topContainer.setOpaque(false);
        topContainer.add(buildHeaderBar(), BorderLayout.NORTH);
        topContainer.add(buildKpiGrid(), BorderLayout.CENTER);
        add(topContainer, BorderLayout.NORTH);

        // CENTER: Left (Nodes + Trend Chart) | Right (Order Book + Live Activity)
        JPanel leftWorkspace = new JPanel(new BorderLayout(0, 10));
        leftWorkspace.setOpaque(false);
        leftWorkspace.add(buildNodeTablePanel(), BorderLayout.CENTER);
        trendChartPanel = new PowerTrendChartPanel();
        leftWorkspace.add(trendChartPanel, BorderLayout.SOUTH);

        JPanel rightWorkspace = new JPanel(new BorderLayout(0, 10));
        rightWorkspace.setOpaque(false);
        rightWorkspace.setPreferredSize(new Dimension(415, 500));
        rightWorkspace.add(buildOrderBookPanel(), BorderLayout.NORTH);
        rightWorkspace.add(buildTradeLogPanel(), BorderLayout.CENTER);

        JSplitPane centerSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftWorkspace, rightWorkspace);
        centerSplit.setResizeWeight(0.66);
        centerSplit.setDividerSize(10);
        centerSplit.setOpaque(false);
        centerSplit.setBorder(null);
        centerSplit.setUI(new BasicSplitPaneUI() {
            @Override
            public BasicSplitPaneDivider createDefaultDivider() {
                return new BasicSplitPaneDivider(this) {
                    @Override
                    public void paint(Graphics g) {
                        g.setColor(BG_DARK);
                        g.fillRect(0, 0, getWidth(), getHeight());
                    }
                };
            }
        });
        add(centerSplit, BorderLayout.CENTER);

        // BOTTOM: Playback & Scenarios
        add(buildControlBar(), BorderLayout.SOUTH);
    }

    private JPanel buildHeaderBar() {
        RoundedPanel header = new RoundedPanel(SURFACE, BORDER_COLOR, 12);
        header.setLayout(new BorderLayout(16, 0));
        header.setBorder(new EmptyBorder(12, 18, 12, 18));

        // Brand Left
        JPanel brand = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        brand.setOpaque(false);

        RoundedPanel logoBadge = new RoundedPanel(new Color(56, 189, 248, 40), new Color(56, 189, 248, 90), 8);
        logoBadge.setLayout(new GridBagLayout());
        logoBadge.setPreferredSize(new Dimension(36, 36));
        JLabel bolt = new JLabel("⚡");
        bolt.setFont(new Font("SansSerif", Font.BOLD, 16));
        bolt.setForeground(ACCENT_CYAN);
        logoBadge.add(bolt);

        JPanel titleStack = new JPanel();
        titleStack.setLayout(new BoxLayout(titleStack, BoxLayout.Y_AXIS));
        titleStack.setOpaque(false);
        JLabel title = new JLabel("Smart Microgrid");
        title.setFont(new Font("SansSerif", Font.BOLD, 16));
        title.setForeground(TEXT_PRIMARY);
        JLabel subtitle = new JLabel("Autonomous P2P Energy Exchange");
        subtitle.setFont(new Font("SansSerif", Font.PLAIN, 11));
        subtitle.setForeground(TEXT_MUTED);
        titleStack.add(title);
        titleStack.add(subtitle);

        brand.add(logoBadge);
        brand.add(titleStack);

        // Status & Controls Right
        JPanel rightInfo = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        rightInfo.setOpaque(false);

        scenarioPill = new PillLabel("", ACCENT_RED);
        scenarioPill.setVisible(false);
        solarPill = new PillLabel("☀ Solar 62%", ACCENT_AMBER);
        timePill = new PillLabel("🕒 Day 1 · 08:00", ACCENT_CYAN);

        strategyCombo = createStyledCombo(new String[]{
                "Pricing: Peak Surge",
                "Pricing: Flat Tariff",
                "Pricing: Green Subsidy"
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
        exportBtn.setToolTipText("Export nodes and trade history to CSV");
        exportBtn.addActionListener(e -> exportCsvReport());

        ModernButton resetBtn = new ModernButton("Reset", SURFACE_ALT, TEXT_MUTED, BORDER_COLOR);
        resetBtn.setToolTipText("Reset simulation to default neighborhood");
        resetBtn.addActionListener(e -> {
            if (autoPlayTimer.isRunning()) toggleAutoPlay();
            controller.resetNeighborhood(DataSeeder.createDefaultNeighborhood());
            scenarioPill.setVisible(false);
            wasCriticalStress = false;
            trendChartPanel.clearHistory();
            recordChartPoint();
            appendLog("🔄 Neighborhood reset to default seeded nodes.", TEXT_MUTED, "INFO");
            refreshDashboard();
        });

        rightInfo.add(scenarioPill);
        rightInfo.add(solarPill);
        rightInfo.add(timePill);
        rightInfo.add(strategyCombo);
        rightInfo.add(exportBtn);
        rightInfo.add(resetBtn);

        header.add(brand, BorderLayout.WEST);
        header.add(rightInfo, BorderLayout.EAST);
        return header;
    }

    private JPanel buildKpiGrid() {
        JPanel grid = new JPanel(new GridLayout(1, 4, 12, 0));
        grid.setOpaque(false);

        // 1. Frequency Card
        RoundedPanel freqCard = createKpiCard("GRID FREQUENCY", "Automatic load-shedding protects stability below 49.2 Hz");
        freqValueLabel = new JLabel("50.00 Hz");
        freqValueLabel.setFont(new Font("SansSerif", Font.BOLD, 24));
        freqStatusLabel = new JLabel("● Normal — All appliances online");
        freqStatusLabel.setFont(new Font("SansSerif", Font.PLAIN, 11));
        freqCard.add(freqValueLabel, BorderLayout.CENTER);
        freqCard.add(freqStatusLabel, BorderLayout.SOUTH);

        // 2. Supply Card
        RoundedPanel supplyCard = createKpiCard("TOTAL SUPPLY", "Active solar generation and battery discharge");
        supplyValueLabel = new JLabel("0.00 kW");
        supplyValueLabel.setFont(new Font("SansSerif", Font.BOLD, 24));
        supplyValueLabel.setForeground(ACCENT_CYAN);
        supplyBar = new SmoothProgressBar(ACCENT_CYAN);
        JPanel supplyBottom = new JPanel(new BorderLayout(0, 6));
        supplyBottom.setOpaque(false);
        supplyBottom.add(supplyBar, BorderLayout.NORTH);
        JLabel supplySub = new JLabel("Solar panels & battery discharge");
        supplySub.setFont(new Font("SansSerif", Font.PLAIN, 11));
        supplySub.setForeground(TEXT_MUTED);
        supplyBottom.add(supplySub, BorderLayout.SOUTH);
        supplyCard.add(supplyValueLabel, BorderLayout.CENTER);
        supplyCard.add(supplyBottom, BorderLayout.SOUTH);

        // 3. Demand Card
        RoundedPanel demandCard = createKpiCard("TOTAL DEMAND", "Active residential appliances and storage charging");
        demandValueLabel = new JLabel("0.00 kW");
        demandValueLabel.setFont(new Font("SansSerif", Font.BOLD, 24));
        demandValueLabel.setForeground(ACCENT_AMBER);
        demandBar = new SmoothProgressBar(ACCENT_AMBER);
        JPanel demandBottom = new JPanel(new BorderLayout(0, 6));
        demandBottom.setOpaque(false);
        demandBottom.add(demandBar, BorderLayout.NORTH);
        JLabel demandSub = new JLabel("Homes & storage charging");
        demandSub.setFont(new Font("SansSerif", Font.PLAIN, 11));
        demandSub.setForeground(TEXT_MUTED);
        demandBottom.add(demandSub, BorderLayout.SOUTH);
        demandCard.add(demandValueLabel, BorderLayout.CENTER);
        demandCard.add(demandBottom, BorderLayout.SOUTH);

        // 4. Market Price Card
        RoundedPanel priceCard = createKpiCard("MARKET PRICE", "Dynamic P2P clearing price per kWh");
        priceValueLabel = new JLabel("$0.15 / kWh");
        priceValueLabel.setFont(new Font("SansSerif", Font.BOLD, 24));
        priceValueLabel.setForeground(TEXT_PRIMARY);
        priceStrategySubLabel = new JLabel("Peak Surge strategy active");
        priceStrategySubLabel.setFont(new Font("SansSerif", Font.PLAIN, 11));
        priceStrategySubLabel.setForeground(TEXT_MUTED);
        priceCard.add(priceValueLabel, BorderLayout.CENTER);
        priceCard.add(priceStrategySubLabel, BorderLayout.SOUTH);

        grid.add(freqCard);
        grid.add(supplyCard);
        grid.add(demandCard);
        grid.add(priceCard);
        return grid;
    }

    private RoundedPanel createKpiCard(String titleText, String tooltip) {
        RoundedPanel card = new RoundedPanel(SURFACE, BORDER_COLOR, 12);
        card.setLayout(new BorderLayout(0, 6));
        card.setToolTipText(tooltip);
        card.setBorder(new EmptyBorder(10, 14, 10, 14));
        JLabel title = new JLabel(titleText);
        title.setFont(new Font("SansSerif", Font.BOLD, 11));
        title.setForeground(TEXT_MUTED);
        card.add(title, BorderLayout.NORTH);
        return card;
    }

    private JPanel buildNodeTablePanel() {
        RoundedPanel panel = new RoundedPanel(SURFACE, BORDER_COLOR, 12);
        panel.setLayout(new BorderLayout(0, 10));
        panel.setBorder(new EmptyBorder(14, 16, 14, 16));

        // Top Header + Search + Add Node
        JPanel topBar = new JPanel(new BorderLayout(12, 0));
        topBar.setOpaque(false);

        JPanel titleStack = new JPanel();
        titleStack.setLayout(new BoxLayout(titleStack, BoxLayout.Y_AXIS));
        titleStack.setOpaque(false);
        JLabel title = new JLabel("Connected Nodes  ");
        title.setFont(new Font("SansSerif", Font.BOLD, 14));
        title.setForeground(TEXT_PRIMARY);
        JLabel hint = new JLabel("Double-click row to inspect  ");
        hint.setFont(new Font("SansSerif", Font.PLAIN, 11));
        hint.setForeground(TEXT_MUTED);
        titleStack.add(title);
        titleStack.add(hint);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        actions.setOpaque(false);

        searchField = new PlaceholderTextField("Search...", 8);
        searchField.setToolTipText("Filter by Owner or Node ID");
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { refreshDashboard(); }
            public void removeUpdate(DocumentEvent e) { refreshDashboard(); }
            public void changedUpdate(DocumentEvent e) { refreshDashboard(); }
        });

        typeFilterCombo = createStyledCombo(new String[]{"All Types", "Solar Producer", "Battery Bank", "Residential"});
        typeFilterCombo.addActionListener(e -> refreshDashboard());

        ModernButton addNodeBtn = new ModernButton("+ Add Grid Node", ACCENT_INDIGO, TEXT_PRIMARY, null);
        addNodeBtn.setToolTipText("Dynamically connect a new node and queue its order in the PriorityQueue");
        addNodeBtn.addActionListener(e -> openAddNodeDialog());

        actions.add(searchField);
        actions.add(typeFilterCombo);
        actions.add(addNodeBtn);

        topBar.add(titleStack, BorderLayout.WEST);
        topBar.add(actions, BorderLayout.EAST);
        panel.add(topBar, BorderLayout.NORTH);

        // Table
        String[] columns = {"ID", "Owner / Asset", "Type", "Net Power", "24h Avg", "Wallet", "Status"};
        nodeTableModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) { return false; }
        };

        nodeTable = new JTable(nodeTableModel);
        nodeTable.setBackground(SURFACE_ALT);
        nodeTable.setForeground(TEXT_PRIMARY);
        nodeTable.setGridColor(new Color(50, 65, 88, 90));
        nodeTable.setShowVerticalLines(false);
        nodeTable.setIntercellSpacing(new Dimension(0, 1));
        nodeTable.setRowHeight(30);
        nodeTable.setSelectionBackground(new Color(56, 189, 248, 35));
        nodeTable.setSelectionForeground(TEXT_PRIMARY);
        nodeTable.setFont(new Font("SansSerif", Font.PLAIN, 12));

        JTableHeader th = nodeTable.getTableHeader();
        th.setBackground(SURFACE);
        th.setForeground(ACCENT_CYAN);
        th.setFont(new Font("SansSerif", Font.BOLD, 11));
        th.setPreferredSize(new Dimension(th.getWidth(), 32));
        th.setReorderingAllowed(false);
        th.setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable tbl, Object val, boolean isSel, boolean hasFocus, int row, int col) {
                JLabel c = (JLabel) super.getTableCellRendererComponent(tbl, val, isSel, hasFocus, row, col);
                c.setBackground(SURFACE);
                c.setForeground(ACCENT_CYAN);
                c.setFont(new Font("SansSerif", Font.BOLD, 11));
                c.setHorizontalAlignment((col >= 3 && col <= 5) ? SwingConstants.RIGHT : (col == 6 ? SwingConstants.CENTER : SwingConstants.LEFT));
                c.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER_COLOR),
                        new EmptyBorder(0, 10, 0, 10)
                ));
                return c;
            }
        });

        int[] colWidths = {80, 175, 110, 90, 85, 75, 100};
        for (int i = 0; i < colWidths.length; i++) {
            nodeTable.getColumnModel().getColumn(i).setPreferredWidth(colWidths[i]);
        }

        // Base padded renderer
        DefaultTableCellRenderer paddedRenderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable tbl, Object val, boolean isSel, boolean hasFocus, int row, int col) {
                JLabel c = (JLabel) super.getTableCellRendererComponent(tbl, val, isSel, hasFocus, row, col);
                c.setBorder(new EmptyBorder(0, 10, 0, 10));
                c.setBackground(isSel ? new Color(30, 41, 59) : SURFACE_ALT);
                c.setForeground(col == 0 ? TEXT_MUTED : TEXT_PRIMARY);
                return c;
            }
        };
        for (int i = 0; i < columns.length; i++) {
            nodeTable.getColumnModel().getColumn(i).setCellRenderer(paddedRenderer);
        }

        // Net Power & 24h Avg color-coded right-aligned renderer
        DefaultTableCellRenderer powerRenderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable tbl, Object val, boolean isSel, boolean hasFocus, int row, int col) {
                JLabel c = (JLabel) super.getTableCellRendererComponent(tbl, val, isSel, hasFocus, row, col);
                String text = val != null ? val.toString() : "";
                c.setBorder(new EmptyBorder(0, 10, 0, 10));
                c.setHorizontalAlignment(SwingConstants.RIGHT);
                c.setFont(new Font("SansSerif", col == 3 ? Font.BOLD : Font.PLAIN, 12));
                c.setForeground(text.startsWith("+") ? ACCENT_GREEN : ACCENT_AMBER);
                c.setBackground(isSel ? new Color(30, 41, 59) : SURFACE_ALT);
                return c;
            }
        };
        nodeTable.getColumnModel().getColumn(3).setCellRenderer(powerRenderer);
        nodeTable.getColumnModel().getColumn(4).setCellRenderer(powerRenderer);

        // Wallet right-aligned
        DefaultTableCellRenderer walletRenderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable tbl, Object val, boolean isSel, boolean hasFocus, int row, int col) {
                JLabel c = (JLabel) super.getTableCellRendererComponent(tbl, val, isSel, hasFocus, row, col);
                c.setBorder(new EmptyBorder(0, 10, 0, 10));
                c.setHorizontalAlignment(SwingConstants.RIGHT);
                c.setBackground(isSel ? new Color(30, 41, 59) : SURFACE_ALT);
                c.setForeground(TEXT_PRIMARY);
                return c;
            }
        };
        nodeTable.getColumnModel().getColumn(5).setCellRenderer(walletRenderer);

        // Status pill renderer
        nodeTable.getColumnModel().getColumn(6).setCellRenderer((tbl, val, isSel, hasFocus, row, col) -> {
            String status = val != null ? val.toString() : "";
            Color pillColor = status.startsWith("ONLINE") ? ACCENT_GREEN
                    : status.startsWith("SHEDDING") ? ACCENT_AMBER : ACCENT_RED;
            JPanel cell = new JPanel(new GridBagLayout());
            cell.setBackground(isSel ? new Color(30, 41, 59) : SURFACE_ALT);
            PillLabel pill = new PillLabel(status, pillColor);
            pill.setFont(new Font("SansSerif", Font.BOLD, 10));
            cell.add(pill);
            return cell;
        });

        nodeTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && nodeTable.getSelectedRow() != -1) {
                    String nodeId = (String) nodeTableModel.getValueAt(nodeTable.getSelectedRow(), 0);
                    openNodeInspector(nodeId);
                }
            }
        });

        JScrollPane scroll = new JScrollPane(nodeTable);
        scroll.getViewport().setBackground(SURFACE_ALT);
        scroll.setBorder(BorderFactory.createLineBorder(BORDER_COLOR));
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildOrderBookPanel() {
        RoundedPanel panel = new RoundedPanel(SURFACE, BORDER_COLOR, 12);
        panel.setLayout(new BorderLayout(0, 8));
        panel.setPreferredSize(new Dimension(410, 200));
        panel.setBorder(new EmptyBorder(12, 16, 12, 16));

        JPanel topBar = new JPanel(new BorderLayout(8, 0));
        topBar.setOpaque(false);
        JLabel title = new JLabel("Order Book (PriorityQueue) ");
        title.setFont(new Font("SansSerif", Font.BOLD, 13));
        title.setForeground(TEXT_PRIMARY);
        orderBookModePill = new PillLabel("LAST CYCLE", ACCENT_CYAN);
        topBar.add(title, BorderLayout.WEST);
        topBar.add(orderBookModePill, BorderLayout.EAST);
        panel.add(topBar, BorderLayout.NORTH);

        JPanel columns = new JPanel(new GridLayout(1, 2, 10, 0));
        columns.setOpaque(false);

        buyBookPane = createOrderBookPane();
        sellBookPane = createOrderBookPane();

        columns.add(wrapOrderBookColumn("BUY (Max-Heap)", ACCENT_GREEN, buyBookPane));
        columns.add(wrapOrderBookColumn("SELL (Min-Heap)", ACCENT_AMBER, sellBookPane));
        panel.add(columns, BorderLayout.CENTER);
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

    private JPanel buildTradeLogPanel() {
        RoundedPanel panel = new RoundedPanel(SURFACE, BORDER_COLOR, 12);
        panel.setLayout(new BorderLayout(0, 10));
        panel.setBorder(new EmptyBorder(14, 16, 14, 16));

        JPanel topBar = new JPanel(new BorderLayout(8, 0));
        topBar.setOpaque(false);
        JLabel title = new JLabel("Live Activity");
        title.setFont(new Font("SansSerif", Font.BOLD, 14));
        title.setForeground(TEXT_PRIMARY);
        title.setBorder(new EmptyBorder(0, 0, 0, 8));

        JComboBox<String> logFilter = createStyledCombo(new String[]{"All Events", "Trades Only", "Alerts Only"});
        logFilter.addActionListener(e -> {
            int idx = logFilter.getSelectedIndex();
            currentLogFilter = idx == 1 ? "TRADE" : (idx == 2 ? "ALERT" : "ALL");
            rebuildLogDisplay();
        });

        topBar.add(title, BorderLayout.WEST);
        topBar.add(logFilter, BorderLayout.EAST);
        panel.add(topBar, BorderLayout.NORTH);

        logPane = new JTextPane();
        logPane.setEditable(false);
        logPane.setBackground(SURFACE_ALT);
        logPane.setFont(new Font("SansSerif", Font.PLAIN, 12));
        logPane.setBorder(new EmptyBorder(10, 12, 10, 12));
        logDoc = logPane.getStyledDocument();
        appendLog("System ready. Press '+1 Hour' or 'Auto-Run' to start.", TEXT_MUTED, "INFO");

        JScrollPane scroll = new JScrollPane(logPane);
        scroll.getViewport().setBackground(SURFACE_ALT);
        scroll.setBorder(BorderFactory.createLineBorder(BORDER_COLOR));
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildControlBar() {
        RoundedPanel container = new RoundedPanel(SURFACE, BORDER_COLOR, 12);
        container.setLayout(new BorderLayout(12, 0));
        container.setBorder(new EmptyBorder(10, 16, 10, 16));

        // Left: Playback
        JPanel leftControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        leftControls.setOpaque(false);

        ModernButton stepBtn = new ModernButton("⏭ Step +1h (S)", ACCENT_GREEN, BG_DARK, null);
        stepBtn.setToolTipText("Advance simulation by 1 hour (Shortcut: S)");
        stepBtn.addActionListener(e -> handleStepHour());

        autoPlayBtn = new ModernButton("▶ Auto-Run (Space)", ACCENT_CYAN, BG_DARK, null);
        autoPlayBtn.setToolTipText("Toggle 24h auto-play simulation (Shortcut: Space)");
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

        // Right: Scenarios
        JPanel rightControls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        rightControls.setOpaque(false);

        JLabel scenLabel = new JLabel("Scenarios:");
        scenLabel.setFont(new Font("SansSerif", Font.BOLD, 11));
        scenLabel.setForeground(TEXT_MUTED);

        ModernButton heatwaveBtn = new ModernButton("🔥 Heatwave", ACCENT_RED, TEXT_PRIMARY, null);
        heatwaveBtn.setToolTipText("Doubles AC load to trigger Brownout Observer");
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
        cloudBtn.setToolTipText("Drops solar irradiance to 15%");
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
        eveningBtn.setToolTipText("Jumps to 19:00 evening peak demand");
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

    private void openNodeInspector(String nodeId) {
        GridNode target = controller.getSubstation().getConnectedNodes().stream()
                .filter(n -> n.getNodeId().equals(nodeId))
                .findFirst().orElse(null);
        if (target == null) return;

        JDialog dialog = new JDialog(this, "Node Inspector — " + target.getNodeId(), true);
        dialog.setSize(470, 410);
        dialog.setLocationRelativeTo(this);
        dialog.getContentPane().setBackground(BG_DARK);
        dialog.setLayout(new BorderLayout(12, 12));
        ((JPanel) dialog.getContentPane()).setBorder(new EmptyBorder(16, 16, 16, 16));

        // Header info card
        RoundedPanel infoCard = new RoundedPanel(SURFACE, BORDER_COLOR, 10);
        infoCard.setLayout(new GridLayout(3, 2, 8, 4));
        infoCard.setBorder(new EmptyBorder(10, 12, 10, 12));
        infoCard.add(createFormLabel("Node: " + target.getNodeId()));
        infoCard.add(createFormLabel("Owner: " + target.getOwnerName()));
        infoCard.add(createFormLabel("Status: " + (target.isOnline() ? "ONLINE" : "OFFLINE")));
        infoCard.add(createFormLabel(String.format("Wallet: $%.2f", target.getWalletBalance())));
        infoCard.add(createFormLabel(String.format("Net Power: %+.2f kW", target.calculateNetEnergyKw())));
        dialog.add(infoCard, BorderLayout.NORTH);

        // Interactive center panel
        RoundedPanel centerPanel = new RoundedPanel(SURFACE_ALT, BORDER_COLOR, 10);
        centerPanel.setLayout(new BorderLayout(8, 8));
        centerPanel.setBorder(new EmptyBorder(12, 12, 12, 12));

        if (target instanceof ResidentialConsumerNode home) {
            JLabel hdr = new JLabel("Appliances (Click to toggle ON/OFF live)");
            hdr.setFont(new Font("SansSerif", Font.BOLD, 12));
            hdr.setForeground(ACCENT_CYAN);
            centerPanel.add(hdr, BorderLayout.NORTH);

            JPanel list = new JPanel();
            list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
            list.setOpaque(false);
            for (Appliance a : home.getAppliances()) {
                String tag = a.isEssential() ? "ESSENTIAL" : "SHEDDABLE";
                JCheckBox cb = new JCheckBox(String.format("%s  (%.1f kW · %s)", a.getName(), a.getRatedPowerKw(), tag), a.isActive());
                cb.setOpaque(false);
                cb.setForeground(a.isActive() ? TEXT_PRIMARY : ACCENT_AMBER);
                cb.setFont(new Font("SansSerif", Font.PLAIN, 12));
                cb.addActionListener(ev -> {
                    a.setActive(cb.isSelected());
                    cb.setForeground(cb.isSelected() ? TEXT_PRIMARY : ACCENT_AMBER);
                    controller.getMonitor().evaluateGridHealth(
                            controller.getSubstation().getTotalSupplyKw(),
                            controller.getSubstation().getTotalDemandKw());
                    appendLog("🎛 " + target.getNodeId() + " " + a.getName() + " → " + (cb.isSelected() ? "ON" : "OFF"), ACCENT_CYAN, "INFO");
                    refreshDashboard();
                });
                list.add(cb);
                list.add(Box.createVerticalStrut(4));
            }
            JScrollPane sp = new JScrollPane(list);
            sp.getViewport().setBackground(SURFACE_ALT);
            sp.setBorder(null);
            centerPanel.add(sp, BorderLayout.CENTER);
        } else if (target instanceof BatteryStorageNode bat) {
            double pct = (bat.getCurrentChargeKwh() / bat.getCapacityKwh()) * 100.0;
            JLabel hdr = new JLabel(String.format("Battery State of Charge: %.1f / %.1f kWh (%.0f%%)",
                    bat.getCurrentChargeKwh(), bat.getCapacityKwh(), pct));
            hdr.setFont(new Font("SansSerif", Font.BOLD, 12));
            hdr.setForeground(ACCENT_CYAN);
            SmoothProgressBar socBar = new SmoothProgressBar(ACCENT_GREEN);
            socBar.setValue((int) Math.round(pct * 1.5));
            centerPanel.add(hdr, BorderLayout.NORTH);
            centerPanel.add(socBar, BorderLayout.CENTER);
        } else if (target instanceof SolarProducerNode solar) {
            JLabel hdr = new JLabel(String.format("Solar Panel Area: %.1f m² (Irradiance: %.0f%%)",
                    solar.getPanelAreaSqM(), solar.getSolarIrradiance() * 100));
            hdr.setFont(new Font("SansSerif", Font.PLAIN, 12));
            hdr.setForeground(TEXT_PRIMARY);
            centerPanel.add(hdr, BorderLayout.NORTH);
        }
        dialog.add(centerPanel, BorderLayout.CENTER);

        // Footer actions: Toggle Online + Remove Node
        JPanel footer = new JPanel(new GridLayout(1, 2, 10, 0));
        footer.setOpaque(false);

        ModernButton toggleOnlineBtn = new ModernButton(
                target.isOnline() ? "Disconnect (Offline)" : "Reconnect (Online)",
                target.isOnline() ? ACCENT_AMBER : ACCENT_GREEN,
                BG_DARK,
                null
        );
        toggleOnlineBtn.addActionListener(e -> {
            target.setOnline(!target.isOnline());
            appendLog("🔌 " + target.getNodeId() + " set to " + (target.isOnline() ? "ONLINE" : "OFFLINE"), ACCENT_AMBER, "ALERT");
            refreshDashboard();
            dialog.dispose();
        });

        ModernButton removeBtn = new ModernButton("Remove Node", ACCENT_RED, TEXT_PRIMARY, null);
        removeBtn.addActionListener(e -> {
            controller.removeNode(target.getNodeId());
            appendLog("🗑 Removed node " + target.getNodeId() + " (" + target.getOwnerName() + ")", ACCENT_RED, "ALERT");
            refreshDashboard();
            dialog.dispose();
        });

        footer.add(toggleOnlineBtn);
        footer.add(removeBtn);
        dialog.add(footer, BorderLayout.SOUTH);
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
            JOptionPane.showMessageDialog(this, "Report exported to:\n" + chooser.getSelectedFile().getAbsolutePath(),
                    "Export Successful", JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Export failed: " + ex.getMessage(), "Export Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openAddNodeDialog() {
        JDialog dialog = new JDialog(this, "Connect New Microgrid Node", true);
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
        solarPill.setText(String.format("☀ Solar %.0f%%", controller.getClock().getCurrentSolarIrradiance() * 100));

        double freq = mon.getCurrentFrequencyHz();
        freqValueLabel.setText(String.format("%.2f Hz", freq));

        Color freqColor = switch (mon.getStatus()) {
            case NORMAL -> ACCENT_GREEN;
            case WARNING -> ACCENT_AMBER;
            case CRITICAL_STRESS -> ACCENT_RED;
        };
        String freqDesc = switch (mon.getStatus()) {
            case NORMAL -> "● Normal — All appliances online";
            case WARNING -> "● Warning — Grid under strain";
            case CRITICAL_STRESS -> "● Critical — Load shedding active";
        };
        freqValueLabel.setForeground(freqColor);
        freqStatusLabel.setText(freqDesc);
        freqStatusLabel.setForeground(freqColor);

        supplyValueLabel.setText(String.format("%.2f kW", supply));
        demandValueLabel.setText(String.format("%.2f kW", demand));
        priceValueLabel.setText(String.format("$%.2f / kWh", price));
        priceStrategySubLabel.setText(String.format("%s · %d trades (%.1f kWh)",
                controller.getMarketEngine().getPricingStrategy().getName(),
                controller.getMarketEngine().getTotalTradesCleared(),
                controller.getMarketEngine().getTotalVolumeKwh()));

        supplyBar.setValue((int) Math.min(150, supply));
        demandBar.setValue((int) Math.min(150, demand));

        String query = searchField != null ? searchField.getText().trim().toLowerCase() : "";
        String typeFilter = typeFilterCombo != null ? (String) typeFilterCombo.getSelectedItem() : "All Types";

        nodeTableModel.setRowCount(0);
        for (GridNode node : sub.getConnectedNodes()) {
            String typeLabel = node instanceof SolarProducerNode ? "Solar Producer"
                    : node instanceof BatteryStorageNode ? "Battery Bank" : "Residential";

            if (!"All Types".equals(typeFilter) && !typeLabel.equals(typeFilter)) continue;
            if (!query.isEmpty() && !node.getOwnerName().toLowerCase().contains(query)
                    && !node.getNodeId().toLowerCase().contains(query)) continue;

            double netKw = node.isOnline() ? node.calculateNetEnergyKw() : 0.0;
            double avgKw = controller.getTelemetryBuffer().getRollingAverage(node.getNodeId());
            String statusText = !node.isOnline() ? "OFFLINE" : "ONLINE";
            if (node.isOnline() && node instanceof ResidentialConsumerNode home) {
                long shedCount = home.getAppliances().stream().filter(a -> !a.isActive()).count();
                if (shedCount > 0) statusText = "SHEDDING (" + shedCount + ")";
            }

            nodeTableModel.addRow(new Object[]{
                    node.getNodeId(),
                    node.getOwnerName(),
                    typeLabel,
                    String.format("%+.2f kW", netKw),
                    String.format("%+.2f kW", avgKw),
                    String.format("$%.2f", node.getWalletBalance()),
                    statusText
            });
        }

        refreshOrderBookTicker();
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
            sb.append(String.format("%-8s $%.2f  %.1fkW%n", o.getNodeId(), o.getPricePerKwh(), o.getQuantityKwh()));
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

    // ==================== CUSTOM SMOOTH UI COMPONENTS ====================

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
            if (bgColor != null) {
                g2.setColor(bgColor);
                g2.fill(shape);
            }
            if (borderColor != null) {
                g2.setColor(borderColor);
                g2.draw(shape);
            }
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
            setBorder(new EmptyBorder(8, 14, 8, 14));
            setCursor(new Cursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hovered = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hovered = false; repaint(); }
            });
        }

        public void setBaseColor(Color c) {
            this.baseColor = c;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color fill = hovered ? baseColor.brighter() : baseColor;
            g2.setColor(fill);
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
            setPreferredSize(new Dimension(100, 6));
        }

        public void setValue(int v) {
            this.value = Math.max(0, Math.min(150, v));
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(SURFACE_ALT);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
            int fillW = (int) ((value / 150.0) * getWidth());
            if (fillW > 0) {
                g2.setColor(accent);
                g2.fillRoundRect(0, 0, Math.max(fillW, getHeight()), getHeight(), getHeight(), getHeight());
            }
            g2.dispose();
        }
    }

    private static class PlaceholderTextField extends JTextField {
        private final String placeholder;

        public PlaceholderTextField(String placeholder, int cols) {
            super(cols);
            this.placeholder = placeholder;
            setBackground(SURFACE_ALT);
            setForeground(TEXT_PRIMARY);
            setCaretColor(TEXT_PRIMARY);
            setFont(new Font("SansSerif", Font.PLAIN, 12));
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(BORDER_COLOR),
                    new EmptyBorder(5, 8, 5, 8)
            ));
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (getText().isEmpty() && !isFocusOwner()) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g2.setColor(TEXT_MUTED);
                g2.setFont(getFont());
                Insets ins = getInsets();
                g2.drawString(placeholder, ins.left, getHeight() / 2 + g2.getFontMetrics().getAscent() / 2 - 2);
                g2.dispose();
            }
        }
    }

    // Smooth Anti-Aliased Trend Chart with Interactive Hover Tooltip
    private static class PowerTrendChartPanel extends RoundedPanel {
        private final LinkedList<String> timeHistory = new LinkedList<>();
        private final LinkedList<Double> supplyHistory = new LinkedList<>();
        private final LinkedList<Double> demandHistory = new LinkedList<>();
        private static final int MAX_POINTS = 24;
        private int hoverIndex = -1;

        public PowerTrendChartPanel() {
            super(SURFACE, BORDER_COLOR, 12);
            setPreferredSize(new Dimension(600, 135));
            addMouseMotionListener(new MouseMotionAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    updateHover(e.getX());
                }
            });
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseExited(MouseEvent e) {
                    hoverIndex = -1;
                    repaint();
                }
            });
        }

        private void updateHover(int mouseX) {
            int padX = 26;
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

            g2.setColor(TEXT_PRIMARY);
            g2.setFont(new Font("SansSerif", Font.BOLD, 13));
            g2.drawString("24-Hour Supply vs. Demand", 16, 24);

            // Legend
            g2.setFont(new Font("SansSerif", Font.BOLD, 11));
            g2.setColor(ACCENT_CYAN);
            g2.fillOval(getWidth() - 185, 14, 8, 8);
            g2.drawString("Supply (kW)", getWidth() - 172, 22);

            g2.setColor(ACCENT_AMBER);
            g2.fillOval(getWidth() - 95, 14, 8, 8);
            g2.drawString("Demand (kW)", getWidth() - 82, 22);

            int padX = 18, padTop = 36, padBottom = 16;
            int w = getWidth() - (padX * 2);
            int h = getHeight() - padTop - padBottom;

            g2.setColor(SURFACE_ALT);
            g2.fillRoundRect(padX, padTop, w, h, 8, 8);
            g2.setColor(BORDER_COLOR);
            g2.drawRoundRect(padX, padTop, w, h, 8, 8);

            // Subtle horizontal gridlines
            g2.setColor(new Color(50, 65, 88, 70));
            for (int i = 1; i <= 3; i++) {
                int gy = padTop + (h * i) / 4;
                g2.drawLine(padX + 1, gy, padX + w - 1, gy);
            }

            if (supplyHistory.size() >= 2) {
                double maxVal = 40.0;
                for (double v : supplyHistory) maxVal = Math.max(maxVal, v * 1.15);
                for (double v : demandHistory) maxVal = Math.max(maxVal, v * 1.15);

                int px = padX + 8, py = padTop + 6, pw = w - 16, ph = h - 12;
                drawSeries(g2, supplyHistory, ACCENT_CYAN, px, py, pw, ph, maxVal);
                drawSeries(g2, demandHistory, ACCENT_AMBER, px, py, pw, ph, maxVal);

                if (hoverIndex >= 0 && hoverIndex < supplyHistory.size()) {
                    int hx = px + Math.round((hoverIndex * (float) pw) / (MAX_POINTS - 1));
                    g2.setColor(new Color(248, 250, 252, 80));
                    g2.setStroke(new BasicStroke(1f));
                    g2.drawLine(hx, padTop + 2, hx, padTop + h - 2);

                    String tip = String.format("%s | S: %.1f kW | D: %.1f kW",
                            timeHistory.get(hoverIndex), supplyHistory.get(hoverIndex), demandHistory.get(hoverIndex));
                    g2.setFont(new Font("SansSerif", Font.BOLD, 11));
                    int tw = g2.getFontMetrics().stringWidth(tip) + 16;
                    int tx = Math.min(getWidth() - tw - 20, Math.max(padX + 4, hx - tw / 2));
                    int ty = padTop + 6;
                    g2.setColor(BG_DARK);
                    g2.fillRoundRect(tx, ty, tw, 22, 6, 6);
                    g2.setColor(BORDER_COLOR);
                    g2.drawRoundRect(tx, ty, tw, 22, 6, 6);
                    g2.setColor(TEXT_PRIMARY);
                    g2.drawString(tip, tx + 8, ty + 15);
                }
            }
            g2.dispose();
        }

        private void drawSeries(Graphics2D g2, List<Double> data, Color color, int x0, int y0, int w, int h, double maxVal) {
            int n = data.size();
            Path2D.Float line = new Path2D.Float();
            Path2D.Float area = new Path2D.Float();
            for (int i = 0; i < n; i++) {
                float x = x0 + (i * (float) w) / (MAX_POINTS - 1);
                float y = y0 + h - (float) ((data.get(i) / maxVal) * h);
                if (i == 0) {
                    line.moveTo(x, y);
                    area.moveTo(x, y0 + h);
                    area.lineTo(x, y);
                } else {
                    line.lineTo(x, y);
                    area.lineTo(x, y);
                }
                if (i == n - 1) {
                    area.lineTo(x, y0 + h);
                    area.closePath();
                }
            }
            g2.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 30));
            g2.fill(area);

            g2.setColor(color);
            g2.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(line);
        }
    }
}
