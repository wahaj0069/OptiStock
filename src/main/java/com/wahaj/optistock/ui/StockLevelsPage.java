
package com.wahaj.optistock.ui;

import com.wahaj.optistock.model.DistributionCentre;
import com.wahaj.optistock.model.Product;
import com.wahaj.optistock.model.Stock;
import com.wahaj.optistock.model.Store;
import com.wahaj.optistock.service.InventoryService;
import com.wahaj.optistock.service.NetworkService;
import com.wahaj.optistock.service.StockService;
import java.awt.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;

public class StockLevelsPage extends JPanel {

    private final Color green = new Color(0, 159, 112);
    private final Color navy = new Color(18, 37, 57);
    private final Color background = new Color(245, 248, 251);
    private final Color ink = new Color(32, 51, 72);
    private final Color muted = new Color(108, 127, 146);
    private final Color border = new Color(222, 231, 237);

    private final InventoryService inventory;
    private final NetworkService network;
    private final StockService stockService;
    private final JTextField searchField = new JTextField();
    private final JCheckBox lowOnly = new JCheckBox("Low stock only");
    private final JLabel summary = new JLabel();
    private final DefaultTableModel tableModel;
    private final JTable table;
    private final List<Stock> displayed = new ArrayList<>();

    public StockLevelsPage(InventoryService inventory, NetworkService network,
                           StockService stockService) {
        this.inventory = inventory;
        this.network = network;
        this.stockService = stockService;

        if (inventory == null || network == null || stockService == null) {
            throw new IllegalArgumentException("Inventory and network services are required");
        }

        setLayout(new BorderLayout(0, 7));
        setBackground(background);

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);

