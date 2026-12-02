
package com.wahaj.optistock.ui;

import com.wahaj.optistock.algorithm.SearchRankingAlgorithm;
import com.wahaj.optistock.algorithm.SearchRankingAlgorithm.ProductDemand;
import com.wahaj.optistock.algorithm.SearchRankingAlgorithm.StoreNeed;
import com.wahaj.optistock.model.DistributionCentre;
import com.wahaj.optistock.model.Product;
import com.wahaj.optistock.model.Stock;
import com.wahaj.optistock.model.Store;
import com.wahaj.optistock.service.InventoryService;
import com.wahaj.optistock.service.NetworkService;
import com.wahaj.optistock.service.ReplenishmentService;
import com.wahaj.optistock.service.StockService;
import java.awt.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;

public class SearchRankingPage extends JPanel {

    private final Color green = new Color(0, 159, 112);
    private final Color navy = new Color(18, 37, 57);
    private final Color background = new Color(245, 248, 251);
    private final Color ink = new Color(32, 51, 72);
    private final Color muted = new Color(108, 127, 146);
    private final Color border = new Color(222, 231, 237);

    private final InventoryService inventory;
    private final NetworkService network;
    private final StockService stock;
    private final ReplenishmentService requests;
    private final SearchRankingAlgorithm algorithm = new SearchRankingAlgorithm();

    private final CardLayout viewLayout = new CardLayout();
    private final JPanel views = new JPanel(viewLayout);
    private final Map<String, JButton> viewButtons = new LinkedHashMap<>();
    private String currentView = "Products";

    private final JTextField productSearch = new JTextField();
    private final JTextField warehouseSearch = new JTextField();
    private final JCheckBox useMinimum = new JCheckBox("Use saved minimum", true);
    private final JSpinner threshold = new JSpinner(
            new SpinnerNumberModel(20, 0, 10000000, 1));

    private final DefaultTableModel productModel = model(
            "Product Code", "Product Name", "Category", "Supplier");
    private final DefaultTableModel demandModel = model(
            "Rank", "Product Code", "Product", "Outstanding Units", "Requests", "Top Priority");
    private final DefaultTableModel storeModel = model(
            "Rank", "Store ID", "Store", "Outstanding Units", "Requests", "Top Priority");
    private final DefaultTableModel warehouseModel = model(
            "Product Code", "Product", "Distribution Centre", "Available", "Minimum");
    private final DefaultTableModel lowStockModel = model(
            "Product Code", "Product", "Location", "Quantity", "Minimum", "Status");

    private final JLabel productResult = new JLabel();
    private final JLabel demandResult = new JLabel();
    private final JLabel storeResult = new JLabel();
    private final JLabel warehouseResult = new JLabel();
    private final JLabel lowStockResult = new JLabel();

