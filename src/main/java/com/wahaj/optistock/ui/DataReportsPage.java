
package com.wahaj.optistock.ui;

import com.wahaj.optistock.service.ReportsService;
import com.wahaj.optistock.service.ReportsService.ExportResult;
import com.wahaj.optistock.service.ReportsService.ReportSummary;
import com.wahaj.optistock.service.ReportsService.ReportType;
import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;

public class DataReportsPage extends JPanel {

    private static final Color GREEN = new Color(0, 159, 112);
    private static final Color NAVY = new Color(18, 37, 57);
    private static final Color BACKGROUND = new Color(245, 248, 251);
    private static final Color INK = new Color(32, 51, 72);
    private static final Color MUTED = new Color(108, 127, 146);
    private static final Color BORDER = new Color(222, 231, 237);

    private final ReportsService reports;
    private final JLabel productsValue = new JLabel("—");
    private final JLabel storesValue = new JLabel("—");
    private final JLabel centresValue = new JLabel("—");
    private final JLabel stockValue = new JLabel("—");
    private final JLabel alertsValue = new JLabel("—");
    private final JLabel requestsValue = new JLabel("—");
    private final JLabel unitsInfo = label("", 11, Font.PLAIN, MUTED);
    private final JLabel requestsInfo = label("", 11, Font.PLAIN, MUTED);
    private final JLabel demandInfo = label("", 11, Font.PLAIN, MUTED);
    private final JLabel selectedInfo = label(
            "", 12, Font.PLAIN, MUTED);
    private final JLabel status = label(
            "Ready", 12, Font.BOLD, INK);

    private final JButton refreshButton = button(
            "Refresh Summary", NAVY, Color.WHITE);
    private final JButton singleButton = button(
            "Export Selected CSV", GREEN, Color.WHITE);
    private final JButton allButton = button(
            "Export All Reports", NAVY, Color.WHITE);
    private final JButton openButton = button(
            "Open Export Folder", new Color(234, 243, 247), INK);

    private final JProgressBar progress = new JProgressBar();
    private final DefaultTableModel reportModel;
    private final JTable reportTable;

    private boolean busy;
    private Path lastExportFolder;