        JPanel heading = new JPanel();
        heading.setOpaque(false);
        heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));

        heading.add(label("Monitor stock across stores and distribution centres.",
                13, Font.PLAIN, muted));

        header.add(heading, BorderLayout.WEST);

        JButton add = button("+ New Stock Record", green, Color.WHITE);
        add.addActionListener(e -> addRecord());

        header.add(add, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        JPanel content = new JPanel(new BorderLayout(0, 7));
        content.setBackground(Color.WHITE);
        content.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(border),
                new EmptyBorder(8, 10, 8, 10)));

        JPanel controls = new JPanel();
        controls.setOpaque(false);
        controls.setLayout(new BoxLayout(controls, BoxLayout.Y_AXIS));

        summary.setFont(new Font("Segoe UI", Font.BOLD, 17));
        summary.setForeground(ink);
        summary.setAlignmentX(Component.LEFT_ALIGNMENT);

        controls.add(summary);
        controls.add(Box.createVerticalStrut(6));

        JPanel filterRow = new JPanel(new BorderLayout(10, 0));
        filterRow.setOpaque(false);
        filterRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        filterRow.setAlignmentX(Component.LEFT_ALIGNMENT);

        searchField.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        searchField.setToolTipText("Search product or location");
        searchField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(border),
                new EmptyBorder(8, 10, 8, 10)));

        searchField.addActionListener(e -> refreshTable());
        filterRow.add(searchField, BorderLayout.CENTER);

        lowOnly.setOpaque(false);
        lowOnly.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        lowOnly.setForeground(ink);
        lowOnly.addActionListener(e -> refreshTable());

        JButton search = button("Search", navy, Color.WHITE);
        search.addActionListener(e -> refreshTable());

        JButton showAll = button("Show All", new Color(237, 243, 247), ink);
        showAll.addActionListener(e -> {
            searchField.setText("");
            lowOnly.setSelected(false);
            refreshTable();
        });

        JPanel filters = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 0));
        filters.setOpaque(false);
        filters.add(lowOnly);
        filters.add(search);
        filters.add(showAll);

        filterRow.add(filters, BorderLayout.EAST);
        controls.add(filterRow);
        controls.add(Box.createVerticalStrut(6));

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setOpaque(false);
        actions.setAlignmentX(Component.LEFT_ALIGNMENT);
        actions.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));

        JButton receive = button("Receive Stock",
                new Color(231, 247, 240), green);

        JButton dispatch = button("Dispatch Stock",
                new Color(237, 243, 247), ink);

        JButton threshold = button("Set Minimum",
                new Color(237, 243, 247), ink);

        JButton remove = button("Delete Record",
                new Color(255, 238, 238), new Color(172, 44, 53));

        receive.addActionListener(e -> changeQuantity(true));
        dispatch.addActionListener(e -> changeQuantity(false));
        threshold.addActionListener(e -> changeMinimum());
        remove.addActionListener(e -> deleteRecord());

        actions.add(receive);
        actions.add(dispatch);
        actions.add(threshold);
        actions.add(remove);

        controls.add(actions);
        content.add(controls, BorderLayout.NORTH);

        tableModel = new DefaultTableModel(
                new String[]{
                    "Product Code", "Product", "Location", "Type",
                    "Quantity", "Minimum", "Status"
                }, 0) {

            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        table = new JTable(tableModel);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        table.setRowHeight(28);
        table.setShowGrid(false);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setSelectionBackground(new Color(224, 247, 238));
        table.setSelectionForeground(ink);
        table.setFillsViewportHeight(true);

        table.getTableHeader().setFont(
                new Font("Segoe UI", Font.BOLD, 12));
        table.getTableHeader().setBackground(new Color(239, 245, 248));
        table.getTableHeader().setForeground(ink);
        table.getTableHeader().setPreferredSize(new Dimension(0, 30));

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(border));
        scroll.getViewport().setBackground(Color.WHITE);

        content.add(scroll, BorderLayout.CENTER);



        add(content, BorderLayout.CENTER);

        refreshTable();
    }

    private void addRecord() {
        List<Product> products = new ArrayList<>(inventory.getAllProducts());
        products.sort(Comparator.comparing(Product::getProductCode));

        List<LocationChoice> locations = new ArrayList<>();

        for (Store store : network.getAllStores()) {
            locations.add(new LocationChoice(
                    store.getStoreId(),
                    store.getName(),
                    Stock.LocationType.STORE));
        }

        for (DistributionCentre centre : network.getAllCentres()) {
            locations.add(new LocationChoice(
                    centre.getCentreId(),
                    centre.getName(),
                    Stock.LocationType.DISTRIBUTION_CENTRE));
        }

        locations.sort(Comparator.comparing(choice -> choice.id));

        if (products.isEmpty() || locations.isEmpty()) {
            warning("Add at least one product and one store or distribution centre first.");
            return;
        }

        JComboBox<Product> productBox =
                new JComboBox<>(products.toArray(new Product[0]));

        JComboBox<LocationChoice> locationBox =
                new JComboBox<>(locations.toArray(new LocationChoice[0]));

        JSpinner quantity = new JSpinner(
                new SpinnerNumberModel(0, 0, 10000000, 1));

        JSpinner minimum = new JSpinner(
                new SpinnerNumberModel(10, 0, 10000000, 1));

        JPanel form = new JPanel(new GridLayout(4, 2, 12, 13));
        form.setBorder(new EmptyBorder(8, 8, 8, 8));

        form.add(new JLabel("Product"));
        form.add(productBox);

        form.add(new JLabel("Location"));
        form.add(locationBox);

        form.add(new JLabel("Initial quantity"));
        form.add(quantity);

        form.add(new JLabel("Minimum stock"));
        form.add(minimum);

        if (JOptionPane.showConfirmDialog(
                this, form, "New Stock Record",
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
            return;
        }

        Product product = (Product) productBox.getSelectedItem();
        LocationChoice location =
                (LocationChoice) locationBox.getSelectedItem();

        if (product == null || location == null) {
            return;
        }

        Stock record = new Stock(
                product.getProductCode(),
                location.id,
                location.type,
                (Integer) quantity.getValue(),
                (Integer) minimum.getValue());

        try {
            if (!stockService.addRecord(record)) {
                warning("A stock record already exists for this product at this location.");
                return;
            }

            refreshTable();

        } catch (IllegalStateException | IllegalArgumentException e) {
            error(e.getMessage());
        }
    }

    private void changeQuantity(boolean receiving) {
        Stock record = selectedRecord();

        if (record == null) {
            return;
        }

        JSpinner amount = new JSpinner(
                new SpinnerNumberModel(1, 1, 10000000, 1));

        String title = receiving ? "Receive Stock" : "Dispatch Stock";

        if (JOptionPane.showConfirmDialog(
                this, amount, title,
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
            return;
        }

        int units = (Integer) amount.getValue();

        try {
            boolean changed = receiving
                    ? stockService.receive(record, units)
                    : stockService.dispatch(record, units);

            if (!changed) {
                warning(receiving
                        ? "Unable to receive stock."
                        : "Insufficient stock or record no longer exists.");
                return;
            }

            refreshTable();

        } catch (IllegalStateException | IllegalArgumentException e) {
            error(e.getMessage());
        }
    }

    private void changeMinimum() {
        Stock record = selectedRecord();

        if (record == null) {
            return;
        }

        JSpinner minimum = new JSpinner(
                new SpinnerNumberModel(
                        record.getMinimumStock(), 0, 10000000, 1));

        if (JOptionPane.showConfirmDialog(
                this, minimum, "Minimum Stock Level",
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
            return;
        }

        try {
            if (!stockService.setMinimum(
                    record, (Integer) minimum.getValue())) {

                warning("This stock record could not be found.");
                return;
            }

            refreshTable();

        } catch (IllegalStateException | IllegalArgumentException e) {
            error(e.getMessage());
        }
    }

    private void deleteRecord() {
        Stock record = selectedRecord();

        if (record == null) {
            return;
        }

        int decision = JOptionPane.showConfirmDialog(
                this,
                "Delete stock for " + record.getProductCode()
                        + " at " + record.getLocationId() + "?",
                "Delete Stock Record",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);

        if (decision != JOptionPane.YES_OPTION) {
            return;
        }

        try {
            if (!stockService.removeRecord(record)) {
                warning("This stock record could not be found.");
                return;
            }

            refreshTable();

        } catch (IllegalStateException | IllegalArgumentException e) {
            error(e.getMessage());
        }
    }

    private Stock selectedRecord() {
        int row = table.getSelectedRow();

        if (row < 0 || row >= displayed.size()) {
            warning("Select a stock record from the table first.");
            return null;
        }

        return displayed.get(row);
    }

    public void refreshTable() {
        String query = searchField.getText()
                .trim().toLowerCase(Locale.ROOT);

        List<Stock> records =
                new ArrayList<>(stockService.getAllRecords());

        records.sort(Comparator.comparing(Stock::getProductCode)
                .thenComparing(Stock::getLocationId));

        displayed.clear();
        tableModel.setRowCount(0);

        int lowCount = 0;

        for (Stock record : records) {
            if (record.isLowStock()) {
                lowCount++;
            }

            Product product =
                    inventory.findProduct(record.getProductCode());

            String productName = product == null
                    ? "Unknown product" : product.getName();

            String locationName = locationName(record);

            boolean matches = query.isEmpty()
                    || record.getProductCode()
                            .toLowerCase(Locale.ROOT).contains(query)
                    || productName.toLowerCase(Locale.ROOT).contains(query)
                    || record.getLocationId()
                            .toLowerCase(Locale.ROOT).contains(query)
                    || locationName.toLowerCase(Locale.ROOT).contains(query);

            if (!matches || (lowOnly.isSelected()
                    && !record.isLowStock())) {
                continue;
            }

            displayed.add(record);

            tableModel.addRow(new Object[]{
                record.getProductCode(),
                productName,
                locationName + " (" + record.getLocationId() + ")",
                record.getLocationType() == Stock.LocationType.STORE
                        ? "Store" : "Centre",
                record.getQuantity(),
                record.getMinimumStock(),
                record.isLowStock() ? "Low stock" : "Available"
            });
        }

        summary.setText(
                records.size() + " Stock Records    ·    "
                + lowCount + " Low Stock    ·    "
                + displayed.size() + " Shown");
    }

    private String locationName(Stock record) {
        if (record.getLocationType() == Stock.LocationType.STORE) {
            Store store = network.findStore(record.getLocationId());
            return store == null ? "Unknown store" : store.getName();
        }

        DistributionCentre centre =
                network.findCentre(record.getLocationId());

        return centre == null ? "Unknown centre" : centre.getName();
    }

    private JLabel label(String value, int size,
                         int style, Color color) {

        JLabel label = new JLabel(value);
        label.setFont(new Font("Segoe UI", style, size));
        label.setForeground(color);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);

        return label;
    }

    private JButton button(String title, Color bg, Color fg) {
        JButton button = new JButton(title);

        button.setFont(new Font("Segoe UI", Font.BOLD, 12));
        button.setBackground(bg);
        button.setForeground(fg);
        button.setBorder(new EmptyBorder(8, 10, 8, 10));
        button.setFocusPainted(false);
        button.setCursor(
                Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        return button;
    }

    private void warning(String message) {
        JOptionPane.showMessageDialog(
                this, message, "Stock Levels",
                JOptionPane.WARNING_MESSAGE);
    }

    private void error(String message) {
        JOptionPane.showMessageDialog(
                this, message, "Stock Error",
                JOptionPane.ERROR_MESSAGE);
    }

    private static class LocationChoice {

        private final String id;
        private final String name;
        private final Stock.LocationType type;

        LocationChoice(String id, String name, Stock.LocationType type) {
            this.id = id;
            this.name = name;
            this.type = type;
        }

        @Override
        public String toString() {
            return id + " - " + name
                    + (type == Stock.LocationType.STORE
                            ? " (Store)" : " (Centre)");
        }
    }
}