    public SearchRankingPage(InventoryService inventory, NetworkService network,
                             StockService stock, ReplenishmentService requests) {
        if (inventory == null || network == null || stock == null || requests == null) {
            throw new IllegalArgumentException("All search services are required");
        }

        this.inventory = inventory;
        this.network = network;
        this.stock = stock;
        this.requests = requests;

        setLayout(new BorderLayout(0, 7));
        setBackground(background);

        JPanel top = new JPanel(new BorderLayout(0, 7));
        top.setOpaque(false);

        JPanel heading = new JPanel(new BorderLayout());
        heading.setOpaque(false);
        JPanel headingText = new JPanel();
        headingText.setOpaque(false);
        headingText.setLayout(new BoxLayout(headingText, BoxLayout.Y_AXIS));

        headingText.add(label("Inventory search and ranking",
                13, Font.PLAIN, muted));
        heading.add(headingText, BorderLayout.WEST);

        JButton refresh = button("Refresh Data", green, Color.WHITE);
        refresh.addActionListener(e -> refreshCurrentView());
        heading.add(refresh, BorderLayout.EAST);
        top.add(heading, BorderLayout.NORTH);

        JPanel modeBar = new JPanel(new GridLayout(1, 5, 8, 0));
        modeBar.setOpaque(false);
        modeBar.setPreferredSize(new Dimension(0, 43));

        for (String mode : new String[]{
                "Products", "Demand Ranking", "Store Ranking", "Warehouses", "Low Stock"}) {
            JButton choice = button(mode, Color.WHITE, ink);
            choice.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(border),
                    new EmptyBorder(8, 7, 8, 7)));
            choice.addActionListener(e -> showView(mode));
            modeBar.add(choice);
            viewButtons.put(mode, choice);
        }

        top.add(modeBar, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        views.setOpaque(false);
        views.add(productView(), "Products");
        views.add(demandView(), "Demand Ranking");
        views.add(storeView(), "Store Ranking");
        views.add(warehouseView(), "Warehouses");
        views.add(lowStockView(), "Low Stock");
        add(views, BorderLayout.CENTER);

        useMinimum.addActionListener(e -> {
            threshold.setEnabled(!useMinimum.isSelected());
            refreshLowStock();
        });
        threshold.setEnabled(false);
        threshold.addChangeListener(e -> {
            if (!useMinimum.isSelected()) {
                refreshLowStock();
            }
        });

        showView("Products");
    }

    private JPanel productView() {
        JPanel card = whiteCard();
        card.setLayout(new BorderLayout(0, 7));

        JPanel toolbar = new JPanel(new BorderLayout(10, 0));
        toolbar.setOpaque(false);
        productSearch.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        productSearch.setToolTipText("Find a product by code, name, category or supplier");
        productSearch.setBorder(inputBorder());
        productSearch.addActionListener(e -> refreshProducts());
        toolbar.add(productSearch, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 0));
        actions.setOpaque(false);
        JButton search = button("Search", navy, Color.WHITE);
        JButton showAll = button("Show All", new Color(237, 243, 247), ink);
        JButton compare = button("Compare Lookup", new Color(230, 247, 239), green);
        search.addActionListener(e -> refreshProducts());
        showAll.addActionListener(e -> {
            productSearch.setText("");
            refreshProducts();
        });
        compare.addActionListener(e -> compareLookup());
        actions.add(search);
        actions.add(showAll);
        actions.add(compare);
        toolbar.add(actions, BorderLayout.EAST);

        card.add(toolbar, BorderLayout.NORTH);
        card.add(table(productModel), BorderLayout.CENTER);
        card.add(bottomRow(productResult,
                ""), BorderLayout.SOUTH);
        return card;
    }

    private JPanel demandView() {
        JPanel card = whiteCard();
        card.setLayout(new BorderLayout(0, 7));
        card.add(sectionHeading("Product Demand Ranking",
                "Outstanding replenishment"), BorderLayout.NORTH);
        card.add(table(demandModel), BorderLayout.CENTER);
        card.add(bottomRow(demandResult,
                ""), BorderLayout.SOUTH);
        return card;
    }

    private JPanel storeView() {
        JPanel card = whiteCard();
        card.setLayout(new BorderLayout(0, 7));
        card.add(sectionHeading("Store Replenishment Ranking",
                "Outstanding requests"), BorderLayout.NORTH);
        card.add(table(storeModel), BorderLayout.CENTER);
        card.add(bottomRow(storeResult,
                ""), BorderLayout.SOUTH);
        return card;
    }

    private JPanel warehouseView() {
        JPanel card = whiteCard();
        card.setLayout(new BorderLayout(0, 7));
        JPanel toolbar = new JPanel(new BorderLayout(10, 0));
        toolbar.setOpaque(false);
        warehouseSearch.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        warehouseSearch.setBorder(inputBorder());
        warehouseSearch.setToolTipText("Enter a product code, for example P001");
        warehouseSearch.addActionListener(e -> refreshWarehouses());
        toolbar.add(warehouseSearch, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 0));
        actions.setOpaque(false);
        JButton find = button("Find Stock", navy, Color.WHITE);
        JButton all = button("Show All", new Color(237, 243, 247), ink);
        find.addActionListener(e -> refreshWarehouses());
        all.addActionListener(e -> {
            warehouseSearch.setText("");
            refreshWarehouses();
        });
        actions.add(find);
        actions.add(all);
        toolbar.add(actions, BorderLayout.EAST);
        card.add(toolbar, BorderLayout.NORTH);
        card.add(table(warehouseModel), BorderLayout.CENTER);
        card.add(bottomRow(warehouseResult,
                ""), BorderLayout.SOUTH);
        return card;
    }

    private JPanel lowStockView() {
        JPanel card = whiteCard();
        card.setLayout(new BorderLayout(0, 7));
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        toolbar.setOpaque(false);
        useMinimum.setOpaque(false);
        useMinimum.setForeground(ink);
        useMinimum.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        toolbar.add(useMinimum);
        toolbar.add(label("Threshold:", 12, Font.PLAIN, muted));
        threshold.setPreferredSize(new Dimension(95, 33));
        toolbar.add(threshold);
        card.add(toolbar, BorderLayout.NORTH);
        card.add(table(lowStockModel), BorderLayout.CENTER);
        card.add(bottomRow(lowStockResult,
                ""), BorderLayout.SOUTH);
        return card;
    }

    private void showView(String mode) {
        currentView = mode;
        viewLayout.show(views, mode);
        for (Map.Entry<String, JButton> entry : viewButtons.entrySet()) {
            boolean active = entry.getKey().equals(mode);
            entry.getValue().setBackground(active ? new Color(230, 248, 241) : Color.WHITE);
            entry.getValue().setForeground(active ? green : ink);
            entry.getValue().setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(active ? green : border, active ? 2 : 1),
                    new EmptyBorder(8, 7, 8, 7)));
        }
        refreshCurrentView();
    }

    public void refreshCurrentView() {
        try {
            switch (currentView) {
                case "Products" -> refreshProducts();
                case "Demand Ranking" -> refreshDemand();
                case "Store Ranking" -> refreshStores();
                case "Warehouses" -> refreshWarehouses();
                case "Low Stock" -> refreshLowStock();
            }
        } catch (RuntimeException e) {
            JOptionPane.showMessageDialog(this, e.getMessage(),
                    "Search Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void refreshProducts() {
        List<Product> found = algorithm.searchProducts(
                inventory.getAllProducts(), productSearch.getText());
        productModel.setRowCount(0);
        for (Product product : found) {
            productModel.addRow(new Object[]{
                product.getProductCode(), product.getName(),
                product.getCategory(), product.getSupplier()
            });
        }
        productResult.setText("Showing " + found.size() + " products");
    }

    private void refreshDemand() {
        List<ProductDemand> ranking = algorithm.rankProductsByDemand(
                inventory.getAllProducts(), requests.getAllRequests());
        demandModel.setRowCount(0);
        int rank = 1;
        for (ProductDemand item : ranking) {
            demandModel.addRow(new Object[]{
                rank++, item.productCode(), item.productName(),
                item.outstandingUnits(), item.openRequests(), item.highestPriority()
            });
        }
        demandResult.setText(ranking.size() + " products with outstanding demand");
    }

    private void refreshStores() {
        List<StoreNeed> ranking = algorithm.rankStoresByNeed(requests.getAllRequests());
        storeModel.setRowCount(0);
        int rank = 1;
        for (StoreNeed item : ranking) {
            Store store = network.findStore(item.storeId());
            storeModel.addRow(new Object[]{
                rank++, item.storeId(), store == null ? "Unknown store" : store.getName(),
                item.outstandingUnits(), item.openRequests(), item.highestPriority()
            });
        }
        storeResult.setText(ranking.size() + " stores with outstanding requests");
    }

    private void refreshWarehouses() {
        String query = warehouseSearch.getText().trim();
        List<Stock> records = stock.getAllRecords();
        List<Stock> matches;

        if (query.isEmpty()) {
            matches = new ArrayList<>();
            for (Stock item : records) {
                if (item.getLocationType() == Stock.LocationType.DISTRIBUTION_CENTRE
                        && item.getQuantity() > 0) {
                    matches.add(item);
                }
            }
            matches.sort(Comparator.comparing(Stock::getProductCode)
                    .thenComparing(Stock::getLocationId));
        } else {
            matches = algorithm.centresHoldingProduct(records, query);
        }

        warehouseModel.setRowCount(0);
        for (Stock item : matches) {
            Product product = inventory.findProduct(item.getProductCode());
            DistributionCentre centre = network.findCentre(item.getLocationId());
            warehouseModel.addRow(new Object[]{
                item.getProductCode(), product == null ? "Unknown product" : product.getName(),
                centre == null ? item.getLocationId()
                        : centre.getName() + " (" + centre.getCentreId() + ")",
                item.getQuantity(), item.getMinimumStock()
            });
        }
        warehouseResult.setText(matches.size() + " matching warehouse records");
    }

    private void refreshLowStock() {
        List<Stock> matches;
        if (useMinimum.isSelected()) {
            matches = new ArrayList<>();
            for (Stock record : stock.getAllRecords()) {
                if (record.isLowStock()) {
                    matches.add(record);
                }
            }
            matches.sort(Comparator.comparing(Stock::getProductCode)
                    .thenComparing(Stock::getLocationId));
        } else {
            matches = algorithm.stockBelowThreshold(
                    stock.getAllRecords(), (Integer) threshold.getValue());
        }

        lowStockModel.setRowCount(0);
        for (Stock item : matches) {
            Product product = inventory.findProduct(item.getProductCode());
            lowStockModel.addRow(new Object[]{
                item.getProductCode(), product == null ? "Unknown product" : product.getName(),
                locationName(item), item.getQuantity(), item.getMinimumStock(),
                item.isLowStock() ? "Below minimum" : "Below filter threshold"
            });
        }
        lowStockResult.setText(matches.size() + " matching stock records");
    }

    private String locationName(Stock item) {
        if (item.getLocationType() == Stock.LocationType.STORE) {
            Store store = network.findStore(item.getLocationId());
            return store == null ? item.getLocationId() : store.getName();
        }
        DistributionCentre centre = network.findCentre(item.getLocationId());
        return centre == null ? item.getLocationId() : centre.getName();
    }

    private void compareLookup() {
        String code = productSearch.getText().trim();
        if (code.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "Enter an exact product code to compare the two searches.",
                    "Compare Search", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        List<Product> products = inventory.getAllProducts();
        if (products.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Add products before comparing searches.");
            return;
        }

        List<Product> sorted = algorithm.sortProductsByCode(products);
        int runs = 1000;
        int linearMatches = 0;
        int binaryMatches = 0;

        long start = System.nanoTime();
        for (int i = 0; i < runs; i++) {
            if (algorithm.linearFindByCode(products, code) != null) {
                linearMatches++;
            }
        }
        long linearTime = System.nanoTime() - start;

        start = System.nanoTime();
        for (int i = 0; i < runs; i++) {
            if (algorithm.binaryFindByCode(sorted, code) != null) {
                binaryMatches++;
            }
        }
        long binaryTime = System.nanoTime() - start;

        String message = "Product code: " + code.toUpperCase(Locale.ROOT)
                + "\nProducts searched: " + products.size()
                + "\n\nLinear Search: O(n)"
                + "\nFound: " + (linearMatches > 0 ? "Yes" : "No")
                + String.format(Locale.UK, "\nAverage lookup: %.3f microseconds", linearTime / (runs * 1000.0))
                + "\n\nBinary Search: O(log n) on a sorted list"
                + "\nFound: " + (binaryMatches > 0 ? "Yes" : "No")
                + String.format(Locale.UK, "\nAverage lookup: %.3f microseconds", binaryTime / (runs * 1000.0))
                + "\n\nSorting time is excluded. These are quick timings, not formal benchmarks.";

        JOptionPane.showMessageDialog(this, message, "Lookup Comparison",
                JOptionPane.INFORMATION_MESSAGE);
    }

    private static DefaultTableModel model(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    private JScrollPane table(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        table.setRowHeight(28);
        table.setShowGrid(false);
        table.setFillsViewportHeight(true);
        table.setSelectionBackground(new Color(224, 247, 237));
        table.setSelectionForeground(ink);
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        table.getTableHeader().setForeground(ink);
        table.getTableHeader().setBackground(new Color(238, 244, 248));
        table.getTableHeader().setPreferredSize(new Dimension(0, 30));
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(border));
        scroll.getViewport().setBackground(Color.WHITE);
        return scroll;
    }

    private JPanel whiteCard() {
        JPanel card = new JPanel();
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(border),
                new EmptyBorder(8, 10, 8, 10)));
        return card;
    }

    private JPanel sectionHeading(String title, String description) {
        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.add(label(title, 17, Font.BOLD, ink));
        box.add(Box.createVerticalStrut(5));
        box.add(label(description, 12, Font.PLAIN, muted));
        return box;
    }

    private JPanel bottomRow(JLabel result, String note) {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setOpaque(false);
        result.setFont(new Font("Segoe UI", Font.BOLD, 12));
        result.setForeground(ink);
        bar.add(result, BorderLayout.WEST);
        bar.add(label(note, 11, Font.PLAIN, muted), BorderLayout.EAST);
        return bar;
    }

    private JLabel label(String value, int size, int style, Color color) {
        JLabel label = new JLabel(value);
        label.setFont(new Font("Segoe UI", style, size));
        label.setForeground(color);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        return label;
    }

    private JButton button(String title, Color bg, Color fg) {
        JButton result = new JButton(title);
        result.setFont(new Font("Segoe UI", Font.BOLD, 12));
        result.setBackground(bg);
        result.setForeground(fg);
        result.setFocusPainted(false);
        result.setBorder(new EmptyBorder(8, 10, 8, 10));
        result.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return result;
    }

    private javax.swing.border.Border inputBorder() {
        return BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(border),
                new EmptyBorder(8, 10, 8, 10));
    }
}
