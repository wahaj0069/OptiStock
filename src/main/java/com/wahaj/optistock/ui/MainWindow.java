
package com.wahaj.optistock.ui;

import com.wahaj.optistock.model.ReplenishmentRequest;
import com.wahaj.optistock.model.Stock;
import com.wahaj.optistock.service.InventoryService;
import com.wahaj.optistock.service.NetworkService;
import com.wahaj.optistock.service.ReplenishmentService;
import com.wahaj.optistock.service.StockService;
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;

public class MainWindow extends JFrame {

    private static final Color NAVY = new Color(18, 37, 57);
    private static final Color DARK = new Color(27, 47, 67);
    private static final Color GREEN = new Color(0, 159, 112);
    private static final Color PALE_GREEN = new Color(232, 248, 241);
    private static final Color BACKGROUND = new Color(245, 248, 251);
    private static final Color TEXT = new Color(32, 51, 72);
    private static final Color MUTED = new Color(108, 127, 146);
    private static final Color BORDER = new Color(222, 231, 237);

    private final Map<String, String[]> sections = new LinkedHashMap<>();
    private final Map<String, JButton> sectionButtons = new LinkedHashMap<>();
    private final Map<String, JButton> tabButtons = new LinkedHashMap<>();
    private final Map<String, JComponent> pages = new LinkedHashMap<>();
    private final CardLayout pageLayout = new CardLayout();
    private final JPanel pageContainer = new JPanel(pageLayout);
    private final JPanel tabs = new JPanel(new GridLayout(1, 0, 8, 0));
    private final JLabel heading = new JLabel();
    private final JLabel breadcrumb = new JLabel();
    private final JLabel status = new JLabel("");
    private final Map<String, JLabel> metricLabels = new LinkedHashMap<>();

    private final DefaultTableModel activityModel =
            dashboardModel("Time", "Request", "Store", "Status");

    private final DefaultTableModel alertModel =
            dashboardModel("Product", "Location", "Stock", "Minimum");

    private final DefaultTableModel networkModel =
            dashboardModel("Location", "Type", "Stock Units");

    private final JLabel alertCount =
            makeLabel("", 11, Font.PLAIN, MUTED);

    private final ChartDrawing allocationChart = new ChartDrawing();

    private List<List<Object>> lastActivity = List.of();
    private List<List<Object>> lastAlerts = List.of();
    private List<List<Object>> lastNetwork = List.of();

    private String selectedSection = "Overview";
    private String selectedPage = "Dashboard";

    public MainWindow() {
        sections.put("Overview",
                new String[]{"Dashboard", "Products & Inventory"});

        sections.put("Distribution Network",
                new String[]{"Retail Stores", "Distribution Centres", "Stock Levels"});

        sections.put("Optimisation",
                new String[]{"Replenishment Requests", "Stock Allocation", "Search & Ranking"});

        sections.put("Intelligence",
                new String[]{"Demand Analytics", "Live Simulation", "Performance Testing"});

        sections.put("System",
                new String[]{"Data & Reports"});

        setTitle("OptiStock | Retail Distribution & Stock Optimisation");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setIconImage(createAppIcon());

        Rectangle available =
                GraphicsEnvironment.getLocalGraphicsEnvironment()
                        .getMaximumWindowBounds();

        int width = Math.min(1320, Math.max(1, available.width - 24));
        int height = Math.min(850, Math.max(1, available.height - 24));

        setSize(width, height);
        setMinimumSize(new Dimension(
                Math.min(width, 940),
                Math.min(height, 600)
        ));

        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout());

        root.add(createSidebar(), BorderLayout.WEST);
        root.add(createWorkspace(), BorderLayout.CENTER);
        root.add(createFooter(), BorderLayout.SOUTH);

        setContentPane(root);

