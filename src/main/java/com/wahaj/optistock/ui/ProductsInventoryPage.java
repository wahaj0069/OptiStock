
package com.wahaj.optistock.ui;

import com.wahaj.optistock.model.Product;
import com.wahaj.optistock.model.Stock;
import com.wahaj.optistock.service.DemandAnalyticsService;
import com.wahaj.optistock.service.InventoryService;
import com.wahaj.optistock.service.ReplenishmentService;
import com.wahaj.optistock.service.StockService;
import java.awt.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;

public class ProductsInventoryPage extends JPanel {

    private static final Color GREEN = new Color(0, 159, 112);
    private static final Color NAVY = new Color(18, 37, 57);
    private static final Color BACKGROUND = new Color(245, 248, 251);
    private static final Color INK = new Color(32, 51, 72);
    private static final Color MUTED = new Color(108, 127, 146);
    private static final Color BORDER = new Color(222, 231, 237);

    private final InventoryService inventory;
    private final StockService stockService;
    private final ReplenishmentService replenishment;
    private final DemandAnalyticsService demand;
    private final JTextField searchField = new JTextField();
    private final JLabel productCount = new JLabel("0");
    private final JLabel stockCount = new JLabel("0");
    private final JLabel lowStockCount = new JLabel("0");
    private final JLabel results = new JLabel();
    private final JLabel selection = new JLabel("");
    private final DefaultTableModel model;
    private final JTable table;

