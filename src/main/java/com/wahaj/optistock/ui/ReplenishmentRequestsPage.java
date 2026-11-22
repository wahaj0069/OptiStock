
package com.wahaj.optistock.ui;

import com.wahaj.optistock.model.Product;
import com.wahaj.optistock.model.ReplenishmentRequest;
import com.wahaj.optistock.model.Store;
import com.wahaj.optistock.service.InventoryService;
import com.wahaj.optistock.service.NetworkService;
import com.wahaj.optistock.service.ReplenishmentService;
import com.wahaj.optistock.service.ReplenishmentService.RequestInfo;
import java.awt.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;

public class ReplenishmentRequestsPage extends JPanel {

    private final Color green = new Color(0, 159, 112);
    private final Color navy = new Color(18, 37, 57);
    private final Color background = new Color(245, 248, 251);
    private final Color ink = new Color(32, 51, 72);
    private final Color muted = new Color(108, 127, 146);
    private final Color border = new Color(222, 231, 237);

    private final ReplenishmentService requests;
    private final InventoryService inventory;
    private final NetworkService network;

    private final JLabel openCount = new JLabel("0");
    private final JLabel criticalCount = new JLabel("0");
    private final JLabel partialCount = new JLabel("0");
    private final JLabel totalCount = new JLabel("0");
    private final JLabel resultsLabel = new JLabel();
    private final JTextField searchField = new JTextField();
    private final JCheckBox openOnly = new JCheckBox("Open requests only");
    private final DefaultTableModel tableModel;
    private final JTable table;

