package com.tonghui.canvas;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

/** A 部分独立运行入口，方便阶段演示和自测。 */
public final class TeachingCanvasApp {

    private TeachingCanvasApp() {
    }

    public static void main(String[] args) {
        boolean smoke = args.length > 0 && "--smoke".equals(args[0]);
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("同绘课堂 · 教学画布（A 画布底座）");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.add(new TeachingCanvas());
            frame.setSize(1400, 900);
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
            if (smoke) {
                javax.swing.Timer timer = new javax.swing.Timer(1200, e -> {
                    frame.dispose();
                    System.exit(0);
                });
                timer.setRepeats(false);
                timer.start();
            }
        });
    }
}
