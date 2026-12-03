
package com.wahaj.optistock.ui;

import com.wahaj.optistock.service.DemandAnalyticsService;
import com.wahaj.optistock.simulation.LiveSimulationEngine;
import com.wahaj.optistock.simulation.LiveSimulationEngine.DayResult;
import com.wahaj.optistock.simulation.LiveSimulationEngine.Event;
import com.wahaj.optistock.simulation.LiveSimulationEngine.Scenario;
import com.wahaj.optistock.simulation.LiveSimulationEngine.Settings;
import com.wahaj.optistock.simulation.LiveSimulationEngine.StockLevel;
import com.wahaj.optistock.simulation.LiveSimulationEngine.Summary;
import java.awt.*;
import java.awt.geom.Path2D;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;

public class LiveSimulationPage extends JPanel {

    private static final Color GREEN = new Color(0, 159, 112);
    private static final Color NAVY = new Color(18, 37, 57);
    private static final Color BACKGROUND = new Color(245, 248, 251);
    private static final Color INK = new Color(32, 51, 72);
    private static final Color MUTED = new Color(108, 127, 146);
    private static final Color BORDER = new Color(222, 231, 237);
    private static final Color RED = new Color(204, 83, 92);

    private final LiveSimulationEngine engine;
    private final DemandAnalyticsService analytics;

    private final JComboBox<Scenario> scenarioBox =
            new JComboBox<>(Scenario.values());

    private final JSpinner daysBox =
            new JSpinner(new SpinnerNumberModel(14, 1, 60, 1));

    private final JSpinner demandBox =
            new JSpinner(new SpinnerNumberModel(20, 1, 1000, 1));

    private final JTextField seedField = new JTextField("2026", 8);

    private final JButton startButton =
            button("Start New Run", GREEN, Color.WHITE);

    private final JButton nextButton =
            button("Next Day", NAVY, Color.WHITE);

    private final JButton playButton =
            button("Auto Play", new Color(230, 247, 240), GREEN);

    private final JButton runButton =
            button("Run All", new Color(236, 243, 247), INK);

    private final JButton restartButton =
            button("Restart", new Color(236, 243, 247), INK);

    private final JButton saveButton =
            button("Save Simulated Demand", NAVY, Color.WHITE);

    private final JLabel daysValue = new JLabel("—");
    private final JLabel soldValue = new JLabel("—");
    private final JLabel missedValue = new JLabel("—");
    private final JLabel transferredValue = new JLabel("—");

    private final JLabel chartInfo =
            label("No simulation started", 11, Font.PLAIN, MUTED);

    private final JLabel status =
            label("Ready", 12, Font.BOLD, INK);

    private final JLabel progress =
            label("Waiting for simulation", 11, Font.PLAIN, MUTED);

    private final DefaultTableModel dailyModel = tableModel(
            "Day", "Date", "Requested", "Sold",
            "Missed", "Transfers", "Low Stock"
    );

    private final DefaultTableModel stockModel = tableModel(
            "Location", "Product", "Type",
            "Quantity", "Minimum", "Status"
    );

    private final DefaultTableModel eventsModel =
            tableModel("Day", "Activity");

    private final SimulationChart chart = new SimulationChart();
    private final Timer playTimer;

    private Settings lastSettings;
    private boolean busy;
    private boolean savedThisRun;
    private boolean initialPreviewStarted;

