
package com.wahaj.optistock.ui;

import com.wahaj.optistock.algorithm.StockAllocationAlgorithm.Allocation;
import com.wahaj.optistock.algorithm.StockAllocationAlgorithm.Plan;
import com.wahaj.optistock.algorithm.StockAllocationAlgorithm.Strategy;
import com.wahaj.optistock.service.AllocationService;
import java.awt.*;
import java.util.Locale;
import java.util.Objects;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;

public class StockAllocationPage extends JPanel {

    private static final Color GREEN = new Color(0, 159, 112);
    private static final Color NAVY = new Color(18, 37, 57);
    private static final Color BACKGROUND = new Color(245, 248, 251);
    private static final Color INK = new Color(32, 51, 72);
    private static final Color MUTED = new Color(108, 127, 146);
    private static final Color BORDER = new Color(222, 231, 237);

    private final AllocationService service;

    private final JComboBox<Strategy> strategies =
            new JComboBox<>(Strategy.values());

    private final JLabel requested = label("—", 21, Font.BOLD, INK);
    private final JLabel allocated = label("—", 21, Font.BOLD, INK);
    private final JLabel remaining = label("—", 21, Font.BOLD, INK);
    private final JLabel coverage = label("—", 21, Font.BOLD, INK);

    private final JLabel detail = label("", 11, Font.PLAIN, MUTED);
    private final JLabel status = label("Ready", 12, Font.BOLD, INK);

    private final JLabel transferInfo =
            label("No preview yet", 12, Font.PLAIN, MUTED);

    private final JLabel comparisonInfo =
            label("Run a comparison to see all three strategies.",
                    12, Font.PLAIN, MUTED);

    private final JButton apply =
            button("Apply Allocation", GREEN, Color.WHITE);

    private final JTabbedPane results = new JTabbedPane();

    private final DefaultTableModel transfers = model(
            "Request ID",
            "Destination Store",
            "Product",
            "From Centre",
            "Allocated Units"
    );

    private final DefaultTableModel comparison = model(
            "Strategy",
            "Requested",
            "Allocated",
            "Unmet",
            "Full",
            "Partial",
            "Unfilled",
            "Coverage"
    );

    private Plan currentPreview;