    public DataReportsPage(ReportsService reports) {
        if (reports == null) {
            throw new IllegalArgumentException(
                    "Reports service is required");
        }

        this.reports = reports;

        setBackground(BACKGROUND);
        setLayout(new BorderLayout(0, 7));

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));

        JPanel heading = new JPanel(new BorderLayout(12, 0));
        heading.setOpaque(false);
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));

        titles.add(label(
                "Operational reports",
                13, Font.PLAIN, MUTED));

        heading.add(titles, BorderLayout.WEST);
        heading.add(refreshButton, BorderLayout.EAST);

        top.add(heading);
        top.add(Box.createVerticalStrut(6));

        JPanel metrics = new JPanel(new GridLayout(2, 3, 11, 10));
        metrics.setOpaque(false);
        metrics.setAlignmentX(Component.LEFT_ALIGNMENT);

        metrics.add(metric("Products", productsValue));
        metrics.add(metric("Retail Stores", storesValue));
        metrics.add(metric("Distribution Centres", centresValue));
        metrics.add(metric("Stock Records", stockValue));
        metrics.add(metric("Low-Stock Alerts", alertsValue));
        metrics.add(metric("Open Requests", requestsValue));

        metrics.setMaximumSize(new Dimension(Integer.MAX_VALUE, metrics.getPreferredSize().height + 4));
        top.add(metrics);
        top.add(Box.createVerticalStrut(6));

        JPanel totals = new JPanel(new GridLayout(1, 3, 10, 0));
        totals.setOpaque(false);
        totals.setAlignmentX(Component.LEFT_ALIGNMENT);
        totals.add(unitsInfo);
        totals.add(requestsInfo);
        totals.add(demandInfo);

        top.add(totals);
        add(top, BorderLayout.NORTH);

        reportModel = new DefaultTableModel(new String[]{
            "Report", "CSV Filename", "Includes"
        }, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        for (ReportType type : ReportType.values()) {
            reportModel.addRow(new Object[]{
                type.getDisplayName(),
                type.getFileName(),
                description(type)
            });
        }

        reportTable = new JTable(reportModel);
        reportTable.setFont(
                new Font("Segoe UI", Font.PLAIN, 12));
        reportTable.setRowHeight(28);
        reportTable.setShowGrid(false);
        reportTable.setFillsViewportHeight(true);

        reportTable.setSelectionMode(
                ListSelectionModel.SINGLE_SELECTION);
        reportTable.setSelectionBackground(
                new Color(227, 247, 239));
        reportTable.setSelectionForeground(INK);

        reportTable.getTableHeader().setFont(
                new Font("Segoe UI", Font.BOLD, 12));
        reportTable.getTableHeader().setBackground(
                new Color(238, 244, 248));
        reportTable.getTableHeader().setForeground(INK);
        reportTable.getTableHeader().setPreferredSize(new Dimension(0, 30));

        reportTable.getColumnModel()
                .getColumn(0).setPreferredWidth(180);
        reportTable.getColumnModel()
                .getColumn(1).setPreferredWidth(195);
        reportTable.getColumnModel()
                .getColumn(2).setPreferredWidth(350);

        reportTable.getSelectionModel()
                .addListSelectionListener(e -> {
                    if (!e.getValueIsAdjusting()) {
                        updateSelection();
                    }
                });

        reportTable.addMouseListener(
                new java.awt.event.MouseAdapter() {
                    @Override
                    public void mouseClicked(
                            java.awt.event.MouseEvent e) {

                        if (e.getClickCount() == 2 && !busy) {
                            exportSelected();
                        }
                    }
                });

        JPanel directory = whitePanel();
        directory.setLayout(new BorderLayout(0, 7));

        JPanel directoryTitle = new JPanel(new BorderLayout());
        directoryTitle.setOpaque(false);

        directoryTitle.add(
                label("Available CSV Reports",
                        16, Font.BOLD, INK),
                BorderLayout.WEST);

        directoryTitle.add(
                label("8 EXPORT OPTIONS",
                        10, Font.BOLD, MUTED),
                BorderLayout.EAST);

        directory.add(directoryTitle, BorderLayout.NORTH);

        JScrollPane scroll = new JScrollPane(reportTable);
        scroll.setBorder(
                BorderFactory.createLineBorder(BORDER));
        scroll.getViewport().setBackground(Color.WHITE);

        directory.add(scroll, BorderLayout.CENTER);

        JPanel selection = new JPanel(new BorderLayout());
        selection.setOpaque(false);

        selection.add(selectedInfo, BorderLayout.WEST);


        directory.add(selection, BorderLayout.SOUTH);
        add(directory, BorderLayout.CENTER);

        JPanel footer = new JPanel();
        footer.setOpaque(false);
        footer.setLayout(new BoxLayout(
                footer, BoxLayout.Y_AXIS));

        JPanel actions = new JPanel(
                new FlowLayout(FlowLayout.LEFT, 9, 0));
        actions.setOpaque(false);
        actions.setAlignmentX(Component.LEFT_ALIGNMENT);

        actions.add(singleButton);
        actions.add(allButton);
        actions.add(openButton);

        footer.add(actions);
        footer.add(Box.createVerticalStrut(9));

        JPanel progressRow = new JPanel(
                new BorderLayout(12, 0));
        progressRow.setOpaque(false);
        progressRow.setAlignmentX(Component.LEFT_ALIGNMENT);

        progress.setIndeterminate(true);
        progress.setPreferredSize(new Dimension(100, 12));
        progress.setVisible(false);

        progressRow.add(status, BorderLayout.CENTER);
        progressRow.add(progress, BorderLayout.EAST);

        footer.add(progressRow);


        add(footer, BorderLayout.SOUTH);

        refreshButton.addActionListener(
                e -> refreshSummary());
        singleButton.addActionListener(
                e -> exportSelected());
        allButton.addActionListener(
                e -> exportAll());
        openButton.addActionListener(
                e -> openExportFolder());

        reportTable.setRowSelectionInterval(0, 0);

        updateSelection();
        refreshSummary();
        updateButtons();
    }

    public void refreshSummary() {
        try {
            ReportSummary summary = reports.getSummary();

            productsValue.setText(
                    number(summary.products()));
            storesValue.setText(
                    number(summary.stores()));
            centresValue.setText(
                    number(summary.centres()));
            stockValue.setText(
                    number(summary.stockRecords()));
            alertsValue.setText(
                    number(summary.lowStockRecords()));
            requestsValue.setText(
                    number(summary.openRequests()));

            unitsInfo.setText(
                    "Store stock: " + number(summary.storeStockUnits())
                    + "  |  Warehouse: "
                    + number(summary.warehouseStockUnits()));

            requestsInfo.setText(
                    "Fulfilled: " + number(summary.fulfilledRequests())
                    + "  |  Cancelled: "
                    + number(summary.cancelledRequests()));

            demandInfo.setText(
                    "Demand: " + number(summary.manualObservations())
                    + " manual / "
                    + number(summary.simulatedObservations())
                    + " simulated");

            status.setText(
                    "Ready");

        } catch (RuntimeException e) {
            showError(
                    "Unable to load reporting totals", e);
        }
    }

    private void updateSelection() {
        ReportType selected = selectedType();

        selectedInfo.setText(
                selected == null
                        ? ""
                        : "Selected: "
                        + selected.getDisplayName()
                        + "  •  "
                        + selected.getFileName());

        updateButtons();
    }

    private ReportType selectedType() {
        int viewRow = reportTable.getSelectedRow();

        if (viewRow < 0) {
            return null;
        }

        int modelRow =
                reportTable.convertRowIndexToModel(viewRow);

        return ReportType.values()[modelRow];
    }

    private void exportSelected() {
        if (busy) {
            return;
        }

        ReportType type = selectedType();

        if (type == null) {
            warning(
                    "Select a report from the table first.");
            return;
        }

        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(
                "Export " + type.getDisplayName());
        chooser.setSelectedFile(
                new File(type.getFileName()));
        chooser.setFileSelectionMode(
                JFileChooser.FILES_ONLY);

        if (chooser.showSaveDialog(this)
                != JFileChooser.APPROVE_OPTION) {
            return;
        }

        Path target = chooser.getSelectedFile()
                .toPath().toAbsolutePath();

        if (!target.getFileName().toString()
                .toLowerCase(Locale.ROOT)
                .endsWith(".csv")) {

            target = target.resolveSibling(
                    target.getFileName().toString() + ".csv");
        }

        if (Files.exists(target)) {
            warning(
                    "This file already exists and will not be overwritten. "
                    + "Choose a different filename.");
            return;
        }

        Path destination = target;

        runExport(() -> {
            Path exported =
                    reports.exportCsv(type, destination);

            return new ExportOutcome(
                    exported.getParent(),
                    1,
                    type.getDisplayName()
                    + " exported to "
                    + exported.getFileName());
        });
    }

    private void exportAll() {
        if (busy) {
            return;
        }

        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(
                "Choose Where to Save the Report Pack");

        chooser.setFileSelectionMode(
                JFileChooser.DIRECTORIES_ONLY);
        chooser.setAcceptAllFileFilterUsed(false);

        if (chooser.showSaveDialog(this)
                != JFileChooser.APPROVE_OPTION) {
            return;
        }

        Path folder = chooser.getSelectedFile()
                .toPath().toAbsolutePath();

        runExport(() -> {
            ExportResult exported =
                    reports.exportAll(folder);

            return new ExportOutcome(
                    exported.folder(),
                    exported.files().size(),
                    exported.files().size()
                    + " CSV reports exported");
        });
    }

    private void runExport(
            Callable<ExportOutcome> operation) {

        setBusy(true);
        status.setText("Preparing report files...");

        SwingWorker<ExportOutcome, Void> worker =
                new SwingWorker<>() {

            @Override
            protected ExportOutcome doInBackground()
                    throws Exception {

                return operation.call();
            }

            @Override
            protected void done() {
                try {
                    ExportOutcome outcome = get();

                    lastExportFolder = outcome.folder();
                    status.setText(outcome.message());

                    JOptionPane.showMessageDialog(
                            DataReportsPage.this,
                            outcome.message()
                            + "\n\nLocation: "
                            + outcome.folder(),
                            "Export Complete",
                            JOptionPane.INFORMATION_MESSAGE);

                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    status.setText("Export interrupted.");

                } catch (ExecutionException e) {
                    status.setText("Report export failed.");

                    Throwable cause = e.getCause() == null
                            ? e : e.getCause();

                    showError(
                            "Unable to export report", cause);

                } finally {
                    setBusy(false);
                }
            }
        };

        worker.execute();
    }

    private void openExportFolder() {
        if (lastExportFolder == null
                || !Desktop.isDesktopSupported()
                || !Desktop.getDesktop().isSupported(
                        Desktop.Action.OPEN)) {

            warning(
                    "No export folder is available to open.");
            return;
        }

        try {
            Desktop.getDesktop().open(
                    lastExportFolder.toFile());

        } catch (IOException | SecurityException e) {
            showError(
                    "Unable to open the export folder", e);
        }
    }

    private void setBusy(boolean value) {
        busy = value;
        progress.setVisible(value);
        updateButtons();
    }

    private void updateButtons() {
        refreshButton.setEnabled(!busy);
        singleButton.setEnabled(
                !busy && selectedType() != null);
        allButton.setEnabled(!busy);
        reportTable.setEnabled(!busy);

        openButton.setEnabled(
                !busy
                && lastExportFolder != null
                && Desktop.isDesktopSupported()
                && Desktop.getDesktop().isSupported(
                        Desktop.Action.OPEN));
    }

    private static String description(ReportType type) {
        return switch (type) {
            case SUMMARY ->
                "Operational totals and statistics";

            case PRODUCTS ->
                "Codes, names, categories and suppliers";

            case RETAIL_STORES ->
                "Retail store names and locations";

            case DISTRIBUTION_CENTRES ->
                "Warehouse names and locations";

            case STOCK_LEVELS ->
                "Stock quantities, thresholds and warnings";

            case REPLENISHMENT_REQUESTS ->
                "Requests, priorities, deadlines and allocations";

            case MANUAL_DEMAND ->
                "Manually recorded daily product demand";

            case SIMULATED_DEMAND ->
                "Demand generated by simulation runs";
        };
    }

    private static String number(long value) {
        return NumberFormat
                .getIntegerInstance(Locale.UK)
                .format(value);
    }

    private static JPanel whitePanel() {
        JPanel panel = new JPanel();
        panel.setBackground(Color.WHITE);

        panel.setBorder(
                BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(BORDER),
                        new EmptyBorder(8, 10, 8, 10)));

        return panel;
    }

    private static JPanel metric(
            String title, JLabel value) {

        JPanel card = whitePanel();
        card.setLayout(new BorderLayout(0, 5));

        card.setBorder(
                BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(BORDER),
                        new EmptyBorder(8, 10, 8, 10)));

        card.add(
                label(title, 11, Font.PLAIN, MUTED),
                BorderLayout.NORTH);

        value.setFont(
                new Font("Segoe UI", Font.BOLD, 21));
        value.setForeground(INK);

        card.add(value, BorderLayout.CENTER);

        return card;
    }

    private static JLabel label(
            String value, int size,
            int style, Color color) {

        JLabel result = new JLabel(value);
        result.setFont(
                new Font("Segoe UI", style, size));
        result.setForeground(color);
        result.setAlignmentX(
                Component.LEFT_ALIGNMENT);

        return result;
    }

    private static JButton button(
            String title, Color bg, Color fg) {

        JButton result = new JButton(title);

        result.setFont(
                new Font("Segoe UI", Font.BOLD, 12));
        result.setBackground(bg);
        result.setForeground(fg);
        result.setFocusPainted(false);

        result.setBorder(
                new EmptyBorder(8, 10, 8, 10));

        result.setCursor(
                Cursor.getPredefinedCursor(
                        Cursor.HAND_CURSOR));

        return result;
    }

    private void warning(String message) {
        JOptionPane.showMessageDialog(
                this,
                message,
                "Data & Reports",
                JOptionPane.WARNING_MESSAGE);
    }

    private void showError(
            String title, Throwable error) {

        String detail = error.getMessage();

        JOptionPane.showMessageDialog(
                this,
                title
                + (detail == null
                        ? "."
                        : ": " + detail),
                "Reports Error",
                JOptionPane.ERROR_MESSAGE);
    }

    private record ExportOutcome(
            Path folder, int files, String message) {
    }
}