    public ReplenishmentRequestsPage(ReplenishmentService requests,
                                     InventoryService inventory,
                                     NetworkService network) {
        if (requests == null || inventory == null || network == null) {
            throw new IllegalArgumentException("Request, inventory and network services are required");
        }

        this.requests = requests;
        this.inventory = inventory;
        this.network = network;

        setLayout(new BorderLayout(0, 7));
        setBackground(background);

        JPanel upper = new JPanel(new BorderLayout(0, 7));
        upper.setOpaque(false);

        JPanel heading = new JPanel(new BorderLayout(15, 0));
        heading.setOpaque(false);

        JPanel headingText = new JPanel();
        headingText.setOpaque(false);
        headingText.setLayout(new BoxLayout(headingText, BoxLayout.Y_AXIS));

        headingText.add(label("Request queue",
                13, Font.PLAIN, muted));

        heading.add(headingText, BorderLayout.WEST);

        JButton newRequest = button("+ New Request", green, Color.WHITE);
        newRequest.addActionListener(e -> addRequest());
        heading.add(newRequest, BorderLayout.EAST);
        upper.add(heading, BorderLayout.NORTH);

        JPanel statistics = new JPanel(new GridLayout(1, 4, 12, 0));
        statistics.setOpaque(false);
        statistics.add(statCard("Open requests", openCount));
        statistics.add(statCard("Critical priority", criticalCount));
        statistics.add(statCard("Partially fulfilled", partialCount));
        statistics.add(statCard("All requests", totalCount));
        upper.add(statistics, BorderLayout.CENTER);

        add(upper, BorderLayout.NORTH);

        JPanel card = new JPanel(new BorderLayout(0, 7));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(border),
                new EmptyBorder(8, 10, 8, 10)));

        JPanel toolbar = new JPanel(new BorderLayout(9, 0));
        toolbar.setOpaque(false);

        searchField.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        searchField.setToolTipText("Search request, store, product or status");
        searchField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(border),
                new EmptyBorder(8, 10, 8, 10)));
        searchField.addActionListener(e -> refreshTable());
        toolbar.add(searchField, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 0));
        actions.setOpaque(false);

        openOnly.setOpaque(false);
        openOnly.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        openOnly.setForeground(ink);
        openOnly.addActionListener(e -> refreshTable());

        JButton search = button("Search", navy, Color.WHITE);
        search.addActionListener(e -> refreshTable());

        JButton clear = button("Show All", new Color(237, 243, 247), ink);
        clear.addActionListener(e -> {
            searchField.setText("");
            openOnly.setSelected(false);
            refreshTable();
        });

        actions.add(openOnly);
        actions.add(search);
        actions.add(clear);
        toolbar.add(actions, BorderLayout.EAST);

        JPanel tools = new JPanel(new BorderLayout(0, 7));
        tools.setOpaque(false);
        tools.add(toolbar, BorderLayout.NORTH);

        JPanel requestActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        requestActions.setOpaque(false);

        JButton details = button("View Details", new Color(237, 243, 247), ink);
        details.addActionListener(e -> showDetails());

        JButton priority = button("Change Priority", new Color(231, 247, 240), green);
        priority.addActionListener(e -> changePriority());

        JButton cancel = button("Cancel Request",
                new Color(255, 238, 238), new Color(169, 47, 57));
        cancel.addActionListener(e -> cancelRequest());

        requestActions.add(details);
        requestActions.add(priority);
        requestActions.add(cancel);
        tools.add(requestActions, BorderLayout.SOUTH);
        card.add(tools, BorderLayout.NORTH);

        tableModel = new DefaultTableModel(new String[]{
                "Request ID", "Store", "Product", "Requested", "Allocated",
                "Remaining", "Priority", "Deadline", "Status"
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
        table.setFillsViewportHeight(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setSelectionBackground(new Color(225, 247, 238));
        table.setSelectionForeground(ink);
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        table.getTableHeader().setBackground(new Color(239, 245, 248));
        table.getTableHeader().setForeground(ink);
        table.getTableHeader().setPreferredSize(new Dimension(0, 30));
        table.getColumnModel().getColumn(2).setPreferredWidth(165);
        table.getColumnModel().getColumn(7).setPreferredWidth(108);
        table.getColumnModel().getColumn(8).setPreferredWidth(132);

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(border));
        scroll.getViewport().setBackground(Color.WHITE);
        card.add(scroll, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        resultsLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        resultsLabel.setForeground(muted);
        footer.add(resultsLabel, BorderLayout.WEST);

        card.add(footer, BorderLayout.SOUTH);
        add(card, BorderLayout.CENTER);

        refreshTable();
    }

    private void addRequest() {
        List<Store> stores = new ArrayList<>(network.getAllStores());
        List<Product> products = new ArrayList<>(inventory.getAllProducts());

        stores.sort(Comparator.comparing(Store::getStoreId));
        products.sort(Comparator.comparing(Product::getProductCode));

        if (stores.isEmpty() || products.isEmpty()) {
            warning("Add at least one retail store and one product before creating a request.");
            return;
        }

        JTextField idField = new JTextField(nextRequestId());

        JComboBox<Store> storeBox =
                new JComboBox<>(stores.toArray(new Store[0]));

        JComboBox<Product> productBox =
                new JComboBox<>(products.toArray(new Product[0]));

        JSpinner requested = new JSpinner(
                new SpinnerNumberModel(1, 1, 10000000, 1));

        JSpinner currentStock = new JSpinner(
                new SpinnerNumberModel(0, 0, 10000000, 1));

        JSpinner expectedDemand = new JSpinner(
                new SpinnerNumberModel(0, 0, 10000000, 1));

        JComboBox<Integer> priority =
                new JComboBox<>(new Integer[]{5, 4, 3, 2, 1});

        priority.setSelectedItem(3);

        JTextField deadlineField =
                new JTextField(LocalDate.now().plusDays(2).toString());

        JPanel form = new JPanel(new GridLayout(8, 2, 12, 12));
        form.setBorder(new EmptyBorder(8, 10, 8, 10));

        form.add(new JLabel("Request ID"));
        form.add(idField);

        form.add(new JLabel("Store"));
        form.add(storeBox);

        form.add(new JLabel("Product"));
        form.add(productBox);

        form.add(new JLabel("Units requested"));
        form.add(requested);

        form.add(new JLabel("Reported current stock"));
        form.add(currentStock);

        form.add(new JLabel("Expected demand"));
        form.add(expectedDemand);

        form.add(new JLabel("Priority (5 = critical)"));
        form.add(priority);

        form.add(new JLabel("Deadline (yyyy-MM-dd)"));
        form.add(deadlineField);

        while (true) {
            int choice = JOptionPane.showConfirmDialog(
                    this, form, "New Replenishment Request",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);

            if (choice != JOptionPane.OK_OPTION) {
                return;
            }

            String id = idField.getText().trim().toUpperCase(Locale.ROOT);
            Store store = (Store) storeBox.getSelectedItem();
            Product product = (Product) productBox.getSelectedItem();

            if (id.isBlank() || store == null || product == null) {
                warning("Please complete the request details.");
                continue;
            }

            LocalDateTime deadline;

            try {
                deadline = LocalDate.parse(
                        deadlineField.getText().trim()).atTime(18, 0);

            } catch (DateTimeParseException e) {
                warning("Enter the deadline in yyyy-MM-dd format, for example 2026-12-10.");
                continue;
            }

            if (!deadline.isAfter(LocalDateTime.now())) {
                warning("The delivery deadline must be in the future.");
                continue;
            }

            try {
                ReplenishmentRequest request = new ReplenishmentRequest(
                        id,
                        store.getStoreId(),
                        product.getProductCode(),
                        (Integer) requested.getValue(),
                        (Integer) currentStock.getValue(),
                        (Integer) expectedDemand.getValue(),
                        (Integer) priority.getSelectedItem(),
                        deadline
                );

                if (!requests.submit(request)) {
                    warning("This request ID already exists, or its store or product is unavailable.");
                    continue;
                }

                searchField.setText("");
                openOnly.setSelected(false);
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

    private void changePriority() {
        RequestInfo selected = selectedRequest();

        if (selected == null) {
            return;
        }

        if (!isOpen(selected)) {
            warning("Completed or cancelled requests cannot be reprioritised.");
            return;
        }

        JSpinner value = new JSpinner(new SpinnerNumberModel(
                selected.priority(), 1, 5, 1));

        int choice = JOptionPane.showConfirmDialog(
                this, value, "Change Priority - " + selected.requestId(),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);

        if (choice != JOptionPane.OK_OPTION) {
            return;
        }

        try {
            if (!requests.changePriority(
                    selected.requestId(), (Integer) value.getValue())) {

                warning("The priority could not be updated.");
                return;
            }

            refreshTable();

        } catch (IllegalStateException e) {
            error(e.getMessage());
        }
    }

    private void cancelRequest() {
        RequestInfo selected = selectedRequest();

        if (selected == null) {
            return;
        }

        if (!isOpen(selected)) {
            warning("This request is already closed.");
            return;
        }

        int answer = JOptionPane.showConfirmDialog(
                this, "Cancel request " + selected.requestId() + "?",
                "Confirm Cancellation", JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);

        if (answer != JOptionPane.YES_OPTION) {
            return;
        }

        try {
            if (!requests.cancel(selected.requestId())) {
                warning("The request could not be cancelled.");
                return;
            }

            refreshTable();

        } catch (IllegalStateException e) {
            error(e.getMessage());
        }
    }

    private void showDetails() {
        RequestInfo selected = selectedRequest();

        if (selected == null) {
            return;
        }

        Store store = network.findStore(selected.storeId());
        Product product = inventory.findProduct(selected.productCode());

        JPanel details = new JPanel(new GridLayout(0, 2, 12, 10));
        details.setBorder(new EmptyBorder(8, 10, 8, 10));

        addDetail(details, "Request ID", selected.requestId());

        addDetail(details, "Store", store == null
                ? selected.storeId()
                : store.getStoreId() + " - " + store.getName());

        addDetail(details, "Product", product == null
                ? selected.productCode()
                : product.getProductCode() + " - " + product.getName());

        addDetail(details, "Requested", selected.requested() + " units");
        addDetail(details, "Allocated", selected.allocated() + " units");
        addDetail(details, "Remaining", selected.remaining() + " units");
        addDetail(details, "Reported stock", selected.currentStock() + " units");
        addDetail(details, "Expected demand", selected.expectedDemand() + " units");
        addDetail(details, "Priority", priorityText(selected.priority()));
        addDetail(details, "Deadline",
                selected.deadline().toString().replace('T', ' '));
        addDetail(details, "Status", statusText(selected.status()));

        JOptionPane.showMessageDialog(
                this, details, "Request Details", JOptionPane.PLAIN_MESSAGE);
    }

    private void addDetail(JPanel panel, String title, String value) {
        panel.add(label(title, 12, Font.BOLD, ink));
        panel.add(label(value, 12, Font.PLAIN, muted));
    }

    private RequestInfo selectedRequest() {
        int row = table.getSelectedRow();

        if (row < 0) {
            warning("Select a request from the table first.");
            return null;
        }

        String id = String.valueOf(tableModel.getValueAt(row, 0));
        RequestInfo request = requests.findRequest(id);

        if (request == null) {
            warning("This request is no longer available.");
        }

        return request;
    }

    public void refreshTable() {
        List<RequestInfo> all = requests.getAllRequests();
        List<RequestInfo> ordered =
                new ArrayList<>(requests.getOpenRequestsByPriority());

        for (RequestInfo request : all) {
            if (!isOpen(request)) {
                ordered.add(request);
            }
        }

        int open = 0;
        int critical = 0;
        int partial = 0;

        for (RequestInfo request : all) {
            if (isOpen(request)) {
                open++;

                if (request.priority() == 5) {
                    critical++;
                }

                if (request.status()
                        == ReplenishmentRequest.Status.PARTIALLY_FULFILLED) {
                    partial++;
                }
            }
        }

        openCount.setText(String.valueOf(open));
        criticalCount.setText(String.valueOf(critical));
        partialCount.setText(String.valueOf(partial));
        totalCount.setText(String.valueOf(all.size()));

        String query = searchField.getText()
                .trim().toLowerCase(Locale.ROOT);

        tableModel.setRowCount(0);
        int shown = 0;

        for (RequestInfo request : ordered) {
            if (openOnly.isSelected() && !isOpen(request)) {
                continue;
            }

            Store store = network.findStore(request.storeId());
            Product product = inventory.findProduct(request.productCode());

            String storeName = store == null ? "" : store.getName();
            String productName = product == null ? "" : product.getName();
            String status = statusText(request.status());

            String searchable = (
                    request.requestId() + " "
                    + request.storeId() + " "
                    + storeName + " "
                    + request.productCode() + " "
                    + productName + " "
                    + status
            ).toLowerCase(Locale.ROOT);

            if (!searchable.contains(query)) {
                continue;
            }

            tableModel.addRow(new Object[]{
                request.requestId(),
                request.storeId(),
                request.productCode()
                    + (productName.isBlank() ? "" : " - " + productName),
                request.requested(),
                request.allocated(),
                request.remaining(),
                priorityText(request.priority()),
                request.deadline().toLocalDate().toString(),
                status
            });

            shown++;
        }

        resultsLabel.setText(
                "Showing " + shown + " of " + all.size() + " requests");
    }

    private String nextRequestId() {
        int number = 1;

        while (requests.findRequest(
                String.format("REQ%03d", number)) != null) {
            number++;
        }

        return String.format("REQ%03d", number);
    }

    private boolean isOpen(RequestInfo request) {
        return request.status() == ReplenishmentRequest.Status.PENDING
                || request.status()
                    == ReplenishmentRequest.Status.PARTIALLY_FULFILLED;
    }

    private String statusText(ReplenishmentRequest.Status status) {
        return switch (status) {
            case PENDING -> "Pending";
            case PARTIALLY_FULFILLED -> "Partially fulfilled";
            case FULFILLED -> "Fulfilled";
            case CANCELLED -> "Cancelled";
        };
    }

    private String priorityText(int priority) {
        return switch (priority) {
            case 5 -> "5 - Critical";
            case 4 -> "4 - High";
            case 3 -> "3 - Medium";
            case 2 -> "2 - Normal";
            default -> "1 - Low";
        };
    }

    private JPanel statCard(String title, JLabel value) {
        JPanel card = new JPanel(new BorderLayout(0, 5));
        card.setBackground(Color.WHITE);

        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(border),
                new EmptyBorder(8, 10, 8, 10)));

        card.add(label(title, 12, Font.PLAIN, muted), BorderLayout.NORTH);

        value.setFont(new Font("Segoe UI", Font.BOLD, 25));
        value.setForeground(ink);

        card.add(value, BorderLayout.CENTER);

        return card;
    }

    private JLabel label(String value, int size, int style, Color color) {
        JLabel label = new JLabel(value);
        label.setFont(new Font("Segoe UI", style, size));
        label.setForeground(color);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        return label;
    }

    private JButton button(String text, Color bg, Color fg) {
        JButton button = new JButton(text);
        button.setFont(new Font("Segoe UI", Font.BOLD, 12));
        button.setBackground(bg);
        button.setForeground(fg);
        button.setFocusPainted(false);
        button.setBorder(new EmptyBorder(8, 10, 8, 10));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return button;
    }

    private void warning(String message) {
        JOptionPane.showMessageDialog(
                this, message, "Replenishment Requests",
                JOptionPane.WARNING_MESSAGE);
    }

    private void error(String message) {
        JOptionPane.showMessageDialog(
                this, message, "Request Save Error",
                JOptionPane.ERROR_MESSAGE);
    }
}
