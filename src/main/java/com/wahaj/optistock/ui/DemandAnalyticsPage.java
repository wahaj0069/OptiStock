
package com.wahaj.optistock.ui;

import com.wahaj.optistock.model.Product;
import com.wahaj.optistock.model.Store;
import com.wahaj.optistock.service.DemandAnalyticsService;
import com.wahaj.optistock.service.DemandAnalyticsService.DemandEntry;
import com.wahaj.optistock.service.DemandAnalyticsService.DemandForecast;
import com.wahaj.optistock.service.DemandAnalyticsService.Source;
import com.wahaj.optistock.service.InventoryService;
import com.wahaj.optistock.service.NetworkService;
import java.awt.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;

public class DemandAnalyticsPage extends JPanel {

    private static final Color GREEN = new Color(0, 159, 112);
    private static final Color NAVY = new Color(18, 37, 57);
    private static final Color BACKGROUND = new Color(245, 248, 251);
    private static final Color INK = new Color(32, 51, 72);
    private static final Color MUTED = new Color(108, 127, 146);
    private static final Color BORDER = new Color(222, 231, 237);

    private final DemandAnalyticsService analytics;
    private final InventoryService inventory;
    private final NetworkService network;

    private final JComboBox<Source> sourceBox = new JComboBox<>(Source.values());
    private final JSpinner lookbackBox = new JSpinner(new SpinnerNumberModel(30, 1, 365, 1));
    private final JSpinner horizonBox = new JSpinner(new SpinnerNumberModel(7, 1, 365, 1));
    private final JLabel observationsValue = new JLabel("0");
    private final JLabel recentUnitsValue = new JLabel("0");
    private final JLabel forecastUnitsValue = new JLabel("0");
    private final JLabel increasingValue = new JLabel("0");
    private final JLabel forecastInfo = new JLabel();
    private final JLabel historyInfo = new JLabel();
    private final JLabel status = new JLabel("Ready");
    private final JButton addButton = actionButton("+ Record Demand", GREEN, Color.WHITE);
    private final JButton clearButton = actionButton("Clear Simulation Data",
            new Color(255, 239, 239), new Color(165, 48, 56));
    private final DefaultTableModel forecastModel = tableModel(
            "Store", "Product", "Observed Days", "Observed Units",
            "Daily Avg", "Weighted Avg", "Forecast Units", "Trend");
    private final DefaultTableModel historyModel = tableModel(
            "Date", "Store", "Product", "Units", "Source");
    private final DemandChart chart = new DemandChart();

