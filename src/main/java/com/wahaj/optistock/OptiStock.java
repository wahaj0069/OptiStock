
package com.wahaj.optistock;

import com.wahaj.optistock.ui.WelcomeWindow;
import javax.swing.SwingUtilities;

public class OptiStock {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            WelcomeWindow window = new WelcomeWindow();
            window.setVisible(true);
        });
    }
}
