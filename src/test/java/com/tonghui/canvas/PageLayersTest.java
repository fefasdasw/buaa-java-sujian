package com.tonghui.canvas;

import javax.swing.*;
import java.awt.BorderLayout;
import java.io.File;
import java.io.IOException;

public final class PageLayersTest {
    private static JList<?> list(TeachingCanvas canvas) {
        JPanel panel = (JPanel) ((BorderLayout) canvas.getLayout()).getLayoutComponent(BorderLayout.EAST);
        return (JList<?>) ((JScrollPane) panel.getComponent(0)).getViewport().getView();
    }

    private static void check(TeachingCanvas c, String expected, int... counts) {
        var model = list(c).getModel();
        if (model.getSize() != counts.length) throw new AssertionError("layer count: " + model.getSize());
        for (int i = 0; i < counts.length; i++) {
            if (!model.getElementAt(i).toString().endsWith(" " + counts[i] + " 个对象"))
                throw new AssertionError(model.getElementAt(i));
        }
        StringBuilder order = new StringBuilder();
        for (var figure : c.getDrawingView().getDrawing().getFiguresFrontToBack()) {
            order.append(figure.getClass().getSimpleName().charAt("Teaching".length()));
        }
        if (!expected.contentEquals(order)) throw new AssertionError(order + " != " + expected);
    }

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var a = new TeachingCanvas();
            var b = new TeachingCanvas();
            a.addListener(b::applyRemote);
            a.addRectangle(0, 0, 80, 80);
            a.addEllipse(0, 0, 80, 80);
            check(a, "ER", 2);
            a.newLayer();
            check(b, "ER", 0, 2);
            a.addLine(0, 0, 80, 80);
            list(a).setSelectedIndex(1);
            a.addText("底层", 5, 5);
            check(a, "LTER", 1, 3);
            check(b, "LTER", 1, 3);
            a.moveLayer(-1);
            check(a, "TERL", 3, 1);
            check(b, "TERL", 3, 1);
            a.undo();
            check(b, "LTER", 1, 3);
            a.redo();
            check(a, "TERL", 3, 1);
            a.newPage();
            check(a, "", 0);
            a.gotoPage(0);
            check(a, "TERL", 3, 1);
            try {
                var file = File.createTempFile("layers", ".thui");
                file.deleteOnExit();
                a.save(file);
                var c = new TeachingCanvas();
                c.load(file);
                check(c, "TERL", 3, 1);
                c.addRectangle(1, 1, 40, 40);
                check(c, "RTERL", 4, 1);
                if (args.length > 0) {
                    c.load(new File(args[0]));
                    check(c, "ER", 2);
                }
            } catch (IOException e) {
                throw new AssertionError(e);
            }
            System.out.println("PASS: grouping, reordering, sync, history, pages, persistence");
        });
    }
}