    public StockAllocationPage(AllocationService service) {
        this.service = Objects.requireNonNull(service);

        setLayout(new BorderLayout(0, 8));
        setBackground(BACKGROUND);

        JPanel top = new JPanel(new BorderLayout(0, 8));
        top.setOpaque(false);

        JPanel controls = card();
        controls.setLayout(new BorderLayout(0, 5));

        JPanel row = new JPanel(new BorderLayout(10, 0));
        row.setOpaque(false);

        JPanel choice = new JPanel(
                new FlowLayout(FlowLayout.LEFT, 6, 0)
        );

        choice.setOpaque(false);
        choice.add(label("Strategy", 12, Font.BOLD, INK));

        strategies.setPreferredSize(new Dimension(165, 29));

        strategies.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(
                    JList<?> list,
                    Object value,
                    int index,
                    boolean selected,
                    boolean focused) {

                JLabel cell = (JLabel) super.getListCellRendererComponent(
                        list, value, index, selected, focused
                );

                if (value instanceof Strategy strategy) {
                    cell.setText(name(strategy));
                }

                return cell;
            }
        });

        choice.add(strategies);
        row.add(choice, BorderLayout.WEST);

        JPanel buttons = new JPanel(
                new FlowLayout(FlowLayout.RIGHT, 6, 0)
        );

        buttons.setOpaque(false);

        JButton preview =
                button("Preview Plan", NAVY, Color.WHITE);

        JButton compare = button(
                "Compare Strategies",
                new Color(236, 243, 247),
                INK
        );

        buttons.add(preview);
        buttons.add(compare);
        buttons.add(apply);

        row.add(buttons, BorderLayout.EAST);

        controls.add(row, BorderLayout.CENTER);
        controls.add(detail, BorderLayout.SOUTH);

        top.add(controls, BorderLayout.NORTH);

        JPanel metrics = new JPanel(new GridLayout(1, 4, 9, 0));
        metrics.setOpaque(false);

        metrics.add(metric("Units Requested", requested));
        metrics.add(metric("Units Allocated", allocated));
        metrics.add(metric("Unmet Demand", remaining));
        metrics.add(metric("Coverage", coverage));

        top.add(metrics, BorderLayout.CENTER);

        add(top, BorderLayout.NORTH);

        results.addTab(
                "Proposed Transfers",
                resultPanel(transfers, transferInfo)
        );

        results.addTab(
                "Strategy Comparison",
                resultPanel(comparison, comparisonInfo)
        );

        results.setFont(new Font("Segoe UI", Font.BOLD, 12));

        add(results, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout(0, 3));
        footer.setOpaque(false);
        footer.add(status, BorderLayout.NORTH);

        add(footer, BorderLayout.SOUTH);

        apply.setEnabled(false);

        preview.addActionListener(e -> previewPlan());

        compare.addActionListener(e -> compareStrategies());

        apply.addActionListener(e -> applyPlan());

        strategies.addActionListener(e -> {
            updateDescription();
            previewPlan();
            updateComparison(false);
        });

        updateDescription();
    }

    private Strategy selected() {
        return (Strategy) strategies.getSelectedItem();
    }

    private void updateDescription() {
        detail.setText(switch (selected()) {
            case PRIORITY_FIRST ->
                "Highest priority and earliest deadline first.";
            case BALANCED ->
                "Share stock evenly across requests for each product.";
            case DEMAND_AWARE ->
                "Consider demand, existing stock and delivery urgency.";
        });
    }

    public void refreshOnEntry() {
        previewPlan();
        updateComparison(false);
        results.setSelectedIndex(0);
    }

    private void clearPreview(String message) {
        currentPreview = null;
        apply.setEnabled(false);
        transfers.setRowCount(0);

        for (JLabel value : new JLabel[]{
            requested, allocated, remaining, coverage
        }) {
            value.setText("—");
        }

        transferInfo.setText("No current preview");
        status.setText(message);
    }

    private void display(Plan plan) {
        currentPreview = plan;
        transfers.setRowCount(0);

        for (Allocation transfer : plan.allocations()) {
            transfers.addRow(new Object[]{
                transfer.requestId(),
                transfer.storeId(),
                transfer.productCode(),
                transfer.centreId(),
                transfer.quantity()
            });
        }

        requested.setText(Long.toString(plan.requestedUnits()));
        allocated.setText(Long.toString(plan.allocatedUnits()));
        remaining.setText(Long.toString(plan.remainingDemand()));
        coverage.setText(percent(plan));

        transferInfo.setText(
                plan.allocations().size() + " proposed transfers"
        );

        apply.setEnabled(!plan.allocations().isEmpty());

        if (plan.requestedUnits() == 0) {
            status.setText("No outstanding requests.");
        } else if (plan.allocations().isEmpty()) {
            status.setText(
                    "No matching warehouse stock for outstanding requests."
            );
        } else {
            status.setText(
                    plan.fullyCovered() + " fully covered / "
                    + plan.partiallyCovered() + " partial / "
                    + plan.unfilled() + " unfilled."
            );
        }

        results.setSelectedIndex(0);
    }

    private void previewPlan() {
        try {
            display(service.preview(selected()));
        } catch (RuntimeException e) {
            clearPreview("Preview failed.");
            error(e);
        }
    }

    private void compareStrategies() {
        updateComparison(true);
    }

    private void updateComparison(boolean openTab) {
        try {
            comparison.setRowCount(0);

            for (Strategy strategy : Strategy.values()) {
                Plan plan = service.preview(strategy);

                comparison.addRow(new Object[]{
                    name(strategy),
                    plan.requestedUnits(),
                    plan.allocatedUnits(),
                    plan.remainingDemand(),
                    plan.fullyCovered(),
                    plan.partiallyCovered(),
                    plan.unfilled(),
                    percent(plan)
                });
            }

            comparisonInfo.setText("Current strategy comparison");

            if (openTab) {
                results.setSelectedIndex(1);
            }

        } catch (RuntimeException e) {
            comparison.setRowCount(0);
            comparisonInfo.setText("Comparison unavailable");
            error(e);
        }
    }

    private void applyPlan() {
        if (currentPreview == null
                || currentPreview.allocations().isEmpty()) {
            return;
        }

        try {
            Plan latest = service.preview(selected());

            if (!latest.equals(currentPreview)) {
                display(latest);

                JOptionPane.showMessageDialog(
                        this,
                        "Data changed. Review the new preview before applying."
                );

                return;
            }

            int confirm = JOptionPane.showConfirmDialog(
                    this,
                    "Apply " + latest.allocatedUnits()
                    + " units across "
                    + latest.allocations().size()
                    + " transfers?\nWarehouse stock will decrease "
                    + "and store stock will increase immediately.",
                    "Confirm Allocation",
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.WARNING_MESSAGE
            );

            if (confirm != JOptionPane.YES_OPTION) {
                return;
            }

            Plan applied = service.apply(selected());

            display(applied);

            currentPreview = null;
            apply.setEnabled(false);

            transferInfo.setText(
                    "Last applied: "
                    + applied.allocations().size()
                    + " transfers"
            );

            status.setText(
                    "Allocation applied: "
                    + applied.allocatedUnits()
                    + " units."
            );

            updateComparison(false);

        } catch (RuntimeException e) {
            clearPreview(
                    "Allocation stopped. Check stock and requests before retrying."
            );

            comparison.setRowCount(0);
            comparisonInfo.setText("No comparison");

            JOptionPane.showMessageDialog(
                    this,
                    "Some transfers may have been saved before the error.\n"
                    + e.getMessage(),
                    "Allocation Error",
                    JOptionPane.ERROR_MESSAGE
            );
        }
    }

    private static String name(Strategy strategy) {
        return switch (strategy) {
            case PRIORITY_FIRST -> "Priority First";
            case BALANCED -> "Balanced Allocation";
            case DEMAND_AWARE -> "Demand Aware";
        };
    }

    private static String percent(Plan plan) {
        if (plan.requestedUnits() == 0) {
            return "—";
        }

        return String.format(
                Locale.UK,
                "%.1f%%",
                plan.allocatedUnits() * 100.0
                / plan.requestedUnits()
        );
    }

    private static DefaultTableModel model(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    private static JPanel card() {
        JPanel panel = new JPanel();
        panel.setBackground(Color.WHITE);

        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER),
                new EmptyBorder(8, 10, 8, 10)
        ));

        return panel;
    }

    private static JPanel metric(String title, JLabel value) {
        JPanel panel = card();
        panel.setLayout(new BorderLayout(0, 3));

        panel.add(
                label(title, 11, Font.PLAIN, MUTED),
                BorderLayout.NORTH
        );

        panel.add(value, BorderLayout.CENTER);

        return panel;
    }

    private static JPanel resultPanel(
            DefaultTableModel model,
            JLabel note) {

        JPanel panel = card();
        panel.setLayout(new BorderLayout(0, 6));

        JTable table = new JTable(model);

        table.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        table.setRowHeight(29);
        table.setFillsViewportHeight(true);
        table.setShowGrid(false);

        table.setSelectionBackground(
                new Color(226, 247, 238)
        );

        table.getTableHeader().setFont(
                new Font("Segoe UI", Font.BOLD, 11)
        );

        table.getTableHeader().setBackground(
                new Color(238, 244, 248)
        );

        table.getColumnModel()
                .getColumn(0)
                .setPreferredWidth(135);

        panel.add(note, BorderLayout.NORTH);
        panel.add(new JScrollPane(table), BorderLayout.CENTER);

        return panel;
    }

    private static JLabel label(
            String text,
            int size,
            int style,
            Color colour) {

        JLabel label = new JLabel(text);
        label.setFont(new Font("Segoe UI", style, size));
        label.setForeground(colour);

        return label;
    }

    private static JButton button(
            String text,
            Color bg,
            Color fg) {

        JButton button = new JButton(text);

        button.setFont(new Font("Segoe UI", Font.BOLD, 12));
        button.setBackground(bg);
        button.setForeground(fg);
        button.setFocusPainted(false);

        button.setBorder(
                new EmptyBorder(8, 10, 8, 10)
        );

        button.setCursor(
                Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        );

        return button;
    }

    private void error(RuntimeException e) {
        JOptionPane.showMessageDialog(
                this,
                e.getMessage(),
                "Allocation Error",
                JOptionPane.ERROR_MESSAGE
        );
    }
}