    public ProductsInventoryPage(InventoryService inventory, StockService stockService,
                                 ReplenishmentService replenishment,
                                 DemandAnalyticsService demand) {
        if (inventory == null || stockService == null || replenishment == null || demand == null) {
            throw new IllegalArgumentException("All product services are required");
        }

        this.inventory = inventory;
        this.stockService = stockService;
        this.replenishment = replenishment;
        this.demand = demand;

        setLayout(new BorderLayout(0, 7));
        setBackground(BACKGROUND);

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));

        JPanel heading = new JPanel(new BorderLayout(12, 0));
        heading.setOpaque(false);
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel headingText = new JPanel();
        headingText.setOpaque(false);
        headingText.setLayout(new BoxLayout(headingText, BoxLayout.Y_AXIS));

        headingText.add(label("Product catalogue",
                13, Font.PLAIN, MUTED));
        heading.add(headingText, BorderLayout.WEST);

        JButton addButton = button("+ Add Product", GREEN, Color.WHITE);
        addButton.addActionListener(e -> addProduct());
        heading.add(addButton, BorderLayout.EAST);
        top.add(heading);
        top.add(Box.createVerticalStrut(6));

        JPanel metrics = new JPanel(new GridLayout(1, 3, 12, 0));
        metrics.setOpaque(false);
        metrics.setAlignmentX(Component.LEFT_ALIGNMENT);
        metrics.add(metric("Products in Catalogue", productCount));
        metrics.add(metric("Stock Records", stockCount));
        metrics.add(metric("Low-Stock Records", lowStockCount));
        metrics.setMaximumSize(new Dimension(Integer.MAX_VALUE, metrics.getPreferredSize().height + 4));
        top.add(metrics);
        add(top, BorderLayout.NORTH);

        JPanel card = whitePanel();
        card.setLayout(new BorderLayout(0, 7));

        JPanel toolbar = new JPanel(new BorderLayout(10, 0));
        toolbar.setOpaque(false);
        searchField.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        searchField.setToolTipText("Search code, name, category or supplier");
        searchField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER), new EmptyBorder(8, 10, 8, 10)));
        searchField.addActionListener(e -> refreshTable());
        toolbar.add(searchField, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 0));
        actions.setOpaque(false);
        JButton searchButton = button("Search", NAVY, Color.WHITE);
        JButton allButton = button("Show All", new Color(237, 243, 247), INK);
        JButton detailsButton = button("View Details", new Color(237, 243, 247), INK);
        JButton deleteButton = button("Delete Selected", new Color(255, 239, 239),
                new Color(174, 52, 62));

        searchButton.addActionListener(e -> refreshTable());
        allButton.addActionListener(e -> {
            searchField.setText("");
            refreshTable();
        });
        detailsButton.addActionListener(e -> showDetails());
        deleteButton.addActionListener(e -> deleteProduct());
        actions.add(searchButton);
        actions.add(allButton);
        actions.add(detailsButton);
        actions.add(deleteButton);
        toolbar.add(actions, BorderLayout.EAST);
        card.add(toolbar, BorderLayout.NORTH);

        model = new DefaultTableModel(new String[]{
                "Product Code", "Product Name", "Category", "Supplier"
        }, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        table = new JTable(model);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        table.setRowHeight(28);
        table.setShowGrid(false);
        table.setFillsViewportHeight(true);
        table.setAutoCreateRowSorter(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setSelectionBackground(new Color(226, 247, 238));
        table.setSelectionForeground(INK);
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        table.getTableHeader().setForeground(INK);
        table.getTableHeader().setBackground(new Color(239, 245, 248));
        table.getTableHeader().setPreferredSize(new Dimension(0, 30));
        table.getColumnModel().getColumn(0).setPreferredWidth(130);
        table.getColumnModel().getColumn(1).setPreferredWidth(270);
        table.getColumnModel().getColumn(2).setPreferredWidth(170);
        table.getColumnModel().getColumn(3).setPreferredWidth(190);

        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                Product product = selectedProduct();
                selection.setText(product == null
                        ? ""
                        : product.getProductCode() + "  •  " + product.getName());
            }
        });

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(BORDER));
        scroll.getViewport().setBackground(Color.WHITE);
        card.add(scroll, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        results.setFont(new Font("Segoe UI", Font.BOLD, 12));
        results.setForeground(INK);
        selection.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        selection.setForeground(MUTED);
        footer.add(results, BorderLayout.WEST);
        footer.add(selection, BorderLayout.EAST);
        card.add(footer, BorderLayout.SOUTH);
        add(card, BorderLayout.CENTER);

        refreshTable();
    }

    private void addProduct() {
        JTextField codeField = new JTextField(19);
        JTextField nameField = new JTextField(19);
        JTextField categoryField = new JTextField(19);
        JTextField supplierField = new JTextField(19);
        JPanel form = new JPanel(new GridLayout(4, 2, 12, 13));
        form.setBorder(new EmptyBorder(8, 10, 8, 10));
        form.add(new JLabel("Product code"));
        form.add(codeField);
        form.add(new JLabel("Product name"));
        form.add(nameField);
        form.add(new JLabel("Category"));
        form.add(categoryField);
        form.add(new JLabel("Supplier"));
        form.add(supplierField);

        while (true) {
            int choice = JOptionPane.showConfirmDialog(this, form,
                    "Add Product", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (choice != JOptionPane.OK_OPTION) {
                return;
            }

            String code = codeField.getText().trim().toUpperCase(Locale.ROOT);
            String name = nameField.getText().trim();
            String category = categoryField.getText().trim();
            String supplier = supplierField.getText().trim();

            if (!code.matches("[A-Z0-9_-]{2,24}")) {
                warning("Use 2–24 letters, numbers, hyphens or underscores for the product code.");
                continue;
            }
            if (name.isBlank() || category.isBlank() || supplier.isBlank()
                    || name.length() > 80 || category.length() > 60 || supplier.length() > 60) {
                warning("Complete all fields. Name must be at most 80 characters; "
                        + "category and supplier at most 60.");
                continue;
            }
            if (inventory.findProduct(code) != null) {
                warning("A product with code " + code + " already exists.");
                continue;
            }

            try {
                if (!inventory.addProduct(new Product(code, name, category, supplier))) {
                    warning("The product could not be added. Check for a duplicate code.");
                    continue;
                }
                searchField.setText("");
                refreshTable();
                return;
            } catch (IllegalArgumentException e) {
                warning(e.getMessage());
            } catch (IllegalStateException e) {
                error(e.getMessage());
                return;
            }
        }
    }

    private void showDetails() {
        Product product = selectedProduct();
        if (product == null) {
            warning("Select a product first.");
            return;
        }

        int locations = 0;
        long units = 0;
        for (Stock stock : stockService.getAllRecords()) {
            if (product.getProductCode().equalsIgnoreCase(stock.getProductCode())) {
                locations++;
                units += stock.getQuantity();
            }
        }

        JPanel details = new JPanel(new GridLayout(0, 2, 12, 12));
        details.setBorder(new EmptyBorder(8, 10, 8, 10));
        detail(details, "Product code", product.getProductCode());
        detail(details, "Name", product.getName());
        detail(details, "Category", product.getCategory());
        detail(details, "Supplier", product.getSupplier());
        detail(details, "Stock locations", String.valueOf(locations));
        detail(details, "Total stock units", String.valueOf(units));
        JOptionPane.showMessageDialog(this, details,
                "Product Details", JOptionPane.PLAIN_MESSAGE);
    }

    private void deleteProduct() {
        Product product = selectedProduct();
        if (product == null) {
            warning("Select a product first.");
            return;
        }

        String code = product.getProductCode();
        for (Stock stock : stockService.getAllRecords()) {
            if (code.equalsIgnoreCase(stock.getProductCode())) {
                warning("Cannot delete this product because it has stock records. "
                        + "Remove or reconcile those stock records first.");
                return;
            }
        }
        if (replenishment.getAllRequests().stream()
                .anyMatch(request -> code.equalsIgnoreCase(request.productCode()))) {
            warning("Cannot delete this product because replenishment requests reference it.");
            return;
        }
        for (DemandAnalyticsService.Source source : DemandAnalyticsService.Source.values()) {
            if (demand.getHistory(source).stream()
                    .anyMatch(entry -> code.equalsIgnoreCase(entry.productCode()))) {
                warning("Cannot delete this product because demand history references it.");
                return;
            }
        }

        int decision = JOptionPane.showConfirmDialog(this,
                "Delete " + product.getName() + " (" + code + ")?",
                "Confirm Product Deletion", JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);
        if (decision != JOptionPane.YES_OPTION) {
            return;
        }

        try {
            if (!inventory.removeProduct(code)) {
                warning("The product no longer exists or could not be deleted.");
                return;
            }
            refreshTable();
        } catch (IllegalStateException e) {
            error(e.getMessage());
        }
    }

    private Product selectedProduct() {
        int row = table.getSelectedRow();
        if (row < 0) {
            return null;
        }
        int modelRow = table.convertRowIndexToModel(row);
        String code = String.valueOf(model.getValueAt(modelRow, 0));
        return inventory.findProduct(code);
    }

    public void refreshTable() {
        String query = searchField.getText().trim().toLowerCase(Locale.ROOT);
        List<Product> products = new ArrayList<>(inventory.getAllProducts());
        products.sort(Comparator.comparing(Product::getProductCode,
                String.CASE_INSENSITIVE_ORDER));

        model.setRowCount(0);
        int shown = 0;
        for (Product product : products) {
            String searchable = (product.getProductCode() + " " + product.getName() + " "
                    + product.getCategory() + " " + product.getSupplier())
                    .toLowerCase(Locale.ROOT);
            if (!searchable.contains(query)) {
                continue;
            }
            model.addRow(new Object[]{product.getProductCode(), product.getName(),
                    product.getCategory(), product.getSupplier()});
            shown++;
        }

        List<Stock> records = stockService.getAllRecords();
        long low = records.stream().filter(Stock::isLowStock).count();
        productCount.setText(String.valueOf(products.size()));
        stockCount.setText(String.valueOf(records.size()));
        lowStockCount.setText(String.valueOf(low));
        results.setText("Showing " + shown + " of " + products.size() + " products");
        selection.setText("");
    }

    private static void detail(JPanel panel, String name, String value) {
        panel.add(label(name, 12, Font.BOLD, INK));
        panel.add(label(value, 12, Font.PLAIN, MUTED));
    }

    private static JPanel whitePanel() {
        JPanel panel = new JPanel();
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER), new EmptyBorder(8, 10, 8, 10)));
        return panel;
    }

    private static JPanel metric(String title, JLabel value) {
        JPanel card = whitePanel();
        card.setLayout(new BorderLayout(0, 5));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER), new EmptyBorder(8, 10, 8, 10)));
        card.add(label(title, 11, Font.PLAIN, MUTED), BorderLayout.NORTH);
        value.setFont(new Font("Segoe UI", Font.BOLD, 23));
        value.setForeground(INK);
        card.add(value, BorderLayout.CENTER);
        return card;
    }

    private static JLabel label(String text, int size, int style, Color color) {
        JLabel result = new JLabel(text);
        result.setFont(new Font("Segoe UI", style, size));
        result.setForeground(color);
        result.setAlignmentX(Component.LEFT_ALIGNMENT);
        return result;
    }

    private static JButton button(String title, Color background, Color foreground) {
        JButton result = new JButton(title);
        result.setFont(new Font("Segoe UI", Font.BOLD, 12));
        result.setBackground(background);
        result.setForeground(foreground);
        result.setBorder(new EmptyBorder(8, 10, 8, 10));
        result.setFocusPainted(false);
        result.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return result;
    }

    private void warning(String message) {
        JOptionPane.showMessageDialog(this, message,
                "Products & Inventory", JOptionPane.WARNING_MESSAGE);
    }

    private void error(String message) {
        JOptionPane.showMessageDialog(this, message == null ? "Unable to save product data." : message,
                "Product Error", JOptionPane.ERROR_MESSAGE);
    }
}
