
package com.wahaj.optistock.ui;

import com.wahaj.optistock.model.Store;
import com.wahaj.optistock.service.NetworkService;
import java.awt.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;

public class RetailStoresPage extends JPanel {

    private final Color green = new Color(0, 157, 110);
    private final Color navy = new Color(18, 36, 55);
    private final Color background = new Color(245, 248, 251);
    private final Color ink = new Color(29, 48, 70);
    private final Color muted = new Color(110, 128, 146);
    private final Color line = new Color(223, 232, 239);

    private final NetworkService network;
    private final DefaultTableModel tableModel;
    private final JTable table;
    private final JTextField searchField = new JTextField();
    private final JLabel storeCount = new JLabel();
    private final JLabel resultCount = new JLabel();

    public RetailStoresPage(NetworkService network) {
        if (network == null) {
            throw new IllegalArgumentException("Network service is required");
        }

        this.network = network;
        setLayout(new BorderLayout(0, 7));
        setBackground(background);

        JPanel heading = new JPanel(new BorderLayout(15, 0));
        heading.setOpaque(false);

        JPanel headingText = new JPanel();
        headingText.setOpaque(false);
        headingText.setLayout(new BoxLayout(headingText, BoxLayout.Y_AXIS));

        headingText.add(text(
                "Store directory",
                13, Font.PLAIN, muted));

        heading.add(headingText, BorderLayout.WEST);

        JButton addButton = button("+ Add Store", green, Color.WHITE);
        addButton.addActionListener(e -> addStore());

        heading.add(addButton, BorderLayout.EAST);
        add(heading, BorderLayout.NORTH);

        JPanel content = new JPanel(new BorderLayout(0, 7));
        content.setBackground(Color.WHITE);

        content.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(line),
                new EmptyBorder(8, 10, 8, 10)));

        JPanel top = new JPanel(new BorderLayout(0, 7));
        top.setOpaque(false);

        JPanel summary = new JPanel(new BorderLayout());
        summary.setOpaque(false);

        storeCount.setFont(new Font("Segoe UI", Font.BOLD, 19));
        storeCount.setForeground(ink);

        summary.add(storeCount, BorderLayout.WEST);
        summary.add(text("Store directory", 12, Font.PLAIN, muted),
                BorderLayout.EAST);

        top.add(summary, BorderLayout.NORTH);

        JPanel tools = new JPanel(new BorderLayout(10, 0));
        tools.setOpaque(false);

        searchField.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        searchField.setToolTipText(
                "Search by store ID, name or location");

        searchField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(line),
                new EmptyBorder(8, 10, 8, 10)));

        searchField.addActionListener(e -> refreshTable());
        tools.add(searchField, BorderLayout.CENTER);

        JPanel actions = new JPanel(
                new FlowLayout(FlowLayout.RIGHT, 7, 0));

        actions.setOpaque(false);

        JButton search = button("Search", navy, Color.WHITE);
        search.addActionListener(e -> refreshTable());

        JButton clear = button(
                "Show All", new Color(236, 242, 246), ink);

        clear.addActionListener(e -> {
            searchField.setText("");
            refreshTable();
        });

        JButton edit = button(
                "Edit Selected", new Color(236, 242, 246), ink);

        edit.addActionListener(e -> editStore());

        JButton delete = button(
                "Delete Selected",
                new Color(255, 238, 238),
                new Color(173, 45, 53));

        delete.addActionListener(e -> deleteStore());

        actions.add(search);
        actions.add(clear);
        actions.add(edit);
        actions.add(delete);

        tools.add(actions, BorderLayout.EAST);
        top.add(tools, BorderLayout.SOUTH);

        content.add(top, BorderLayout.NORTH);

        tableModel = new DefaultTableModel(
                new String[]{
                    "Store ID", "Store Name", "Location"
                }, 0) {

            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        table = new JTable(tableModel);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        table.setRowHeight(28);
        table.setShowGrid(false);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setSelectionBackground(new Color(226, 247, 238));
        table.setSelectionForeground(ink);
        table.setFillsViewportHeight(true);

        table.getTableHeader().setFont(
                new Font("Segoe UI", Font.BOLD, 12));

        table.getTableHeader().setForeground(ink);
        table.getTableHeader().setBackground(
                new Color(238, 244, 247));

        table.getTableHeader().setPreferredSize(new Dimension(0, 30));

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(line));
        scroll.getViewport().setBackground(Color.WHITE);

        content.add(scroll, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);

        resultCount.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        resultCount.setForeground(muted);

        footer.add(resultCount, BorderLayout.WEST);


        content.add(footer, BorderLayout.SOUTH);

        add(content, BorderLayout.CENTER);

        refreshTable();
    }

    private void addStore() {
        Store store = storeForm(null);

        if (store == null) {
            return;
        }

        try {
            if (!network.addStore(store)) {
                showWarning("This store ID already exists.");
                return;
            }

            searchField.setText("");
            refreshTable();

        } catch (IllegalStateException e) {
            showError(e.getMessage());
        }
    }

    private void editStore() {
        Store current = selectedStore();

        if (current == null) {
            return;
        }

        Store updated = storeForm(current);

        if (updated == null) {
            return;
        }

        try {
            if (!network.updateStore(
                    current.getStoreId(),
                    updated.getName(),
                    updated.getLocation())) {

                showWarning("Could not update this store.");
                return;
            }

            refreshTable();

        } catch (IllegalStateException e) {
            showError(e.getMessage());
        }
    }

    private void deleteStore() {
        Store selected = selectedStore();

        if (selected == null) {
            return;
        }

        int choice = JOptionPane.showConfirmDialog(
                this,
                "Delete " + selected.getName()
                        + " (" + selected.getStoreId() + ")?",
                "Confirm deletion",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE
        );

        if (choice != JOptionPane.YES_OPTION) {
            return;
        }

        try {
            if (!network.removeStore(selected.getStoreId())) {
                showWarning("This store could not be found.");
                return;
            }

            refreshTable();

        } catch (IllegalStateException e) {
            showError(e.getMessage());
        }
    }

    private Store selectedStore() {
        int row = table.getSelectedRow();

        if (row < 0) {
            showWarning("Please select a store from the table first.");
            return null;
        }

        String id = String.valueOf(
                tableModel.getValueAt(row, 0));

        Store store = network.findStore(id);

        if (store == null) {
            showWarning("This store is no longer available.");
        }

        return store;
    }

    private Store storeForm(Store current) {
        JTextField idField = new JTextField(20);
        JTextField nameField = new JTextField(20);
        JTextField locationField = new JTextField(20);

        if (current != null) {
            idField.setText(current.getStoreId());
            idField.setEditable(false);

            nameField.setText(current.getName());
            locationField.setText(current.getLocation());
        }

        JPanel form = new JPanel(new GridLayout(3, 2, 12, 15));
        form.setBorder(new EmptyBorder(8, 10, 8, 10));

        form.add(new JLabel("Store ID"));
        form.add(idField);

        form.add(new JLabel("Store Name"));
        form.add(nameField);

        form.add(new JLabel("Location"));
        form.add(locationField);

        while (true) {
            int result = JOptionPane.showConfirmDialog(
                    this,
                    form,
                    current == null
                            ? "Add Retail Store"
                            : "Edit Retail Store",
                    JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE
            );

            if (result != JOptionPane.OK_OPTION) {
                return null;
            }

            String id = idField.getText()
                    .trim().toUpperCase(Locale.ROOT);

            String name = nameField.getText().trim();
            String location = locationField.getText().trim();

            if (id.isEmpty() || name.isEmpty()
                    || location.isEmpty()) {

                showWarning("Please complete all three fields.");
                continue;
            }

            return new Store(id, name, location);
        }
    }

    public void refreshTable() {
        String query = searchField.getText()
                .trim().toLowerCase(Locale.ROOT);

        List<Store> matches = new ArrayList<>();

        Store exact = network.findStore(query);

        if (exact != null) {
            matches.add(exact);

        } else {
            for (Store store : network.getAllStores()) {
                if (query.isEmpty()
                        || store.getStoreId()
                                .toLowerCase(Locale.ROOT).contains(query)
                        || store.getName()
                                .toLowerCase(Locale.ROOT).contains(query)
                        || store.getLocation()
                                .toLowerCase(Locale.ROOT).contains(query)) {

                    matches.add(store);
                }
            }
        }

        matches.sort(Comparator.comparing(Store::getStoreId));
        tableModel.setRowCount(0);

        for (Store store : matches) {
            tableModel.addRow(new Object[]{
                store.getStoreId(),
                store.getName(),
                store.getLocation()
            });
        }

        int total = network.getStoreCount();

        storeCount.setText(
                total + (total == 1
                        ? " Retail Store"
                        : " Retail Stores"));

        resultCount.setText(
                "Showing " + matches.size()
                        + " of " + total + " stores");
    }

    private JLabel text(String value, int size,
                        int weight, Color color) {

        JLabel label = new JLabel(value);
        label.setFont(new Font("Segoe UI", weight, size));
        label.setForeground(color);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);

        return label;
    }

    private JButton button(String title,
                           Color background, Color foreground) {

        JButton button = new JButton(title);

        button.setFont(new Font("Segoe UI", Font.BOLD, 12));
        button.setBackground(background);
        button.setForeground(foreground);
        button.setBorder(new EmptyBorder(8, 10, 8, 10));
        button.setFocusPainted(false);
        button.setCursor(
                Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        return button;
    }

    private void showWarning(String message) {
        JOptionPane.showMessageDialog(
                this, message,
                "Retail Stores",
                JOptionPane.WARNING_MESSAGE);
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(
                this, message,
                "Save Error",
                JOptionPane.ERROR_MESSAGE);
    }
}
