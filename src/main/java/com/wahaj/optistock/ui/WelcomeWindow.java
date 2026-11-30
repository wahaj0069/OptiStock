
package com.wahaj.optistock.ui;

import com.wahaj.optistock.ApplicationSetup;
import java.awt.*;
import java.net.URL;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

public class WelcomeWindow extends JFrame {

    private static final Color NAVY = new Color(18, 37, 57);
    private static final Color GREEN = new Color(0, 159, 112);
    private static final Color LIGHT = new Color(190, 210, 223);

    public WelcomeWindow() {

        setTitle("Welcome to OptiStock");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(850, 650);
        setResizable(false);
        setLocationRelativeTo(null);

        JPanel background = new GradientPanel();
        background.setLayout(new BorderLayout());
        background.setBorder(new EmptyBorder(25, 35, 20, 35));

        JPanel content = new JPanel();
        content.setOpaque(false);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));

        content.add(Box.createVerticalGlue());

        JLabel logo = new JLabel();
        logo.setAlignmentX(Component.CENTER_ALIGNMENT);

        URL logoPath = getClass().getResource("/images/stmarys_logo.png");

        if (logoPath != null) {
            ImageIcon original = new ImageIcon(logoPath);

            double scale = Math.min(
                    150.0 / original.getIconWidth(),
                    125.0 / original.getIconHeight());

            Image image = original.getImage().getScaledInstance(
                    Math.max(1, (int) (original.getIconWidth() * scale)),
                    Math.max(1, (int) (original.getIconHeight() * scale)),
                    Image.SCALE_SMOOTH);

            logo.setIcon(new ImageIcon(image));
        } else {
            logo.setText("St Mary's University");
            logo.setFont(new Font("Segoe UI", Font.BOLD, 22));
            logo.setForeground(Color.WHITE);
        }

        content.add(logo);
        content.add(Box.createVerticalStrut(25));

        JLabel title = createLabel(
                "OptiStock", 52, Font.BOLD, Color.WHITE);

        content.add(title);
        content.add(Box.createVerticalStrut(8));

        content.add(createLabel(
                "SUPERMARKET DISTRIBUTION & STOCK OPTIMISATION",
                14, Font.BOLD, LIGHT));

        content.add(Box.createVerticalStrut(22));

        JPanel line = new JPanel();
        line.setBackground(GREEN);
        line.setMaximumSize(new Dimension(110, 3));
        line.setAlignmentX(Component.CENTER_ALIGNMENT);

        content.add(line);
        content.add(Box.createVerticalStrut(23));

        content.add(createLabel(
                "CPS5001 — Data Structures and Algorithms",
                16, Font.PLAIN, Color.WHITE));

        content.add(Box.createVerticalStrut(7));

        content.add(createLabel(
                "Assessment 2 | Software Artefact",
                13, Font.PLAIN, LIGHT));

        content.add(Box.createVerticalStrut(27));

        content.add(createLabel(
                "Developed by",
                12, Font.PLAIN, LIGHT));

        content.add(Box.createVerticalStrut(6));

        content.add(createLabel(
                "Wahaj Ibn E Zahid",
                21, Font.BOLD, Color.WHITE));

        content.add(Box.createVerticalStrut(5));

        content.add(createLabel(
                "Student ID: 2511698",
                13, Font.PLAIN, LIGHT));

        content.add(Box.createVerticalStrut(28));

        JButton enterButton = new JButton("Enter System  →");

        enterButton.setFont(
                new Font("Segoe UI", Font.BOLD, 15));

        enterButton.setForeground(Color.WHITE);
        enterButton.setBackground(GREEN);
        enterButton.setFocusPainted(false);
        enterButton.setOpaque(true);

        enterButton.setBorder(
                new EmptyBorder(14, 38, 14, 38));

        enterButton.setMaximumSize(
                new Dimension(240, 50));

        enterButton.setAlignmentX(
                Component.CENTER_ALIGNMENT);

        enterButton.setCursor(
                Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        enterButton.addActionListener(e -> {

            enterButton.setEnabled(false);

            try {
                MainWindow mainWindow =
                        ApplicationSetup.createMainWindow();

                mainWindow.setVisible(true);
                dispose();

            } catch (RuntimeException exception) {

                JOptionPane.showMessageDialog(
                        this,
                        "Unable to start OptiStock.\n\n"
                                + exception.getMessage(),
                        "Startup Error",
                        JOptionPane.ERROR_MESSAGE);

                enterButton.setEnabled(true);
            }
        });

        content.add(enterButton);
        content.add(Box.createVerticalGlue());

        background.add(content, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);

        JLabel copyright = new JLabel(
                "© 2026 Wahaj Ibn E Zahid");

        copyright.setFont(
                new Font("Segoe UI", Font.PLAIN, 11));

        copyright.setForeground(LIGHT);

        JLabel module = new JLabel("OptiStock  |  CPS5001");

        module.setFont(
                new Font("Segoe UI", Font.PLAIN, 11));

        module.setForeground(LIGHT);

        footer.add(copyright, BorderLayout.WEST);
        footer.add(module, BorderLayout.EAST);

        background.add(footer, BorderLayout.SOUTH);

        setContentPane(background);
        getRootPane().setDefaultButton(enterButton);
    }

    private JLabel createLabel(String text, int size,
                               int style, Color color) {

        JLabel label = new JLabel(text);

        label.setFont(new Font("Segoe UI", style, size));
        label.setForeground(color);
        label.setAlignmentX(Component.CENTER_ALIGNMENT);
        label.setHorizontalAlignment(SwingConstants.CENTER);

        return label;
    }

    private static class GradientPanel extends JPanel {

        @Override
        protected void paintComponent(Graphics graphics) {

            super.paintComponent(graphics);

            Graphics2D g = (Graphics2D) graphics.create();

            g.setRenderingHint(
                    RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);

            GradientPaint gradient = new GradientPaint(
                    0, 0, NAVY,
                    getWidth(), getHeight(),
                    new Color(15, 67, 70));

            g.setPaint(gradient);

            g.fillRect(0, 0, getWidth(), getHeight());

            g.dispose();
        }
    }
}