    public DemandAnalyticsPage(DemandAnalyticsService analytics,
                               InventoryService inventory, NetworkService network) {
        if (analytics == null || inventory == null || network == null) {
            throw new IllegalArgumentException("Demand, inventory and network services are required");
        }
        this.analytics = analytics;
        this.inventory = inventory;
        this.network = network;

        setLayout(new BorderLayout(0, 7));
        setBackground(BACKGROUND);

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));

        JPanel heading = new JPanel(new BorderLayout());
        heading.setOpaque(false);
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));

        titles.add(label("Demand forecasts",
                13, Font.PLAIN, MUTED));
        heading.add(titles, BorderLayout.WEST);

        JPanel headingActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        headingActions.setOpaque(false);
        headingActions.add(clearButton);
        headingActions.add(addButton);
        heading.add(headingActions, BorderLayout.EAST);
        top.add(heading);
        top.add(Box.createVerticalStrut(6));

        JPanel filters = whitePanel();
        filters.setLayout(new FlowLayout(FlowLayout.LEFT, 14, 2));
        filters.setAlignmentX(Component.LEFT_ALIGNMENT);
        filters.setMaximumSize(new Dimension(Integer.MAX_VALUE, 66));
        filters.add(label("Data Source", 12, Font.BOLD, INK));
        sourceBox.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        sourceBox.setPreferredSize(new Dimension(194, 31));
        sourceBox.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean selected, boolean focused) {
                JLabel cell = (JLabel) super.getListCellRendererComponent(
                        list, value, index, selected, focused);
                if (value instanceof Source source) {
                    cell.setText(source == Source.MANUAL
                            ? "Manual observations" : "Simulated observations");
                }
                return cell;
            }
        });
        filters.add(sourceBox);
        filters.add(label("Lookback", 12, Font.BOLD, INK));
        lookbackBox.setPreferredSize(new Dimension(63, 31));
        filters.add(lookbackBox);
        filters.add(label("Forecast days", 12, Font.BOLD, INK));
        horizonBox.setPreferredSize(new Dimension(63, 31));
        filters.add(horizonBox);
        JButton refreshButton = actionButton("Refresh Analysis", NAVY, Color.WHITE);
        refreshButton.addActionListener(e -> refreshData());
        filters.add(refreshButton);
        top.add(filters);
        top.add(Box.createVerticalStrut(6));

        JPanel metrics = new JPanel(new GridLayout(1, 4, 12, 0));
        metrics.setOpaque(false);
        metrics.setAlignmentX(Component.LEFT_ALIGNMENT);
        metrics.add(metric("Saved Observations", observationsValue));
        metrics.add(metric("Recent Demand", recentUnitsValue));
        metrics.add(metric("Forecast Demand", forecastUnitsValue));
        metrics.add(metric("Increasing Trends", increasingValue));
        metrics.setMaximumSize(new Dimension(Integer.MAX_VALUE, metrics.getPreferredSize().height + 4));
        top.add(metrics);
        add(top, BorderLayout.NORTH);

        JPanel forecastPanel = whitePanel();
        forecastPanel.setLayout(new BorderLayout(0, 7));
        forecastPanel.add(panelTitle("Forecasts by Store and Product", forecastInfo),
                BorderLayout.NORTH);
        forecastPanel.add(makeTable(forecastModel), BorderLayout.CENTER);

        JPanel chartPanel = whitePanel();
        chartPanel.setLayout(new BorderLayout(0, 7));
        chartPanel.add(label("Largest Predicted Demands", 15, Font.BOLD, INK),
                BorderLayout.NORTH);
        chartPanel.add(chart, BorderLayout.CENTER);
        chartPanel.add(label("Top six store-product pairs; forecast units.",
                11, Font.PLAIN, MUTED), BorderLayout.SOUTH);

        JPanel historyPanel = whitePanel();
        historyPanel.setLayout(new BorderLayout(0, 7));
        historyPanel.add(panelTitle("Demand Observation History", historyInfo),
                BorderLayout.NORTH);
        historyPanel.add(makeTable(historyModel), BorderLayout.CENTER);

        JTabbedPane results = new JTabbedPane();
        results.setFont(new Font("Segoe UI", Font.BOLD, 12));
        results.addTab("Forecasts", forecastPanel);
        results.addTab("Demand Chart", chartPanel);
        results.addTab("Observation History", historyPanel);
        add(results, BorderLayout.CENTER);

        JPanel foot = new JPanel(new BorderLayout());
        foot.setOpaque(false);

        status.setFont(new Font("Segoe UI", Font.BOLD, 11));
        status.setForeground(GREEN);
        foot.add(status, BorderLayout.EAST);
        add(foot, BorderLayout.SOUTH);
        results.setToolTipText("Forecasts use observed days; missing days are excluded.");

        addButton.addActionListener(e -> recordDemand());
        clearButton.addActionListener(e -> clearSimulated());
        sourceBox.addActionListener(e -> {
            updateSourceActions();
            refreshData();
        });
        updateSourceActions();
        refreshData();
    }

    private void updateSourceActions() {
        boolean simulated = sourceBox.getSelectedItem() == Source.SIMULATED;
        addButton.setEnabled(!simulated);
        clearButton.setEnabled(simulated);
        addButton.setToolTipText(simulated
                ? "Simulation records are generated by the simulation module"
                : "Save an observed quantity for a store and product");
    }

    public void refreshData() {
        try {
            Source source = (Source) sourceBox.getSelectedItem();
            int lookback = (Integer) lookbackBox.getValue();
            int horizon = (Integer) horizonBox.getValue();
            List<DemandEntry> history = analytics.getHistory(source);
            List<DemandForecast> forecasts = analytics.getForecasts(
                    source, lookback, horizon);

            historyModel.setRowCount(0);
            for (DemandEntry entry : history) {
                historyModel.addRow(new Object[]{
                    entry.date().toString(),
                    storeName(entry.storeId()),
                    productName(entry.productCode()),
                    entry.units(),
                    entry.source() == Source.MANUAL ? "Manual" : "Simulated"
                });
            }

            forecastModel.setRowCount(0);
            long totalPredicted = 0;
            int increasing = 0;
            for (DemandForecast forecast : forecasts) {
                totalPredicted += forecast.predictedUnits();
                if ("Increasing".equals(forecast.trend())) {
                    increasing++;
                }
                forecastModel.addRow(new Object[]{
                    storeName(forecast.storeId()),
                    productName(forecast.productCode()),
                    forecast.observedDays(),
                    forecast.observedUnits(),
                    format(forecast.dailyAverage()),
                    format(forecast.weightedDailyAverage()),
                    forecast.predictedUnits(),
                    forecast.trend()
                });
            }

            observationsValue.setText(String.valueOf(analytics.getObservationCount(source)));
            recentUnitsValue.setText(String.valueOf(analytics.getRecentDemand(source, lookback)));
            forecastUnitsValue.setText(String.valueOf(totalPredicted));
            increasingValue.setText(String.valueOf(increasing));
            forecastInfo.setText(forecasts.size() + " forecasts  •  next " + horizon + " days");
            historyInfo.setText(history.size() + " saved observations");
            chart.setForecasts(forecasts);
            status.setText(source == Source.MANUAL ? "Manual data" : "Simulated data");

        } catch (RuntimeException e) {
            error(e.getMessage());
        }
    }

    private void recordDemand() {
        List<Store> stores = new ArrayList<>(network.getAllStores());
        List<Product> products = new ArrayList<>(inventory.getAllProducts());
        stores.sort(Comparator.comparing(Store::getStoreId));
        products.sort(Comparator.comparing(Product::getProductCode));

        if (stores.isEmpty() || products.isEmpty()) {
            warning("Add at least one retail store and product before recording demand.");
            return;
        }

        JComboBox<Choice> storeBox = new JComboBox<>();
        JComboBox<Choice> productBox = new JComboBox<>();
        for (Store store : stores) {
            storeBox.addItem(new Choice(store.getStoreId(), store.getName()));
        }
        for (Product product : products) {
            productBox.addItem(new Choice(product.getProductCode(), product.getName()));
        }

        JTextField dateField = new JTextField(LocalDate.now().toString());
        JSpinner unitsBox = new JSpinner(new SpinnerNumberModel(1, 1, 10000000, 1));
        JPanel form = new JPanel(new GridLayout(4, 2, 12, 13));
        form.setBorder(new EmptyBorder(8, 10, 8, 10));
        form.add(new JLabel("Retail store"));
        form.add(storeBox);
        form.add(new JLabel("Product"));
        form.add(productBox);
        form.add(new JLabel("Observation date (yyyy-MM-dd)"));
        form.add(dateField);
        form.add(new JLabel("Units demanded"));
        form.add(unitsBox);

        while (true) {
            int result = JOptionPane.showConfirmDialog(this, form,
                    "Record Manual Demand", JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE);
            if (result != JOptionPane.OK_OPTION) {
                return;
            }

            Choice store = (Choice) storeBox.getSelectedItem();
            Choice product = (Choice) productBox.getSelectedItem();
            if (store == null || product == null) {
                warning("Choose a store and product.");
                continue;
            }

            try {
                LocalDate date = LocalDate.parse(dateField.getText().trim());
                analytics.recordDemand(store.id(), product.id(), date,
                        (Integer) unitsBox.getValue(), Source.MANUAL);
                refreshData();
                status.setText("Observation saved");
                return;

            } catch (DateTimeParseException e) {
                warning("Enter a date in yyyy-MM-dd format.");

            } catch (IllegalArgumentException e) {
                warning(e.getMessage());

            } catch (IllegalStateException e) {
                error(e.getMessage());
                return;
            }
        }
    }

    private void clearSimulated() {
        if (sourceBox.getSelectedItem() != Source.SIMULATED) {
            return;
        }

        int decision = JOptionPane.showConfirmDialog(this,
                "Delete all simulated demand observations?\n"
                + "Manual observations will not be affected.",
                "Clear Simulated History", JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);
        if (decision != JOptionPane.YES_OPTION) {
            return;
        }

        try {
            analytics.clearSimulatedHistory();
            refreshData();
            status.setText("Simulation history cleared");
        } catch (RuntimeException e) {
            error(e.getMessage());
        }
    }

    private String storeName(String id) {
        Store store = network.findStore(id);
        return store == null ? id : id + " - " + store.getName();
    }

    private String productName(String code) {
        Product product = inventory.findProduct(code);
        return product == null ? code : code + " - " + product.getName();
    }

    private String format(double number) {
        return String.format(Locale.UK, "%.1f", number);
    }

    private JPanel metric(String title, JLabel value) {
        JPanel panel = whitePanel();
        panel.setLayout(new BorderLayout(0, 5));
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER),
                new EmptyBorder(8, 10, 8, 10)));
        panel.add(label(title, 11, Font.PLAIN, MUTED), BorderLayout.NORTH);
        value.setFont(new Font("Segoe UI", Font.BOLD, 23));
        value.setForeground(INK);
        panel.add(value, BorderLayout.CENTER);
        return panel;
    }

    private JPanel panelTitle(String title, JLabel detail) {
        JPanel row = new JPanel(new BorderLayout());
        row.setOpaque(false);
        row.add(label(title, 15, Font.BOLD, INK), BorderLayout.WEST);
        detail.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        detail.setForeground(MUTED);
        row.add(detail, BorderLayout.EAST);
        return row;
    }

    private JPanel whitePanel() {
        JPanel panel = new JPanel();
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER),
                new EmptyBorder(8, 10, 8, 10)));
        return panel;
    }

    private JScrollPane makeTable(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        table.setRowHeight(28);
        table.setShowGrid(false);
        table.setFillsViewportHeight(true);
        table.setAutoCreateRowSorter(true);
        table.setSelectionBackground(new Color(226, 247, 238));
        table.setSelectionForeground(INK);
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 11));
        table.getTableHeader().setForeground(INK);
        table.getTableHeader().setBackground(new Color(238, 244, 248));
        table.getTableHeader().setPreferredSize(new Dimension(0, 30));
        JScrollPane pane = new JScrollPane(table);
        pane.setBorder(BorderFactory.createLineBorder(BORDER));
        pane.getViewport().setBackground(Color.WHITE);
        return pane;
    }

    private static DefaultTableModel tableModel(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }

            @Override
            public Class<?> getColumnClass(int column) {
                return Object.class;
            }
        };
    }

    private static JLabel label(String text, int size, int style, Color color) {
        JLabel result = new JLabel(text);
        result.setFont(new Font("Segoe UI", style, size));
        result.setForeground(color);
        result.setAlignmentX(Component.LEFT_ALIGNMENT);
        return result;
    }

    private static JButton actionButton(String text, Color background, Color foreground) {
        JButton button = new JButton(text);
        button.setFont(new Font("Segoe UI", Font.BOLD, 12));
        button.setBackground(background);
        button.setForeground(foreground);
        button.setBorder(new EmptyBorder(8, 10, 8, 10));
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return button;
    }

    private void warning(String message) {
        JOptionPane.showMessageDialog(this, message,
                "Demand Analytics", JOptionPane.WARNING_MESSAGE);
    }

    private void error(String message) {
        JOptionPane.showMessageDialog(this,
                message == null ? "Unable to access demand data." : message,
                "Demand Analytics Error", JOptionPane.ERROR_MESSAGE);
    }

    private record Choice(String id, String name) {
        @Override
        public String toString() {
            return id + " - " + name;
        }
    }

    private static class DemandChart extends JPanel {
        private List<DemandForecast> forecasts = List.of();

        DemandChart() {
            setOpaque(false);
        }

        void setForecasts(List<DemandForecast> items) {
            forecasts = List.copyOf(items.subList(0, Math.min(6, items.size())));
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g.setFont(new Font("Segoe UI", Font.PLAIN, 10));

            if (forecasts.isEmpty()) {
                g.setColor(MUTED);
                g.drawString("No observations in the selected period.", 12,
                        Math.max(20, getHeight() / 2));
                g.dispose();
                return;
            }

            int left = 32;
            int right = Math.max(left + 20, getWidth() - 7);
            int top = 25;
            int bottom = Math.max(top + 12, getHeight() - 37);
            int width = right - left;
            int height = bottom - top;
            long maximum = 1;

            for (DemandForecast forecast : forecasts) {
                maximum = Math.max(maximum, forecast.predictedUnits());
            }

            for (int i = 0; i <= 2; i++) {
                int y = bottom - i * height / 2;
                g.setColor(new Color(231, 238, 242));
                g.drawLine(left, y, right, y);
                g.setColor(MUTED);
                g.drawString(String.valueOf(Math.round(maximum * i / 2.0)),
                        0, y + 4);
            }

            int count = forecasts.size();
            int slot = width / count;
            int barWidth = Math.max(9, Math.min(40, slot - 12));

            for (int i = 0; i < count; i++) {
                DemandForecast forecast = forecasts.get(i);
                int centre = left + slot * i + slot / 2;
                int barHeight = (int) Math.round(
                        forecast.predictedUnits() * (double) height / maximum);
                g.setColor(GREEN);
                g.fillRoundRect(centre - barWidth / 2, bottom - barHeight,
                        barWidth, barHeight, 6, 6);
                g.setColor(INK);
                String product = forecast.productCode();
                String store = forecast.storeId();
                g.drawString(shorten(product, 8),
                        centre - Math.min(25, product.length() * 3), bottom + 13);
                g.setColor(MUTED);
                g.drawString(shorten(store, 8),
                        centre - Math.min(25, store.length() * 3), bottom + 26);
            }
            g.dispose();
        }

        private String shorten(String text, int limit) {
            return text.length() <= limit ? text : text.substring(0, limit - 1) + "…";
        }
    }
}
