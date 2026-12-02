
package com.wahaj.optistock.ui;

import com.wahaj.optistock.analytics.PerformanceTestingEngine;
import com.wahaj.optistock.analytics.PerformanceTestingEngine.BenchmarkReport;
import com.wahaj.optistock.analytics.PerformanceTestingEngine.BenchmarkResult;
import java.awt.*;
import java.awt.geom.Path2D;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutionException;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

public class PerformanceTestingPage extends JPanel {

    private static final Color GREEN = new Color(0, 159, 112);
    private static final Color NAVY = new Color(18, 37, 57);
    private static final Color INK = new Color(32, 51, 72);
    private static final Color MUTED = new Color(108, 127, 146);
    private static final Color BORDER = new Color(222, 231, 237);
    private static final Color BACKGROUND = new Color(245, 248, 251);
    private static final String[] CATEGORIES = {"Searching", "Sorting", "Allocation"};
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm");

    private final PerformanceTestingEngine engine;
    private final JTextField seedField = new JTextField("2511698", 12);
    private final JButton runButton = button("Run Benchmarks", GREEN, Color.WHITE);
    private final JButton exportButton = button("Export CSV", NAVY, Color.WHITE);
    private final JComboBox<String> filterBox = new JComboBox<>(
            new String[]{"All Categories", "Searching", "Sorting", "Allocation"});
    private final JComboBox<String> chartBox = new JComboBox<>(CATEGORIES);
    private final JLabel resultsValue = new JLabel("0");
    private final JLabel trialsValue = new JLabel("0");
    private final JLabel categoriesValue = new JLabel("0");
    private final JLabel sizesValue = new JLabel("0");
    private final JLabel tableInfo = label("No benchmarks recorded", 11, Font.PLAIN, MUTED);
    private final JLabel runInfo = label("Synthetic benchmarks", 11, Font.PLAIN, MUTED);
    private final JLabel status = label("No results yet", 12, Font.BOLD, INK);
    private final JProgressBar progress = new JProgressBar();
    private final DefaultTableModel resultModel;
    private final BenchmarkChart chart = new BenchmarkChart();

    private BenchmarkReport report;
    private boolean running;

    public PerformanceTestingPage(PerformanceTestingEngine engine) {
        if (engine == null) {
            throw new IllegalArgumentException("Performance testing engine is required");
        }
        this.engine = engine;
        setLayout(new BorderLayout(0, 7));
        setBackground(BACKGROUND);

        resultModel = new DefaultTableModel(new String[]{
            "Category", "Algorithm", "Input Size", "Median (µs)",
            "Min (µs)", "Max (µs)", "Coverage %", "Trials", "Details"
        }, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }

            @Override
            public Class<?> getColumnClass(int column) {
                return switch (column) {
                    case 2, 7 -> Integer.class;
                    case 3, 4, 5, 6 -> Double.class;
                    default -> String.class;
                };
            }
        };

        add(createTop(), BorderLayout.NORTH);
        add(createResults(), BorderLayout.CENTER);
        add(createFooter(), BorderLayout.SOUTH);