    public LiveSimulationPage(
            LiveSimulationEngine engine,
            DemandAnalyticsService analytics) {

        if (engine == null || analytics == null) {
            throw new IllegalArgumentException(
                    "Simulation engine and demand service are required"
            );
        }

        this.engine = engine;
        this.analytics = analytics;

        playTimer = new Timer(700, e -> advanceOneDay());

        setBackground(BACKGROUND);
        setLayout(new BorderLayout(0, 7));

        add(buildTop(), BorderLayout.NORTH);
        add(buildResults(), BorderLayout.CENTER);
        add(buildFooter(), BorderLayout.SOUTH);

        scenarioBox.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(
                    JList<?> list,
                    Object value,
                    int index,
                    boolean selected,
                    boolean focused) {

                JLabel cell = (JLabel)
                        super.getListCellRendererComponent(
                                list, value, index, selected, focused
                        );

                if (value instanceof Scenario scenario) {
                    cell.setText(scenarioName(scenario));
                }

                return cell;
            }
        });

        startButton.addActionListener(e -> startRun());
        nextButton.addActionListener(e -> advanceOneDay());
        playButton.addActionListener(e -> togglePlay());
        runButton.addActionListener(e -> runAll());
        restartButton.addActionListener(e -> restartRun());
        saveButton.addActionListener(e -> saveHistory());

        refreshResults();
    }

    private JPanel buildTop() {
        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));

        titles.add(label(
                "Scenario analysis",
                12,
                Font.PLAIN,
                MUTED
        ));

        header.add(titles, BorderLayout.WEST);

        top.add(header);
        top.add(Box.createVerticalStrut(6));

        JPanel controls = whitePanel();
        controls.setLayout(new BoxLayout(controls, BoxLayout.Y_AXIS));
        controls.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel settingsRow = new JPanel(
                new FlowLayout(FlowLayout.LEFT, 10, 1)
        );

        settingsRow.setOpaque(false);
        settingsRow.setAlignmentX(Component.LEFT_ALIGNMENT);

        settingsRow.add(label(
                "Scenario", 12, Font.BOLD, INK
        ));

        scenarioBox.setPreferredSize(new Dimension(170, 29));
        settingsRow.add(scenarioBox);

        settingsRow.add(label(
                "Days", 12, Font.BOLD, INK
        ));

        daysBox.setPreferredSize(new Dimension(57, 29));
        settingsRow.add(daysBox);

        settingsRow.add(label(
                "Daily demand", 12, Font.BOLD, INK
        ));

        demandBox.setPreferredSize(new Dimension(66, 29));
        settingsRow.add(demandBox);

        settingsRow.add(label(
                "Seed", 12, Font.BOLD, INK
        ));

        seedField.setPreferredSize(new Dimension(92, 29));
        settingsRow.add(seedField);

        controls.add(settingsRow);
        controls.add(Box.createVerticalStrut(7));

        JPanel buttons = new JPanel(
                new FlowLayout(FlowLayout.LEFT, 8, 0)
        );

        buttons.setOpaque(false);
        buttons.setAlignmentX(Component.LEFT_ALIGNMENT);

        buttons.add(startButton);
        buttons.add(nextButton);
        buttons.add(playButton);
        buttons.add(runButton);
        buttons.add(restartButton);
        buttons.add(saveButton);

        controls.add(buttons);

        top.add(controls);
        top.add(Box.createVerticalStrut(6));

        JPanel metrics = new JPanel(
                new GridLayout(1, 4, 11, 0)
        );

        metrics.setOpaque(false);
        metrics.setAlignmentX(Component.LEFT_ALIGNMENT);

        metrics.add(metric("Days Completed", daysValue));
        metrics.add(metric("Units Sold", soldValue));
        metrics.add(metric("Unmet Demand", missedValue));
        metrics.add(metric("Units Transferred", transferredValue));

        metrics.setMaximumSize(new Dimension(
                Integer.MAX_VALUE,
                metrics.getPreferredSize().height + 4
        ));

        top.add(metrics);

        return top;
    }

    private JComponent buildResults() {
        JPanel graphPanel = whitePanel();
        graphPanel.setLayout(new BorderLayout(0, 7));

        JPanel graphHeader = new JPanel();
        graphHeader.setOpaque(false);
        graphHeader.setLayout(
                new BoxLayout(graphHeader, BoxLayout.Y_AXIS)
        );

        graphHeader.add(label(
                "Daily Demand and Sales",
                15,
                Font.BOLD,
                INK
        ));

        graphHeader.add(Box.createVerticalStrut(5));
        graphHeader.add(chartInfo);

        graphPanel.add(graphHeader, BorderLayout.NORTH);
        graphPanel.add(chart, BorderLayout.CENTER);

        JPanel legend = new JPanel(
                new FlowLayout(FlowLayout.LEFT, 15, 0)
        );

        legend.setOpaque(false);
        legend.add(legendLabel("Requested", NAVY));
        legend.add(legendLabel("Sold", GREEN));
        legend.add(legendLabel("Unmet", RED));

        graphPanel.add(legend, BorderLayout.SOUTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(new Font("Segoe UI", Font.BOLD, 12));

        tabs.addTab("Daily Results", table(dailyModel));
        tabs.addTab("Virtual Stock", table(stockModel));
        tabs.addTab("Event Log", table(eventsModel));

        tabs.insertTab(
                "Demand Chart",
                null,
                graphPanel,
                null,
                0
        );

        tabs.setSelectedIndex(0);

        return tabs;
    }

    private JPanel buildFooter() {
        JPanel foot = new JPanel(new BorderLayout(10, 3));
        foot.setOpaque(false);

        JPanel message = new JPanel();
        message.setOpaque(false);
        message.setLayout(
                new BoxLayout(message, BoxLayout.Y_AXIS)
        );

        message.add(status);

        foot.add(message, BorderLayout.WEST);

        progress.setHorizontalAlignment(SwingConstants.RIGHT);
        foot.add(progress, BorderLayout.EAST);

        return foot;
    }

    private void startRun() {
        if (busy) {
            return;
        }

        try {
            long seed = Long.parseLong(
                    seedField.getText().trim()
            );

            Settings settings = new Settings(
                    (Integer) daysBox.getValue(),
                    (Integer) demandBox.getValue(),
                    seed,
                    (Scenario) scenarioBox.getSelectedItem()
            );

            playTimer.stop();

            engine.start(settings);

            for (int i = 0;
                    i < Math.min(3, settings.days());
                    i++) {
                engine.advanceDay();
            }

            lastSettings = settings;
            savedThisRun = false;

            status.setText(
                    "Started " + scenarioName(settings.scenario())
                    + " with seed " + seed + "."
            );

            refreshResults();

        } catch (NumberFormatException e) {
            warning(
                    "The random seed must be a whole number "
                    + "within the long integer range."
            );

        } catch (RuntimeException e) {
            showError(e.getMessage());
        }
    }

    private void restartRun() {
        if (busy || lastSettings == null) {
            return;
        }

        try {
            playTimer.stop();

            engine.start(lastSettings);

            for (int i = 0;
                    i < Math.min(3, lastSettings.days());
                    i++) {
                engine.advanceDay();
            }

            savedThisRun = false;
            status.setText("Run restarted");

            refreshResults();

        } catch (RuntimeException e) {
            showError(e.getMessage());
        }
    }

    private void advanceOneDay() {
        if (busy
                || !engine.isStarted()
                || engine.isComplete()) {

            playTimer.stop();
            updateButtons();
            return;
        }

        try {
            DayResult day = engine.advanceDay();

            status.setText(
                    "Day " + day.day() + ": "
                    + day.sold() + " sold, "
                    + day.missed() + " unmet, "
                    + day.transferred() + " transferred."
            );

            if (engine.isComplete()) {
                playTimer.stop();
            }

            refreshResults();

        } catch (RuntimeException e) {
            playTimer.stop();
            updateButtons();
            showError(e.getMessage());
        }
    }

    private void togglePlay() {
        if (busy
                || !engine.isStarted()
                || engine.isComplete()) {
            return;
        }

        if (playTimer.isRunning()) {
            playTimer.stop();
            status.setText("Automatic playback paused.");
        } else {
            playTimer.start();
            status.setText("Running");
        }

        updateButtons();
    }

    private void runAll() {
        if (busy
                || !engine.isStarted()
                || engine.isComplete()) {
            return;
        }

        playTimer.stop();

        busy = true;
        status.setText("Running the remaining simulation days...");

        updateButtons();

        SwingWorker<Void, Void> worker = new SwingWorker<>() {

            @Override
            protected Void doInBackground() {
                engine.runRemaining();
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    status.setText("Simulation complete");

                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    status.setText("Simulation interrupted.");

                } catch (ExecutionException e) {
                    status.setText(
                            "Simulation stopped due to an error."
                    );

                    Throwable cause = e.getCause();

                    showError(
                            cause == null
                            ? e.getMessage()
                            : cause.getMessage()
                    );

                } finally {
                    busy = false;
                    refreshResults();
                }
            }
        };

        worker.execute();
    }

    private void saveHistory() {
        if (busy
                || !engine.isComplete()
                || savedThisRun) {
            return;
        }

        int choice = JOptionPane.showConfirmDialog(
                this,
                "Save this run's generated demand "
                + "to the Simulated data source?\n"
                + "It will not alter real stock "
                + "or manual observations.",
                "Save Simulation Results",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.QUESTION_MESSAGE
        );

        if (choice != JOptionPane.YES_OPTION) {
            return;
        }

        try {
            int count = engine.saveSimulatedDemand(analytics);

            savedThisRun = true;

            status.setText(
                    "Saved " + count
                    + " simulated demand observations."
            );

            JOptionPane.showMessageDialog(
                    this,
                    "Saved " + count
                    + " observations to Demand Analytics.",
                    "Simulation Saved",
                    JOptionPane.INFORMATION_MESSAGE
            );

            updateButtons();

        } catch (RuntimeException e) {
            showError(e.getMessage());
        }
    }

    public void refreshResults() {
        if (!initialPreviewStarted
                && isShowing()
                && !engine.isStarted()) {

            initialPreviewStarted = true;

            try {
                Settings settings = new Settings(
                        (Integer) daysBox.getValue(),
                        (Integer) demandBox.getValue(),
                        Long.parseLong(seedField.getText().trim()),
                        (Scenario) scenarioBox.getSelectedItem()
                );

                engine.start(settings);
                lastSettings = settings;

                for (int i = 0;
                        i < Math.min(3, settings.days());
                        i++) {
                    engine.advanceDay();
                }

                status.setText(
                        "Simulation started: "
                        + scenarioName(settings.scenario())
                );

            } catch (RuntimeException e) {
                status.setText(e.getMessage());
            }
        }

        if (!engine.isStarted()) {
            daysValue.setText("—");
            soldValue.setText("—");
            missedValue.setText("—");
            transferredValue.setText("—");

            chartInfo.setText("No results");
            progress.setText("Not started");

            dailyModel.setRowCount(0);
            stockModel.setRowCount(0);
            eventsModel.setRowCount(0);

            chart.setData(List.of());

            updateButtons();
            return;
        }

        Summary summary = engine.getSummary();

        daysValue.setText(
                summary.daysCompleted()
                + " / "
                + summary.totalDays()
        );

        soldValue.setText(
                String.valueOf(summary.sold())
        );

        missedValue.setText(
                String.valueOf(summary.missed())
        );

        transferredValue.setText(
                String.valueOf(summary.transferred())
        );

        String fillRate = summary.requested() == 0
                ? "—"
                : String.format(
                        Locale.UK,
                        "%.1f%%",
                        summary.sold() * 100.0
                        / summary.requested()
                );

        chartInfo.setText(
                "Demand fulfilment: " + fillRate
                + "  •  Low-stock store records: "
                + summary.lowStockRecords()
        );

        progress.setText(
                summary.complete()
                ? "Completed"
                : "In progress"
        );

        List<DayResult> days = engine.getDailyResults();

        dailyModel.setRowCount(0);

        for (DayResult day : days) {
            dailyModel.addRow(new Object[]{
                day.day(),
                day.date(),
                day.requested(),
                day.sold(),
                day.missed(),
                day.transferred(),
                day.lowStockRecords()
            });
        }

        chart.setData(days);

        stockModel.setRowCount(0);

        for (StockLevel stock : engine.getStockLevels()) {
            stockModel.addRow(new Object[]{
                stock.locationId(),
                stock.productCode(),
                stock.type()
                == com.wahaj.optistock.model.Stock.LocationType.STORE
                        ? "Retail Store"
                        : "Distribution Centre",
                stock.quantity(),
                stock.minimum(),
                stock.quantity() < stock.minimum()
                        ? "Low Stock"
                        : "Available"
            });
        }

        eventsModel.setRowCount(0);

        for (Event event : engine.getEvents()) {
            eventsModel.addRow(new Object[]{
                event.day(),
                event.message()
            });
        }

        updateButtons();
    }

    private void updateButtons() {
        boolean started = engine.isStarted();
        boolean unfinished = started && !engine.isComplete();

        startButton.setEnabled(!busy);

        nextButton.setEnabled(
                !busy
                && unfinished
                && !playTimer.isRunning()
        );

        playButton.setEnabled(!busy && unfinished);

        playButton.setText(
                playTimer.isRunning()
                ? "Pause"
                : "Auto Play"
        );

        runButton.setEnabled(!busy && unfinished);

        restartButton.setEnabled(
                !busy && lastSettings != null
        );

        saveButton.setEnabled(
                !busy
                && started
                && engine.isComplete()
                && !savedThisRun
        );

        scenarioBox.setEnabled(!busy);
        daysBox.setEnabled(!busy);
        demandBox.setEnabled(!busy);
        seedField.setEnabled(!busy);
    }

    private static String scenarioName(Scenario scenario) {
        return switch (scenario) {
            case NORMAL -> "Normal Operations";
            case DEMAND_SPIKE -> "Demand Spike";
            case SUPPLY_DISRUPTION -> "Supply Disruption";
        };
    }

    private JPanel metric(String title, JLabel value) {
        JPanel panel = whitePanel();
        panel.setLayout(new BorderLayout(0, 3));

        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER),
                new EmptyBorder(8, 10, 8, 10)
        ));

        panel.add(
                label(title, 11, Font.PLAIN, MUTED),
                BorderLayout.NORTH
        );

        value.setFont(
                new Font("Segoe UI", Font.BOLD, 22)
        );

        value.setForeground(INK);

        panel.add(value, BorderLayout.CENTER);

        return panel;
    }

    private JPanel whitePanel() {
        JPanel panel = new JPanel();
        panel.setBackground(Color.WHITE);

        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER),
                new EmptyBorder(8, 10, 8, 10)
        ));

        return panel;
    }

    private static JLabel label(
            String title,
            int size,
            int style,
            Color color) {

        JLabel label = new JLabel(title);

        label.setFont(
                new Font("Segoe UI", style, size)
        );

        label.setForeground(color);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);

        return label;
    }

    private static JButton button(
            String title,
            Color background,
            Color foreground) {

        JButton button = new JButton(title);

        button.setFont(
                new Font("Segoe UI", Font.BOLD, 12)
        );

        button.setBackground(background);
        button.setForeground(foreground);
        button.setFocusPainted(false);

        button.setBorder(
                new EmptyBorder(8, 10, 8, 10)
        );

        button.setCursor(
                Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        );

        return button;
    }

    private static JLabel legendLabel(
            String title, Color color) {

        return label(
                "●  " + title,
                11,
                Font.PLAIN,
                color
        );
    }

    private static DefaultTableModel tableModel(
            String... columns) {

        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(
                    int row,
                    int column) {
                return false;
            }
        };
    }

    private JScrollPane table(DefaultTableModel model) {
        JTable table = new JTable(model);

        table.setFont(
                new Font("Segoe UI", Font.PLAIN, 12)
        );

        table.setRowHeight(28);
        table.setShowGrid(false);
        table.setFillsViewportHeight(true);
        table.setAutoCreateRowSorter(true);

        table.setSelectionBackground(
                new Color(223, 246, 237)
        );

        table.setSelectionForeground(INK);

        table.getTableHeader().setFont(
                new Font("Segoe UI", Font.BOLD, 11)
        );

        table.getTableHeader().setBackground(
                new Color(238, 244, 248)
        );

        table.getTableHeader().setForeground(INK);

        table.getTableHeader().setPreferredSize(
                new Dimension(0, 30)
        );

        JScrollPane scroll = new JScrollPane(table);

        scroll.setBorder(
                BorderFactory.createLineBorder(BORDER)
        );

        scroll.getViewport().setBackground(Color.WHITE);

        return scroll;
    }

    private void warning(String message) {
        JOptionPane.showMessageDialog(
                this,
                message,
                "Live Simulation",
                JOptionPane.WARNING_MESSAGE
        );
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(
                this,
                message == null
                        ? "An unexpected simulation error occurred."
                        : message,
                "Simulation Error",
                JOptionPane.ERROR_MESSAGE
        );
    }

    private static class SimulationChart extends JPanel {

        private List<DayResult> days = List.of();

        SimulationChart() {
            setOpaque(false);
            setPreferredSize(new Dimension(220, 160));
        }

        void setData(List<DayResult> values) {
            days = List.copyOf(values);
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

            int left = 40;
            int right = Math.max(
                    left + 25,
                    getWidth() - 15
            );

            int top = 24;
            int bottom = Math.max(
                    top + 30,
                    getHeight() - 31
            );

            int width = right - left;
            int height = bottom - top;

            g.setFont(
                    new Font("Segoe UI", Font.PLAIN, 10)
            );

            if (days.isEmpty()) {
                g.setColor(MUTED);

                g.drawString(
                        "Run at least one day to see the demand chart.",
                        left,
                        top + height / 2
                );

                g.dispose();
                return;
            }

            long maximum = 1;

            for (DayResult day : days) {
                maximum = Math.max(
                        maximum,
                        day.requested()
                );
            }

            for (int line = 0; line <= 3; line++) {
                int y = bottom - line * height / 3;

                g.setColor(
                        new Color(230, 237, 241)
                );

                g.drawLine(left, y, right, y);

                g.setColor(MUTED);

                g.drawString(
                        String.valueOf(
                                Math.round(
                                        maximum * line / 3.0
                                )
                        ),
                        1,
                        y + 4
                );
            }

            Path2D requested = new Path2D.Double();
            Path2D sold = new Path2D.Double();
            Path2D missed = new Path2D.Double();

            for (int i = 0; i < days.size(); i++) {
                DayResult day = days.get(i);

                double x = left + (
                        days.size() == 1
                                ? width / 2.0
                                : width * i
                                / (double) (days.size() - 1)
                );

                double yRequested = bottom
                        - day.requested()
                        * (double) height / maximum;

                double ySold = bottom
                        - day.sold()
                        * (double) height / maximum;

                double yMissed = bottom
                        - day.missed()
                        * (double) height / maximum;

                if (i == 0) {
                    requested.moveTo(x, yRequested);
                    sold.moveTo(x, ySold);
                    missed.moveTo(x, yMissed);
                } else {
                    requested.lineTo(x, yRequested);
                    sold.lineTo(x, ySold);
                    missed.lineTo(x, yMissed);
                }
            }

            g.setStroke(new BasicStroke(
                    2f,
                    BasicStroke.CAP_ROUND,
                    BasicStroke.JOIN_ROUND
            ));

            g.setColor(NAVY);
            g.draw(requested);

            g.setColor(GREEN);
            g.draw(sold);

            g.setColor(RED);
            g.draw(missed);

            if (days.size() == 1) {
                DayResult day = days.get(0);
                int x = left + width / 2;

                drawDot(
                        g,
                        x,
                        bottom - (int) (
                                day.requested()
                                * (double) height / maximum
                        ),
                        NAVY
                );

                drawDot(
                        g,
                        x,
                        bottom - (int) (
                                day.sold()
                                * (double) height / maximum
                        ),
                        GREEN
                );

                drawDot(
                        g,
                        x,
                        bottom - (int) (
                                day.missed()
                                * (double) height / maximum
                        ),
                        RED
                );
            }

            g.setColor(MUTED);

            g.drawString(
                    "Day 1",
                    left,
                    bottom + 20
            );

            String end = "Day "
                    + days.get(days.size() - 1).day();

            g.drawString(
                    end,
                    right - g.getFontMetrics()
                            .stringWidth(end),
                    bottom + 20
            );

            g.dispose();
        }

        private void drawDot(
                Graphics2D g,
                int x,
                int y,
                Color color) {

            g.setColor(color);
            g.fillOval(x - 4, y - 4, 8, 8);
        }
    }
}
