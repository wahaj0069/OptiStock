
package com.wahaj.optistock.ui;

import com.wahaj.optistock.model.DistributionCentre;
import com.wahaj.optistock.service.NetworkService;
import java.awt.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;

public class DistributionCentresPage extends JPanel {

    private final Color green = new Color(0, 159, 112);
    private final Color navy = new Color(18, 37, 57);
    private final Color background = new Color(245, 248, 251);
    private final Color textColor = new Color(32, 51, 72);
    private final Color muted = new Color(108, 127, 146);
    private final Color border = new Color(222, 231, 237);

    private final NetworkService network;
    private final DefaultTableModel tableModel;
    private final JTable table;
    private final JTextField searchField = new JTextField();
    private final JLabel totalLabel = new JLabel();
    private final JLabel resultsLabel = new JLabel();

    public DistributionCentresPage(NetworkService network) {
        if (network == null) {
            throw new IllegalArgumentException("Network service is required");
        }

        this.network = network;
        setLayout(new BorderLayout(0, 7));
        setBackground(background);

        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setOpaque(false);

        JPanel heading = new JPanel();
        heading.setOpaque(false);
        heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));

        heading.add(label(
                "Warehouse directory",
                13, Font.PLAIN, muted));

        header.add(heading, BorderLayout.WEST);

        JButton add = button("+ Add Centre", green, Color.WHITE);
        add.addActionListener(e -> addCentre());

        header.add(add, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        JPanel card = new JPanel(new BorderLayout(0, 7));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(border),
                new EmptyBorder(8, 10, 8, 10)));

        JPanel controls = new JPanel(new BorderLayout(0, 7));
        controls.setOpaque(false);

        JPanel summary = new JPanel(new BorderLayout());
        summary.setOpaque(false);

        totalLabel.setFont(new Font("Segoe UI", Font.BOLD, 19));
        totalLabel.setForeground(textColor);

        summary.add(totalLabel, BorderLayout.WEST);
        summary.add(label("Warehouse directory", 12, Font.PLAIN, muted),
                BorderLayout.EAST);

        controls.add(summary, BorderLayout.NORTH);

        JPanel searchBar = new JPanel(new BorderLayout(10, 0));
        searchBar.setOpaque(false);

        searchField.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        searchField.setToolTipText("Search centre ID, name or location");
        searchField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(border),
                new EmptyBorder(8, 10, 8, 10)));

        searchField.addActionListener(e -> refreshTable());
        searchBar.add(searchField, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 0));
        actions.setOpaque(false);

        JButton search = button("Search", navy, Color.WHITE);
        search.addActionListener(e -> refreshTable());

        JButton showAll = button(
                "Show All", new Color(237, 243, 247), textColor);

        showAll.addActionListener(e -> {
            searchField.setText("");
            refreshTable();
        });

        JButton edit = button(
                "Edit Selected", new Color(237, 243, 247), textColor);

        edit.addActionListener(e -> editCentre());

        JButton delete = button(
                "Delete Selected", new Color(255, 239, 239),
                new Color(171, 48, 58));

        delete.addActionListener(e -> deleteCentre());

        actions.add(search);
        actions.add(showAll);
        actions.add(edit);
        actions.add(delete);

        searchBar.add(actions, BorderLayout.EAST);
        controls.add(searchBar, BorderLayout.SOUTH);

        card.add(controls, BorderLayout.NORTH);

        tableModel = new DefaultTableModel(
                new String[]{
                    "Centre ID", "Distribution Centre", "Location"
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
        table.setFillsViewportHeight(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setSelectionBackground(new Color(226, 247, 238));
        table.setSelectionForeground(textColor);

        table.getTableHeader().setFont(
                new Font("Segoe UI", Font.BOLD, 12));

        table.getTableHeader().setForeground(textColor);
        table.getTableHeader().setBackground(new Color(239, 245, 248));
        table.getTableHeader().setPreferredSize(new Dimension(0, 30));

        table.getColumnModel().getColumn(0).setPreferredWidth(115);
        table.getColumnModel().getColumn(1).setPreferredWidth(320);
        table.getColumnModel().getColumn(2).setPreferredWidth(220);

        JScrollPane tableScroll = new JScrollPane(table);
        tableScroll.setBorder(BorderFactory.createLineBorder(border));
        tableScroll.getViewport().setBackground(Color.WHITE);

        card.add(tableScroll, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);

        resultsLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        resultsLabel.setForeground(muted);

        footer.add(resultsLabel, BorderLayout.WEST);


        card.add(footer, BorderLayout.SOUTH);
        add(card, BorderLayout.CENTER);

        refreshTable();
    }

    private void addCentre() {
        DistributionCentre centre = centreForm(null);

        if (centre == null) {
            return;
        }

        try {
            if (!network.addCentre(centre)) {
                warning("A distribution centre with this ID already exists.");
                return;
            }

            searchField.setText("");
            refreshTable();

        } catch (IllegalStateException e) {
            error(e.getMessage());
        }
    }

    private void editCentre() {
        DistributionCentre selected = selectedCentre();

        if (selected == null) {
            return;
        }

        DistributionCentre updated = centreForm(selected);

        if (updated == null) {
            return;
        }

        try {
            if (!network.updateCentre(
                    selected.getCentreId(),
                    updated.getName(),
                    updated.getLocation())) {

                warning("Unable to update this distribution centre.");
                return;
            }

            refreshTable();

        } catch (IllegalStateException e) {
            error(e.getMessage());
        }
    }

    private void deleteCentre() {
        DistributionCentre selected = selectedCentre();

        if (selected == null) {
            return;
        }

        int choice = JOptionPane.showConfirmDialog(
                this,
                "Delete " + selected.getName()
                        + " (" + selected.getCentreId() + ")?",
                "Confirm deletion",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE
        );

        if (choice != JOptionPane.YES_OPTION) {
            return;
        }

        try {
            if (!network.removeCentre(selected.getCentreId())) {
                warning("This distribution centre could not be found.");
                return;
            }

            refreshTable();

        } catch (IllegalStateException e) {
            error(e.getMessage());
        }
    }

    private DistributionCentre selectedCentre() {
        int row = table.getSelectedRow();

        if (row == -1) {
            warning("Select a distribution centre first.");
            return null;
        }

        String id = String.valueOf(tableModel.getValueAt(row, 0));
        DistributionCentre centre = network.findCentre(id);

        if (centre == null) {
            warning("This distribution centre is no longer available.");
        }

        return centre;
    }

    private DistributionCentre centreForm(DistributionCentre current) {
        JTextField idField = new JTextField(20);
        JTextField nameField = new JTextField(20);
        JTextField locationField = new JTextField(20);

        if (current != null) {
            idField.setText(current.getCentreId());
            idField.setEditable(false);

            nameField.setText(current.getName());
            locationField.setText(current.getLocation());
        }

        JPanel form = new JPanel(new GridLayout(3, 2, 12, 15));
        form.setBorder(new EmptyBorder(8, 10, 8, 10));

        form.add(new JLabel("Centre ID"));
        form.add(idField);

        form.add(new JLabel("Centre Name"));
        form.add(nameField);

        form.add(new JLabel("Location"));
        form.add(locationField);

        while (true) {
            int choice = JOptionPane.showConfirmDialog(
                    this,
                    form,
                    current == null
                            ? "Add Distribution Centre"
                            : "Edit Distribution Centre",
                    JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE
            );

            if (choice != JOptionPane.OK_OPTION) {
                return null;
            }

            String id = idField.getText()
                    .trim().toUpperCase(Locale.ROOT);

            String name = nameField.getText().trim();
            String location = locationField.getText().trim();

            if (id.isBlank() || name.isBlank() || location.isBlank()) {
                warning("Complete all three fields.");
                continue;
            }

            return new DistributionCentre(id, name, location);
        }
    }

    public void refreshTable() {
        String query = searchField.getText()
                .trim().toLowerCase(Locale.ROOT);

        List<DistributionCentre> matches = new ArrayList<>();

        for (DistributionCentre centre : network.getAllCentres()) {
            if (query.isEmpty()
                    || centre.getCentreId().toLowerCase(Locale.ROOT).contains(query)
                    || centre.getName().toLowerCase(Locale.ROOT).contains(query)
                    || centre.getLocation().toLowerCase(Locale.ROOT).contains(query)) {

                matches.add(centre);
            }
        }

        matches.sort(Comparator.comparing(DistributionCentre::getCentreId));
        tableModel.setRowCount(0);

        for (DistributionCentre centre : matches) {
            tableModel.addRow(new Object[]{
                centre.getCentreId(),
                centre.getName(),
                centre.getLocation()
            });
        }

        int total = network.getCentreCount();

        totalLabel.setText(total + (total == 1
                ? " Distribution Centre"
                : " Distribution Centres"));

        resultsLabel.setText(
                "Showing " + matches.size() + " of " + total + " centres");
    }

    private JLabel label(String text, int size, int style, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(new Font("Segoe UI", style, size));
        label.setForeground(color);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        return label;
    }

    private JButton button(String text, Color background, Color foreground) {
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
        JOptionPane.showMessageDialog(
                this, message,
                "Distribution Centres",
                JOptionPane.WARNING_MESSAGE);
    }

    private void error(String message) {
        JOptionPane.showMessageDialog(
                this, message,
                "Save Error",
                JOptionPane.ERROR_MESSAGE);
    }
}