        runButton.addActionListener(e -> runBenchmarks());
        exportButton.addActionListener(e -> exportCsv());
        filterBox.addActionListener(e -> refreshTable());
        chartBox.addActionListener(e -> refreshChart());
        exportButton.setEnabled(false);
        progress.setVisible(false);
        chart.setResults(List.of(), "Searching");
    }

    private JPanel createTop() {
        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));

        JPanel heading = new JPanel(new BorderLayout());
        heading.setOpaque(false);
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel texts = new JPanel();
        texts.setOpaque(false);
        texts.setLayout(new BoxLayout(texts, BoxLayout.Y_AXIS));

        texts.add(label("Algorithm benchmarks",
                12, Font.PLAIN, MUTED));
        heading.add(texts, BorderLayout.WEST);
        top.add(heading);
        top.add(Box.createVerticalStrut(6));

        JPanel controls = whitePanel();
        controls.setLayout(new BorderLayout(12, 0));
        controls.setMaximumSize(new Dimension(Integer.MAX_VALUE, 63));
        controls.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel seedControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 9, 0));
        seedControls.setOpaque(false);
        seedControls.add(label("Random seed", 12, Font.BOLD, INK));
        seedField.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        seedField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER), new EmptyBorder(7, 10, 7, 10)));
        seedControls.add(seedField);
        seedControls.add(label("7 timed trials + 3 warm-ups per result", 11, Font.PLAIN, MUTED));
        controls.add(seedControls, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(runButton);
        actions.add(exportButton);
        controls.add(actions, BorderLayout.EAST);
        top.add(controls);
        top.add(Box.createVerticalStrut(6));

        JPanel metrics = new JPanel(new GridLayout(1, 4, 11, 0));
        metrics.setOpaque(false);
        metrics.setAlignmentX(Component.LEFT_ALIGNMENT);
        metrics.add(metric("Benchmark Results", resultsValue));
        metrics.add(metric("Timed Trials", trialsValue));
        metrics.add(metric("Algorithm Categories", categoriesValue));
        metrics.add(metric("Input Sizes Tested", sizesValue));
        metrics.setMaximumSize(new Dimension(Integer.MAX_VALUE, metrics.getPreferredSize().height + 4));
        top.add(metrics);
        return top;
    }

    private JComponent createResults() {
        JPanel chartCard = whitePanel();
        chartCard.setLayout(new BorderLayout(0, 9));
        JPanel chartHeader = new JPanel(new BorderLayout(10, 0));
        chartHeader.setOpaque(false);
        chartHeader.add(label("Median Execution Time", 15, Font.BOLD, INK), BorderLayout.WEST);
        JPanel chartControls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 0));
        chartControls.setOpaque(false);
        chartControls.add(label("Category", 11, Font.PLAIN, MUTED));
        chartBox.setPreferredSize(new Dimension(135, 27));
        chartControls.add(chartBox);
        chartHeader.add(chartControls, BorderLayout.EAST);
        chartCard.add(chartHeader, BorderLayout.NORTH);
        chartCard.add(chart, BorderLayout.CENTER);
        chartCard.add(label("Lower is faster. The chart uses median time; search times are per lookup.",
                11, Font.PLAIN, MUTED), BorderLayout.SOUTH);

        JPanel tableCard = whitePanel();
        tableCard.setLayout(new BorderLayout(0, 7));
        JPanel tableHeader = new JPanel(new BorderLayout(10, 0));
        tableHeader.setOpaque(false);
        tableHeader.add(label("Benchmark Results", 15, Font.BOLD, INK), BorderLayout.WEST);
        JPanel tableControls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 9, 0));
        tableControls.setOpaque(false);
        filterBox.setPreferredSize(new Dimension(148, 28));
        tableControls.add(filterBox);
        tableControls.add(tableInfo);
        tableHeader.add(tableControls, BorderLayout.EAST);
        tableCard.add(tableHeader, BorderLayout.NORTH);

        JTable resultTable = new JTable(resultModel);
        resultTable.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        resultTable.setRowHeight(28);
        resultTable.setFillsViewportHeight(true);
        resultTable.setShowGrid(false);
        resultTable.setAutoCreateRowSorter(true);
        resultTable.setSelectionBackground(new Color(225, 247, 238));
        resultTable.setSelectionForeground(INK);
        resultTable.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 11));
        resultTable.getTableHeader().setBackground(new Color(238, 244, 248));
        resultTable.getTableHeader().setForeground(INK);
        resultTable.getTableHeader().setPreferredSize(new Dimension(0, 30));
        resultTable.getColumnModel().getColumn(0).setPreferredWidth(85);
        resultTable.getColumnModel().getColumn(1).setPreferredWidth(120);
        resultTable.getColumnModel().getColumn(8).setPreferredWidth(250);
        DefaultTableCellRenderer numberRenderer = new DefaultTableCellRenderer() {
            @Override
            protected void setValue(Object value) {
                setText(value instanceof Double number
                        ? String.format(Locale.UK, "%.3f", number)
                        : value == null ? "—" : value.toString());
            }
        };
        numberRenderer.setHorizontalAlignment(SwingConstants.RIGHT);
        for (int column = 2; column <= 7; column++) {
            resultTable.getColumnModel().getColumn(column).setCellRenderer(numberRenderer);
        }
        JScrollPane scroll = new JScrollPane(resultTable);
        scroll.setBorder(BorderFactory.createLineBorder(BORDER));
        scroll.getViewport().setBackground(Color.WHITE);
        tableCard.add(scroll, BorderLayout.CENTER);

        JTabbedPane results = new JTabbedPane();
        results.setFont(new Font("Segoe UI", Font.BOLD, 12));
        results.addTab("Benchmark Results", tableCard);
        results.addTab("Performance Chart", chartCard);
        return results;
    }

    private JPanel createFooter() {
        JPanel bottom = new JPanel(new BorderLayout(12, 0));
        bottom.setOpaque(false);
        JPanel messages = new JPanel();
        messages.setOpaque(false);
        messages.setLayout(new BoxLayout(messages, BoxLayout.Y_AXIS));
        messages.add(status);

        bottom.add(messages, BorderLayout.WEST);
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 9, 0));
        right.setOpaque(false);
        progress.setIndeterminate(true);
        progress.setPreferredSize(new Dimension(105, 13));
        right.add(progress);
        right.add(runInfo);
        bottom.add(right, BorderLayout.EAST);
        return bottom;
    }

    private void runBenchmarks() {
        if (running) {
            return;
        }
        final long seed;
        try {
            seed = Long.parseLong(seedField.getText().trim());
        } catch (NumberFormatException e) {
            warning("Enter a whole-number random seed.");
            return;
        }

        running = true;
        runButton.setEnabled(false);
        exportButton.setEnabled(false);
        seedField.setEnabled(false);
        progress.setVisible(true);
        status.setText("Running benchmarks…");
        runInfo.setText("Running...");

        SwingWorker<BenchmarkReport, Void> worker = new SwingWorker<>() {
            @Override
            protected BenchmarkReport doInBackground() {
                return engine.runAll(seed);
            }

            @Override
            protected void done() {
                try {
                    BenchmarkReport finished = get();
                    report = finished;
                    displayReport();
                    status.setText("Benchmark run completed successfully.");
                    runInfo.setText(finished.generatedAt().format(DATE_FORMAT));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    status.setText("Benchmark run interrupted.");
                } catch (ExecutionException e) {
                    status.setText("Benchmarks could not be completed.");
                    Throwable cause = e.getCause();
                    error(cause == null ? e.getMessage() : cause.getMessage());
                } finally {
                    running = false;
                    runButton.setEnabled(true);
                    seedField.setEnabled(true);
                    progress.setVisible(false);
                    exportButton.setEnabled(report != null);
                }
            }
        };
        worker.execute();
    }

    private void displayReport() {
        if (report == null) {
            return;
        }
        List<BenchmarkResult> results = report.results();
        resultsValue.setText(String.valueOf(results.size()));
        long trials = 0;
        Map<String, java.util.Set<Integer>> sizes = new LinkedHashMap<>();
        for (BenchmarkResult result : results) {
            trials += result.trials();
            sizes.computeIfAbsent(result.category(), key -> new java.util.HashSet<>())
                    .add(result.inputSize());
        }
        trialsValue.setText(String.valueOf(trials));
        categoriesValue.setText(String.valueOf(sizes.size()));
        int totalSizes = 0;
        for (java.util.Set<Integer> group : sizes.values()) {
            totalSizes += group.size();
        }
        sizesValue.setText(String.valueOf(totalSizes));
        refreshTable();
        refreshChart();
    }

    private void refreshTable() {
        resultModel.setRowCount(0);
        if (report == null) {
            tableInfo.setText("No results yet");
            return;
        }
        String category = (String) filterBox.getSelectedItem();
        int shown = 0;
        for (BenchmarkResult result : report.results()) {
            if (!"All Categories".equals(category) && !result.category().equals(category)) {
                continue;
            }
            resultModel.addRow(new Object[]{
                result.category(), result.algorithm(), result.inputSize(),
                result.medianNanoseconds() / 1000.0,
                result.minimumNanoseconds() / 1000.0,
                result.maximumNanoseconds() / 1000.0,
                Double.isNaN(result.coveragePercent()) ? null : result.coveragePercent(),
                result.trials(), result.details()
            });
            shown++;
        }
        tableInfo.setText(shown + " of " + report.results().size());
    }

    private void refreshChart() {
        String category = (String) chartBox.getSelectedItem();
        chart.setResults(report == null ? List.of() : report.results(),
                category == null ? "Searching" : category);
    }

    private void exportCsv() {
        if (running || report == null) {
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Export Benchmark Results");
        chooser.setSelectedFile(new java.io.File("optistock-benchmarks.csv"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path target = chooser.getSelectedFile().toPath();
        if (!target.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".csv")) {
            target = target.resolveSibling(target.getFileName() + ".csv");
        }
        if (Files.exists(target)) {
            int answer = JOptionPane.showConfirmDialog(this,
                    "Replace the existing file?\n" + target,
                    "Confirm CSV Export", JOptionPane.YES_NO_OPTION,
                    JOptionPane.WARNING_MESSAGE);
            if (answer != JOptionPane.YES_OPTION) {
                return;
            }
        }
        try (BufferedWriter writer = Files.newBufferedWriter(target, StandardCharsets.UTF_8)) {
            writer.write("Timestamp,Seed,Category,Algorithm,InputSize,MedianNanoseconds,MinimumNanoseconds,MaximumNanoseconds,Trials,CoveragePercent,Details");
            writer.newLine();
            for (BenchmarkResult result : report.results()) {
                String[] fields = {
                    report.generatedAt().toString(), String.valueOf(report.seed()),
                    result.category(), result.algorithm(), String.valueOf(result.inputSize()),
                    String.valueOf(result.medianNanoseconds()),
                    String.valueOf(result.minimumNanoseconds()),
                    String.valueOf(result.maximumNanoseconds()),
                    String.valueOf(result.trials()),
                    Double.isNaN(result.coveragePercent()) ? "" :
                            String.format(Locale.ROOT, "%.4f", result.coveragePercent()),
                    result.details()
                };
                for (int i = 0; i < fields.length; i++) {
                    if (i > 0) {
                        writer.write(',');
                    }
                    writer.write(csv(fields[i]));
                }
                writer.newLine();
            }
            status.setText("Exported all " + report.results().size() + " results to CSV.");
            JOptionPane.showMessageDialog(this, "CSV saved:\n" + target,
                    "Export Complete", JOptionPane.INFORMATION_MESSAGE);
        } catch (IOException e) {
            error("Could not export CSV: " + e.getMessage());
        }
    }

    private String csv(String value) {
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private static JPanel whitePanel() {
        JPanel panel = new JPanel();
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER), new EmptyBorder(8, 10, 8, 10)));
        return panel;
    }

    private static JPanel metric(String title, JLabel value) {
        JPanel panel = whitePanel();
        panel.setLayout(new BorderLayout(0, 5));
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER), new EmptyBorder(8, 10, 8, 10)));
        panel.add(label(title, 11, Font.PLAIN, MUTED), BorderLayout.NORTH);
        value.setFont(new Font("Segoe UI", Font.BOLD, 23));
        value.setForeground(INK);
        panel.add(value, BorderLayout.CENTER);
        return panel;
    }

    private static JLabel label(String value, int size, int style, Color color) {
        JLabel result = new JLabel(value);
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
        result.setFocusPainted(false);
        result.setBorder(new EmptyBorder(8, 10, 8, 10));
        result.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return result;
    }

    private void warning(String message) {
        JOptionPane.showMessageDialog(this, message,
                "Performance Testing", JOptionPane.WARNING_MESSAGE);
    }

    private void error(String message) {
        JOptionPane.showMessageDialog(this,
                message == null ? "Unexpected benchmark error." : message,
                "Performance Testing Error", JOptionPane.ERROR_MESSAGE);
    }

    private static class BenchmarkChart extends JPanel {
        private static final Color[] SERIES = {
            new Color(0, 159, 112), new Color(40, 102, 176), new Color(222, 147, 54)
        };
        private List<BenchmarkResult> results = List.of();
        private String category = "Searching";

        BenchmarkChart() {
            setOpaque(false);
            setPreferredSize(new Dimension(300, 175));
        }

        void setResults(List<BenchmarkResult> data, String selected) {
            results = List.copyOf(data);
            category = selected;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g.setFont(new Font("Segoe UI", Font.PLAIN, 10));

            Map<String, Map<Integer, Double>> series = new LinkedHashMap<>();
            java.util.Set<Integer> sizes = new java.util.TreeSet<>();
            double max = 0;
            for (BenchmarkResult result : results) {
                if (!category.equals(result.category())) {
                    continue;
                }
                double microseconds = result.medianNanoseconds() / 1000.0;
                series.computeIfAbsent(result.algorithm(), key -> new TreeMap<>())
                        .put(result.inputSize(), microseconds);
                sizes.add(result.inputSize());
                max = Math.max(max, microseconds);
            }

            if (sizes.isEmpty()) {
                g.setColor(MUTED);
                g.drawString("Run benchmarks to see measured execution times.",
                        25, Math.max(35, getHeight() / 2));
                g.dispose();
                return;
            }

            int left = 66;
            int right = Math.max(left + 40, getWidth() - 18);
            int top = 36;
            int bottom = Math.max(top + 32, getHeight() - 33);
            int width = right - left;
            int height = bottom - top;
            max = max <= 0 ? 1 : max * 1.12;

            for (int tick = 0; tick <= 4; tick++) {
                int y = bottom - tick * height / 4;
                g.setColor(new Color(230, 238, 241));
                g.drawLine(left, y, right, y);
                g.setColor(MUTED);
                String text = String.format(Locale.UK, "%.2f", max * tick / 4);
                g.drawString(text, left - 8 - g.getFontMetrics().stringWidth(text), y + 4);
            }

            List<Integer> xValues = new ArrayList<>(sizes);
            for (int i = 0; i < xValues.size(); i++) {
                int x = left + (xValues.size() == 1 ? width / 2
                        : i * width / (xValues.size() - 1));
                String value = String.format(Locale.UK, "%,d", xValues.get(i));
                g.setColor(MUTED);
                g.drawString(value, x - g.getFontMetrics().stringWidth(value) / 2,
                        bottom + 17);
            }

            int index = 0;
            int legendX = left;
            for (Map.Entry<String, Map<Integer, Double>> entry : series.entrySet()) {
                Color colour = SERIES[index % SERIES.length];
                g.setColor(colour);
                g.fillRoundRect(legendX, 9, 13, 7, 3, 3);
                g.drawString(entry.getKey(), legendX + 19, 17);
                legendX += 35 + g.getFontMetrics().stringWidth(entry.getKey());

                Path2D line = new Path2D.Double();
                boolean first = true;
                for (int i = 0; i < xValues.size(); i++) {
                    Double value = entry.getValue().get(xValues.get(i));
                    if (value == null) {
                        continue;
                    }
                    double x = left + (xValues.size() == 1 ? width / 2.0
                            : i * width / (double) (xValues.size() - 1));
                    double y = bottom - value * height / max;
                    if (first) {
                        line.moveTo(x, y);
                        first = false;
                    } else {
                        line.lineTo(x, y);
                    }
                    g.setColor(colour);
                    g.fillOval((int) Math.round(x) - 3, (int) Math.round(y) - 3, 6, 6);
                }
                g.setColor(colour);
                g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND,
                        BasicStroke.JOIN_ROUND));
                g.draw(line);
                index++;
            }
            g.dispose();
        }
    }
}