        registerPage("Overview", "Dashboard", createDashboard());
        showSection("Overview");
    }

    public void registerPage(String section, String pageName, JComponent page) {
        if (!sections.containsKey(section) || page == null) {
            throw new IllegalArgumentException("Invalid section or screen");
        }

        boolean exists = false;

        for (String name : sections.get(section)) {
            if (name.equals(pageName)) {
                exists = true;
                break;
            }
        }

        if (!exists) {
            throw new IllegalArgumentException("Unknown screen: " + pageName);
        }

        String key = section + ":" + pageName;

        prepareTables(page);

        WorkspacePage surface =
                new WorkspacePage(page, pageName.equals("Dashboard"));

        JScrollPane frame = new JScrollPane(surface);
        frame.setBorder(null);
        frame.getViewport().setBackground(BACKGROUND);
        frame.getVerticalScrollBar().setUnitIncrement(20);
        frame.getHorizontalScrollBar().setUnitIncrement(20);

        JComponent old = pages.put(key, frame);

        if (old != null) {
            pageContainer.remove(old);
        }

        pageContainer.add(frame, key);
        pageContainer.revalidate();
        pageContainer.repaint();

        if (selectedSection.equals(section) && selectedPage.equals(pageName)) {
            pageLayout.show(pageContainer, key);
        }
    }

    public void showSection(String name) {
        if (!sections.containsKey(name)) {
            return;
        }

        selectedSection = name;

        for (Map.Entry<String, JButton> item : sectionButtons.entrySet()) {
            boolean active = item.getKey().equals(name);

            item.getValue().setBackground(active ? GREEN : NAVY);

            item.getValue().setForeground(
                    active ? Color.WHITE : new Color(210, 225, 234)
            );
        }

        tabs.removeAll();
        tabButtons.clear();

        for (String page : sections.get(name)) {
            JButton button = createTab(page);
            button.addActionListener(e -> showPage(page));

            tabButtons.put(page, button);
            tabs.add(button);
        }

        tabs.revalidate();
        tabs.repaint();

        showPage(sections.get(name)[0]);
    }

    public void showPage(String name) {
        boolean found = false;

        for (String page : sections.get(selectedSection)) {
            if (page.equals(name)) {
                found = true;
                break;
            }
        }

        if (!found) {
            return;
        }

        selectedPage = name;

        String key = selectedSection + ":" + name;

        if (!pages.containsKey(key)) {
            registerPage(selectedSection, name, createEmptyPage(name));
        }

        pageLayout.show(pageContainer, key);

        heading.setText(name.equals("Dashboard") ? "Control Centre" : name);
        breadcrumb.setText(selectedSection + "  /  " + name);

        for (Map.Entry<String, JButton> item : tabButtons.entrySet()) {
            boolean active = item.getKey().equals(name);

            JButton tab = item.getValue();

            tab.setBackground(active ? PALE_GREEN : Color.WHITE);

            tab.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(
                            active ? GREEN : BORDER,
                            active ? 2 : 1
                    ),
                    new EmptyBorder(6, 8, 6, 8)
            ));
        }
    }

    public void setStatus(String message) {
        status.setText(
                message == null || message.isBlank() ? "Ready" : message
        );
    }

    public void setDashboardCount(String metric, int value) {
        JLabel display = metricLabels.get(metric);

        if (display != null) {
            display.setText(String.valueOf(value));
        }
    }

    private static class WorkspacePage extends JPanel implements Scrollable {

        private final JComponent page;
        private final boolean dashboard;

        WorkspacePage(JComponent page, boolean dashboard) {
            super(new BorderLayout());

            this.page = page;
            this.dashboard = dashboard;

            setOpaque(false);
            add(page, BorderLayout.CENTER);
        }

        private int contentWidth() {
            return dashboard ? 740 : 760;
        }

        private int contentHeight() {
            if (dashboard) {
                return 440;
            }

            int height = page instanceof DataReportsPage ? 215 : 235;

            if (page.getLayout() instanceof BorderLayout border) {
                for (String position :
                        new String[]{BorderLayout.NORTH, BorderLayout.SOUTH}) {

                    Component component =
                            border.getLayoutComponent(position);

                    if (component != null && component.isVisible()) {
                        height += component.getPreferredSize().height
                                + border.getVgap();
                    }
                }
            }

            return Math.max(355, height);
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(contentWidth(), contentHeight());
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return getParent() instanceof JViewport vp
                    && vp.getWidth() >= contentWidth();
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return getParent() instanceof JViewport vp
                    && vp.getHeight() >= contentHeight();
        }

        @Override
        public int getScrollableUnitIncrement(
                Rectangle r, int orientation, int direction) {
            return 20;
        }

        @Override
        public int getScrollableBlockIncrement(
                Rectangle r, int orientation, int direction) {
            return Math.max(
                    20,
                    (orientation == SwingConstants.VERTICAL
                            ? r.height : r.width) - 30
            );
        }
    }

    private static void prepareTables(Component component) {
        if (component instanceof JTable table) {
            table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);

            javax.swing.table.TableColumnModel columns =
                    table.getColumnModel();

            int[] widths = new int[columns.getColumnCount()];

            for (int i = 0; i < widths.length; i++) {
                javax.swing.table.TableColumn column =
                        columns.getColumn(i);

                int headerWidth = table.getTableHeader()
                        .getFontMetrics(table.getTableHeader().getFont())
                        .stringWidth(String.valueOf(column.getHeaderValue())) + 24;

                widths[i] = Math.max(
                        headerWidth,
                        Math.min(240, column.getPreferredWidth())
                );

                column.setMinWidth(headerWidth);
                column.setPreferredWidth(widths[i]);
                column.setWidth(widths[i]);
            }

            if (table.getParent() instanceof JViewport viewport) {
                Runnable resize = () -> {
                    int availableWidth = viewport.getExtentSize().width;
                    int total = java.util.Arrays.stream(widths).sum();

                    if (availableWidth <= 0 || total == 0) {
                        return;
                    }

                    int extra = Math.max(0, availableWidth - total);

                    for (int i = 0; i < widths.length; i++) {
                        int width = widths[i]
                                + extra / widths.length
                                + (i < extra % widths.length ? 1 : 0);

                        columns.getColumn(i).setPreferredWidth(width);
                        columns.getColumn(i).setWidth(width);
                    }
                };

                viewport.addComponentListener(
                        new java.awt.event.ComponentAdapter() {
                            @Override
                            public void componentResized(
                                    java.awt.event.ComponentEvent e) {
                                resize.run();
                            }
                        }
                );
            }
        }

        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                prepareTables(child);
            }
        }
    }

    private JPanel createSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout());

        sidebar.setBackground(NAVY);
        sidebar.setPreferredSize(new Dimension(210, 0));
        sidebar.setBorder(new EmptyBorder(16, 12, 12, 12));

        JPanel upper = new JPanel();
        upper.setOpaque(false);
        upper.setLayout(new BoxLayout(upper, BoxLayout.Y_AXIS));

        JPanel logo = new JPanel(new FlowLayout(FlowLayout.LEFT, 9, 0));
        logo.setOpaque(false);
        logo.setMaximumSize(new Dimension(186, 46));
        logo.setAlignmentX(Component.LEFT_ALIGNMENT);

        logo.add(new JLabel(new CubeIcon(35)));
        logo.add(makeLabel("OptiStock", 23, Font.BOLD, Color.WHITE));

        upper.add(logo);
        upper.add(Box.createVerticalStrut(11));

        upper.add(makeLabel(
                "RETAIL OPERATIONS PLATFORM",
                10,
                Font.BOLD,
                new Color(155, 181, 198)
        ));

        upper.add(Box.createVerticalStrut(16));

        JSeparator separator = new JSeparator();
        separator.setForeground(new Color(62, 82, 99));
        separator.setMaximumSize(new Dimension(215, 2));

        upper.add(separator);
        upper.add(Box.createVerticalStrut(14));

        upper.add(makeLabel(
                "WORKSPACES",
                10,
                Font.BOLD,
                new Color(136, 160, 178)
        ));

        upper.add(Box.createVerticalStrut(12));

        for (String name : sections.keySet()) {
            JButton button = new JButton(
                    name,
                    new GlyphIcon(
                            sectionIcon(name),
                            19,
                            new Color(172, 215, 211)
                    )
            );

            button.setFont(new Font("Segoe UI", Font.BOLD, 13));
            button.setForeground(new Color(210, 225, 234));
            button.setBackground(NAVY);
            button.setOpaque(true);
            button.setHorizontalAlignment(SwingConstants.LEFT);
            button.setIconTextGap(8);
            button.setBorder(new EmptyBorder(10, 9, 10, 5));
            button.setFocusPainted(false);
            button.setAlignmentX(Component.LEFT_ALIGNMENT);
            button.setMaximumSize(new Dimension(186, 41));
            button.setCursor(
                    Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            );

            button.addActionListener(e -> showSection(name));

            upper.add(button);
            upper.add(Box.createVerticalStrut(7));

            sectionButtons.put(name, button);
        }

        sidebar.add(upper, BorderLayout.NORTH);

        JPanel user = new JPanel();
        user.setOpaque(false);
        user.setLayout(new BoxLayout(user, BoxLayout.Y_AXIS));

        user.add(makeLabel(
                "DEVELOPED BY",
                10,
                Font.BOLD,
                new Color(134, 179, 183)
        ));

        user.add(Box.createVerticalStrut(7));

        user.add(makeLabel(
                "Wahaj Ibn E Zahid",
                12,
                Font.BOLD,
                Color.WHITE
        ));

        user.add(Box.createVerticalStrut(5));

        user.add(makeLabel(
                "Student ID: 2511698",
                11,
                Font.PLAIN,
                new Color(166, 188, 203)
        ));

        sidebar.add(user, BorderLayout.SOUTH);

        return sidebar;
    }

    private JPanel createWorkspace() {
        JPanel workspace = new JPanel(new BorderLayout());
        workspace.setBackground(BACKGROUND);

        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(Color.WHITE);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER),
                new EmptyBorder(8, 17, 8, 17)
        ));

        JPanel title = new JPanel();
        title.setOpaque(false);
        title.setLayout(new BoxLayout(title, BoxLayout.Y_AXIS));

        heading.setFont(new Font("Segoe UI", Font.BOLD, 22));
        heading.setForeground(TEXT);
        title.add(heading);

        title.add(Box.createVerticalStrut(4));

        breadcrumb.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        breadcrumb.setForeground(MUTED);
        title.add(breadcrumb);

        header.add(title, BorderLayout.WEST);
        header.add(
                makeLabel(
                        "CPS5001  •  MANAGEMENT SYSTEM",
                        11,
                        Font.BOLD,
                        MUTED
                ),
                BorderLayout.EAST
        );

        workspace.add(header, BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(0, 8));
        body.setBackground(BACKGROUND);
        body.setBorder(new EmptyBorder(9, 13, 9, 13));

        tabs.setOpaque(false);

        JPanel tabArea = new JPanel(new BorderLayout());
        tabArea.setOpaque(false);
        tabArea.add(tabs, BorderLayout.CENTER);

        body.add(tabArea, BorderLayout.NORTH);

        pageContainer.setBackground(BACKGROUND);
        body.add(pageContainer, BorderLayout.CENTER);

        workspace.add(body, BorderLayout.CENTER);

        return workspace;
    }

    private JButton createTab(String name) {
        String detail = switch (name) {
            case "Dashboard" -> "Network overview";
            case "Products & Inventory" -> "Product catalogue";
            case "Retail Stores" -> "Store directory";
            case "Distribution Centres" -> "Warehouses";
            case "Stock Levels" -> "Stock availability";
            case "Replenishment Requests" -> "Urgent requests";
            case "Stock Allocation" -> "Allocation decisions";
            case "Search & Ranking" -> "Algorithms & ranking";
            case "Demand Analytics" -> "Sales and demand";
            case "Live Simulation" -> "Stock movement";
            case "Performance Testing" -> "Algorithm evidence";
            default -> "Files and exports";
        };

        String iconName = switch (name) {
            case "Dashboard" -> "dashboard";
            case "Products & Inventory" -> "box";
            case "Retail Stores" -> "store";
            case "Distribution Centres" -> "warehouse";
            case "Stock Levels" -> "layers";
            case "Replenishment Requests" -> "clipboard";
            case "Stock Allocation" -> "network";
            case "Search & Ranking" -> "search";
            case "Demand Analytics" -> "chart";
            case "Live Simulation" -> "pulse";
            case "Performance Testing" -> "bars";
            default -> "database";
        };

        JButton tab = new JButton(
                "<html><div><b>" + name
                        + "</b><br><span style='font-size:10px;color:#7890A2'>"
                        + detail
                        + "</span></div></html>",
                new GlyphIcon(iconName, 21, GREEN)
        );

        tab.setHorizontalAlignment(SwingConstants.LEFT);
        tab.setIconTextGap(8);
        tab.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        tab.setBackground(Color.WHITE);
        tab.setFocusPainted(false);
        tab.setCursor(
                Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        );
        tab.setPreferredSize(new Dimension(195, 48));

        return tab;
    }

    private JPanel createDashboard() {
        JPanel dashboard = new JPanel(new BorderLayout(0, 8));
        dashboard.setOpaque(false);

        JPanel metrics = new JPanel(new GridLayout(1, 4, 12, 0));
        metrics.setOpaque(false);

        metrics.add(metric("Products", "products", "box"));
        metrics.add(metric("Retail stores", "stores", "store"));
        metrics.add(metric("Distribution centres", "centres", "warehouse"));
        metrics.add(metric("Pending requests", "requests", "clipboard"));

        dashboard.add(metrics, BorderLayout.NORTH);

        JPanel lower = new JPanel(new GridLayout(2, 2, 10, 10));
        lower.setOpaque(false);

        lower.add(networkCard());
        lower.add(activityCard());
        lower.add(alertCard());
        lower.add(performanceCard());

        dashboard.add(lower, BorderLayout.CENTER);

        return dashboard;
    }

    private JPanel metric(String title, String key, String iconName) {
        JPanel card = whiteCard();
        card.setLayout(new BorderLayout(10, 0));

        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER),
                new EmptyBorder(7, 8, 7, 8)
        ));

        JLabel icon = new JLabel(new GlyphIcon(iconName, 23, GREEN));
        icon.setOpaque(true);
        icon.setBackground(PALE_GREEN);
        icon.setBorder(new EmptyBorder(5, 5, 5, 5));

        card.add(icon, BorderLayout.WEST);

        JPanel details = new JPanel();
        details.setOpaque(false);
        details.setLayout(new BoxLayout(details, BoxLayout.Y_AXIS));

        details.add(makeLabel(title, 11, Font.PLAIN, MUTED));
        details.add(Box.createVerticalStrut(4));

        JLabel value = makeLabel("—", 23, Font.BOLD, TEXT);

        details.add(value);
        metricLabels.put(key, value);
        card.add(details, BorderLayout.CENTER);

        return card;
    }

    private JPanel networkCard() {
        JPanel card = whiteCard();
        card.setLayout(new BorderLayout(0, 7));

        card.add(
                panelHeader("Distribution Network", "CURRENT STOCK"),
                BorderLayout.NORTH
        );

        card.add(
                dashboardTable(networkModel),
                BorderLayout.CENTER
        );

        return card;
    }

    private static DefaultTableModel dashboardModel(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    private JScrollPane dashboardTable(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        table.setRowHeight(25);
        table.setShowGrid(false);
        table.setFillsViewportHeight(true);

        table.getTableHeader().setFont(
                new Font("Segoe UI", Font.BOLD, 11)
        );

        table.getTableHeader().setBackground(new Color(239, 245, 247));
        table.getTableHeader().setForeground(TEXT);

        int[] widths;

        if (model == activityModel) {
            widths = new int[]{100, 64, 145, 128};
        } else if (model == networkModel) {
            widths = new int[]{180, 85, 95};
        } else {
            widths = new int[]{124, 85, 65, 80};
        }

        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel()
                    .getColumn(i)
                    .setPreferredWidth(widths[i]);
        }

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(BORDER));
        scroll.getViewport().setBackground(Color.WHITE);

        return scroll;
    }

    private JPanel activityCard() {
        JPanel card = whiteCard();
        card.setLayout(new BorderLayout(0, 7));

        card.add(
                panelHeader("Recent Activity", "REQUESTS"),
                BorderLayout.NORTH
        );

        card.add(
                dashboardTable(activityModel),
                BorderLayout.CENTER
        );

        return card;
    }

    private JPanel alertCard() {
        JPanel card = whiteCard();
        card.setLayout(new BorderLayout(0, 7));

        card.add(
                panelHeader("Inventory Alerts", "LOW STOCK"),
                BorderLayout.NORTH
        );

        card.add(
                dashboardTable(alertModel),
                BorderLayout.CENTER
        );

        card.add(alertCount, BorderLayout.SOUTH);

        return card;
    }

    private JPanel performanceCard() {
        JPanel card = whiteCard();
        card.setLayout(new BorderLayout(0, 5));

        card.add(
                panelHeader("Allocation Performance", "REQUEST COVERAGE"),
                BorderLayout.NORTH
        );

        card.add(allocationChart, BorderLayout.CENTER);

        return card;
    }

    public void updateDashboardDetails(
            InventoryService inventory,
            NetworkService network,
            StockService stock,
            ReplenishmentService requests) {

        var all = requests.getAllRequests();
        var recent = new ArrayList<>(all);

        recent.sort(
                Comparator.comparing(
                        ReplenishmentService.RequestInfo::createdAt
                ).reversed()
        );

        List<List<Object>> activity = new ArrayList<>();
        DateTimeFormatter format =
                DateTimeFormatter.ofPattern("dd MMM HH:mm");

        for (var request : recent) {
            if (activity.size() == 12) {
                break;
            }

            var store = network.findStore(request.storeId());

            String name = store == null
                    ? request.storeId()
                    : store.getName();

            activity.add(List.of(
                    request.createdAt().format(format),
                    request.requestId(),
                    name,
                    request.status().name().replace('_', ' ')
            ));
        }

        if (!activity.equals(lastActivity)) {
            fillDashboardModel(activityModel, activity);
            lastActivity = activity;
        }

        var low = stock.findLowStock();

        low.sort(
                Comparator.comparingInt(Stock::getQuantity)
        );

        List<List<Object>> alerts = new ArrayList<>();

        for (Stock record : low) {
            var product =
                    inventory.findProduct(record.getProductCode());

            String name = product == null
                    ? record.getProductCode()
                    : product.getName();

            alerts.add(List.of(
                    name,
                    record.getLocationId(),
                    record.getQuantity(),
                    record.getMinimumStock()
            ));
        }

        if (!alerts.equals(lastAlerts)) {
            fillDashboardModel(alertModel, alerts);
            lastAlerts = alerts;
        }

        alertCount.setText(
                low.isEmpty()
                        ? "No low-stock alerts"
                        : low.size() + " low-stock records"
        );

        Map<String, Long> centreUnits = new LinkedHashMap<>();
        Map<String, Long> storeUnits = new LinkedHashMap<>();

        for (Stock record : stock.getAllRecords()) {
            if (record.getLocationType()
                    == Stock.LocationType.DISTRIBUTION_CENTRE) {

                centreUnits.merge(
                        record.getLocationId(),
                        (long) record.getQuantity(),
                        Long::sum
                );
            } else {
                storeUnits.merge(
                        record.getLocationId(),
                        (long) record.getQuantity(),
                        Long::sum
                );
            }
        }

        List<List<Object>> locations = new ArrayList<>();

        for (var centre : network.getAllCentres()) {
            locations.add(List.of(
                    centre.getName(),
                    "Centre",
                    centreUnits.getOrDefault(centre.getCentreId(), 0L)
            ));
        }

        for (var store : network.getAllStores()) {
            locations.add(List.of(
                    store.getName(),
                    "Store",
                    storeUnits.getOrDefault(store.getStoreId(), 0L)
            ));
        }

        if (!locations.equals(lastNetwork)) {
            fillDashboardModel(networkModel, locations);
            lastNetwork = locations;
        }

        long allocated = 0;
        long remaining = 0;

        for (var request : all) {
            if (request.status()
                    != ReplenishmentRequest.Status.CANCELLED) {

                allocated += request.allocated();
                remaining += request.remaining();
            }
        }

        allocationChart.update(allocated, remaining);
    }

    private static void fillDashboardModel(
            DefaultTableModel model,
            List<List<Object>> rows) {

        model.setRowCount(0);

        for (List<Object> row : rows) {
            model.addRow(row.toArray());
        }
    }

    private JPanel panelHeader(String title, String note) {
        JPanel row = new JPanel(new BorderLayout());
        row.setOpaque(false);

        row.add(
                makeLabel(title, 15, Font.BOLD, TEXT),
                BorderLayout.WEST
        );

        row.add(
                makeLabel(note, 9, Font.BOLD, MUTED),
                BorderLayout.EAST
        );

        return row;
    }

    private JPanel whiteCard() {
        JPanel card = new JPanel();
        card.setBackground(Color.WHITE);

        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER),
                new EmptyBorder(9, 10, 9, 10)
        ));

        return card;
    }

    private JComponent createEmptyPage(String name) {
        JPanel outer = new JPanel(new BorderLayout());
        outer.setOpaque(false);

        JPanel card = whiteCard();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

        card.add(makeLabel(name, 22, Font.BOLD, TEXT));
        card.add(Box.createVerticalStrut(12));
        card.add(makeLabel("Unavailable", 13, Font.PLAIN, MUTED));

        outer.add(card, BorderLayout.NORTH);

        return outer;
    }

    private JPanel createFooter() {
        JPanel footer = new JPanel(new BorderLayout());
        footer.setBackground(NAVY);
        footer.setPreferredSize(new Dimension(0, 31));
        footer.setBorder(new EmptyBorder(7, 15, 7, 15));

        footer.add(
                makeLabel(
                        "© 2026 Wahaj Ibn E Zahid  |  OptiStock",
                        11,
                        Font.PLAIN,
                        new Color(225, 235, 243)
                ),
                BorderLayout.WEST
        );

        footer.add(status, BorderLayout.CENTER);

        status.setHorizontalAlignment(SwingConstants.CENTER);
        status.setForeground(new Color(146, 211, 193));
        status.setFont(new Font("Segoe UI", Font.PLAIN, 11));

        footer.add(
                makeLabel(
                        "STUDENT ID: 2511698  •  CPS5001",
                        11,
                        Font.PLAIN,
                        new Color(225, 235, 243)
                ),
                BorderLayout.EAST
        );

        return footer;
    }

    private static JLabel makeLabel(
            String value, int size, int style, Color color) {

        JLabel label = new JLabel(value);
        label.setFont(new Font("Segoe UI", style, size));
        label.setForeground(color);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);

        return label;
    }

    private static String sectionIcon(String section) {
        return switch (section) {
            case "Overview" -> "dashboard";
            case "Distribution Network" -> "truck";
            case "Optimisation" -> "network";
            case "Intelligence" -> "chart";
            default -> "database";
        };
    }

    private static Image createAppIcon() {
        BufferedImage image =
                new BufferedImage(48, 48, BufferedImage.TYPE_INT_ARGB);

        Graphics2D g = image.createGraphics();

        new CubeIcon(35).paintIcon(null, g, 3, 3);

        g.dispose();

        return image;
    }

    private static class CubeIcon implements Icon {

        private final int size;

        CubeIcon(int size) {
            this.size = size;
        }

        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }

        @Override
        public void paintIcon(
                Component component,
                Graphics graphics,
                int x,
                int y) {

            Graphics2D g = (Graphics2D) graphics.create();

            g.translate(x, y);
            g.scale(size / 44.0, size / 44.0);

            g.setRenderingHint(
                    RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON
            );

            Path2D top = new Path2D.Double();
            top.moveTo(22, 2);
            top.lineTo(41, 13);
            top.lineTo(22, 24);
            top.lineTo(3, 13);
            top.closePath();

            Path2D left = new Path2D.Double();
            left.moveTo(3, 13);
            left.lineTo(22, 24);
            left.lineTo(22, 42);
            left.lineTo(3, 31);
            left.closePath();

            Path2D right = new Path2D.Double();
            right.moveTo(41, 13);
            right.lineTo(22, 24);
            right.lineTo(22, 42);
            right.lineTo(41, 31);
            right.closePath();

            g.setColor(new Color(57, 216, 161));
            g.fill(top);

            g.setColor(new Color(0, 126, 99));
            g.fill(left);

            g.setColor(new Color(0, 172, 122));
            g.fill(right);

            g.setColor(new Color(16, 89, 78));
            g.setStroke(new BasicStroke(1.8f));

            g.draw(top);
            g.draw(left);
            g.draw(right);

            g.dispose();
        }
    }

    private static class GlyphIcon implements Icon {

        private final String name;
        private final int size;
        private final Color color;

        GlyphIcon(String name, int size, Color color) {
            this.name = name;
            this.size = size;
            this.color = color;
        }

        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }

        @Override
        public void paintIcon(
                Component c,
                Graphics graphics,
                int x,
                int y) {

            Graphics2D g = (Graphics2D) graphics.create();

            g.translate(x, y);
            g.scale(size / 24.0, size / 24.0);

            g.setRenderingHint(
                    RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON
            );

            g.setColor(color);

            g.setStroke(new BasicStroke(
                    2f,
                    BasicStroke.CAP_ROUND,
                    BasicStroke.JOIN_ROUND
            ));

            switch (name) {
                case "dashboard" -> {
                    g.drawRoundRect(2, 2, 8, 8, 2, 2);
                    g.drawRoundRect(14, 2, 8, 8, 2, 2);
                    g.drawRoundRect(2, 14, 8, 8, 2, 2);
                    g.drawRoundRect(14, 14, 8, 8, 2, 2);
                }

                case "truck" -> {
                    g.drawRoundRect(1, 6, 14, 12, 2, 2);
                    g.drawLine(15, 9, 19, 9);
                    g.drawLine(19, 9, 23, 14);
                    g.drawLine(23, 14, 23, 19);
                    g.drawLine(2, 19, 23, 19);
                    g.drawOval(4, 17, 5, 5);
                    g.drawOval(16, 17, 5, 5);
                }

                case "network" -> {
                    g.drawLine(6, 5, 19, 11);
                    g.drawLine(6, 20, 19, 11);
                    g.drawOval(2, 2, 7, 7);
                    g.drawOval(2, 17, 7, 7);
                    g.drawOval(16, 8, 7, 7);
                }

                case "chart", "bars" -> {
                    g.drawRect(3, 14, 4, 8);
                    g.drawRect(10, 9, 4, 13);
                    g.drawRect(17, 3, 4, 19);
                }

                case "store" -> {
                    g.drawRect(4, 10, 16, 12);
                    g.drawLine(3, 10, 6, 4);
                    g.drawLine(6, 4, 18, 4);
                    g.drawLine(18, 4, 21, 10);
                    g.drawLine(3, 10, 21, 10);
                    g.drawRect(10, 15, 5, 7);
                }

                case "warehouse" -> {
                    g.drawLine(2, 10, 12, 3);
                    g.drawLine(12, 3, 22, 10);
                    g.drawRect(4, 10, 16, 12);
                    g.drawRect(9, 15, 6, 7);
                }

                case "box" -> {
                    g.drawLine(12, 2, 22, 7);
                    g.drawLine(22, 7, 12, 12);
                    g.drawLine(12, 12, 2, 7);
                    g.drawLine(2, 7, 2, 18);
                    g.drawLine(2, 18, 12, 23);
                    g.drawLine(12, 23, 22, 18);
                    g.drawLine(22, 18, 22, 7);
                    g.drawLine(12, 12, 12, 23);
                }

                case "clipboard" -> {
                    g.drawRoundRect(4, 4, 16, 19, 2, 2);
                    g.drawRoundRect(8, 2, 8, 5, 2, 2);
                    g.drawLine(8, 12, 16, 12);
                    g.drawLine(8, 17, 16, 17);
                }

                case "search" -> {
                    g.drawOval(2, 2, 14, 14);
                    g.drawLine(15, 15, 22, 22);
                }

                case "pulse" -> {
                    g.drawLine(1, 13, 7, 13);
                    g.drawLine(7, 13, 11, 4);
                    g.drawLine(11, 4, 15, 21);
                    g.drawLine(15, 21, 19, 13);
                    g.drawLine(19, 13, 23, 13);
                }

                case "layers" -> {
                    g.drawRect(3, 5, 18, 5);
                    g.drawRect(3, 12, 18, 5);
                    g.drawRect(3, 19, 18, 3);
                }

                default -> {
                    g.drawOval(2, 2, 20, 6);
                    g.drawLine(2, 5, 2, 19);
                    g.drawLine(22, 5, 22, 19);
                    g.drawArc(2, 15, 20, 8, 180, 180);
                    g.drawArc(2, 8, 20, 8, 180, 180);
                }
            }

            g.dispose();
        }
    }

    private static class ChartDrawing extends JPanel {

        private long allocated;
        private long remaining;

        ChartDrawing() {
            setOpaque(false);
        }

        void update(long allocated, long remaining) {
            if (this.allocated == allocated
                    && this.remaining == remaining) {
                return;
            }

            this.allocated = allocated;
            this.remaining = remaining;

            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);

            Graphics2D g = (Graphics2D) graphics.create();

            g.setRenderingHint(
                    RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON
            );

            long total = allocated + remaining;

            int width = Math.max(1, getWidth() - 24);
            int y = Math.max(32, getHeight() / 2 - 3);

            int filled = total == 0
                    ? 0
                    : (int) Math.round(
                            width * (double) allocated / total
                    );

            g.setColor(TEXT);
            g.setFont(new Font("Segoe UI", Font.BOLD, 22));

            g.drawString(
                    total == 0
                            ? "—"
                            : String.format(
                                    java.util.Locale.UK,
                                    "%.1f%%",
                                    allocated * 100.0 / total
                            ),
                    12,
                    26
            );

            g.setColor(new Color(229, 237, 241));
            g.fillRoundRect(12, y, width, 15, 7, 7);

            g.setColor(GREEN);

            if (filled > 0) {
                g.fillRoundRect(12, y, filled, 15, 7, 7);
            }

            g.setFont(new Font("Segoe UI", Font.PLAIN, 11));
            g.setColor(TEXT);

            g.drawString(
                    "Allocated: " + allocated
                            + "   |   Outstanding: " + remaining,
                    12,
                    Math.min(getHeight() - 5, y + 32)
            );

            g.dispose();
        }
    }
}
