package com.tonghui.ui;

import javax.swing.*;
import javax.swing.plaf.FontUIResource;
import java.awt.Font;

public final class TonghuiApp {
    private TonghuiApp() {}

    public static void main(String[] args) {
        OfficeConvertWorker.warmUp();
        SwingUtilities.invokeLater(() -> {
            configureStyle();
            new MainFrame().setVisible(true);
        });
    }

    static void configureStyle() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (ReflectiveOperationException | UnsupportedLookAndFeelException ignored) {
            // Use Swing defaults on platforms without a native look and feel.
        }
        Font font = new Font("Microsoft YaHei UI", Font.PLAIN, 13);
        if (!font.canDisplay('绘')) font = new Font(Font.DIALOG, Font.PLAIN, 13);
        for (String type : new String[]{"Label", "Menu", "MenuItem", "Button",
                "ToggleButton", "CheckBox", "List", "ToolTip", "Spinner"}) {
            UIManager.put(type + ".font", new FontUIResource(font));
        }
    }
}
