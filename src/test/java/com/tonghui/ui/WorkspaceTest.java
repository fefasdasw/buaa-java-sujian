package com.tonghui.ui;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.nio.file.Files;

public final class WorkspaceTest {
    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            TonghuiApp.configureStyle();
            MainFrame frame = new MainFrame();
            MainFrame reopened = new MainFrame();
            try {
                frame.pack();
                frame.setSize(800, 600);
                frame.validate();
                var help = java.util.Arrays.stream(frame.getJMenuBar().getComponents())
                        .filter(c -> c instanceof JMenu m && "帮助".equals(m.getText()))
                        .map(c -> ((JMenu) c).getItem(0)).findFirst().orElseThrow();
                if (!"使用说明".equals(help.getText()) || !KeyStroke.getKeyStroke("F1").equals(help.getAccelerator()))
                    throw new AssertionError("help shortcut");
                help.doClick();
                Guide guide = java.util.Arrays.stream(frame.getOwnedWindows())
                        .filter(Guide.class::isInstance).map(Guide.class::cast).findFirst().orElseThrow();
                if (!guide.isShowing() || guide.isModal() || !guide.isResizable())
                    throw new AssertionError("help window");
                String[] keywords = {"9527", "图层", "点名", "pptx", "PNG", "连不上"};
                for (int i = 0; i < keywords.length; i++) {
                    guide.topics.setSelectedIndex(i);
                    if (!guide.content.getText().contains(keywords[i])) throw new AssertionError(keywords[i]);
                }
                guide.getRootPane().getActionForKeyStroke(KeyStroke.getKeyStroke("ESCAPE"))
                        .actionPerformed(new java.awt.event.ActionEvent(guide, 0, "close"));
                if (guide.isVisible()) throw new AssertionError("Esc");
                help.doClick();
                help.doClick();
                if (!guide.isShowing() || guide.topics.getSelectedIndex() != 5
                        || java.util.Arrays.stream(frame.getOwnedWindows()).filter(Guide.class::isInstance).count() != 1)
                    throw new AssertionError("reuse help dialog");
                guide.setVisible(false);
                System.out.println("PASS: help menu, F1 binding, six topics, Esc, reuse");
                var layout = (BorderLayout) frame.canvas.getLayout();
                var scroll = (JScrollPane) layout.getLayoutComponent(BorderLayout.NORTH);
                if (scroll.getViewport().getHeight() < scroll.getViewport().getView().getPreferredSize().height)
                    throw new AssertionError("clipped toolbar");
                var project = Files.createTempFile("白板", ".thui").toFile();
                var png = Files.createTempFile("白板", ".png").toFile();
                project.deleteOnExit();
                png.deleteOnExit();
                frame.canvas.addRectangle(10, 10, 90, 60);
                frame.canvas.newPage();
                frame.canvas.addText("同绘测试", 50, 30);
                frame.saveTo(project);
                frame.canvas.undo();
                if (frame.canvas.getDrawingView().getDrawing().getChildCount() != 0)
                    throw new AssertionError("undo history lost after save");
                frame.canvas.redo();
                if (frame.canvas.getDrawingView().getDrawing().getChildCount() != 1)
                    throw new AssertionError("redo failed");
                reopened.load(project);
                if (reopened.canvas.pageCount() != 2 || !reopened.getTitle().contains(project.getName()))
                    throw new AssertionError("project not restored");
                for (int i = 0; i < 2; i++) {
                    reopened.canvas.gotoPage(i);
                    if (reopened.canvas.getDrawingView().getDrawing().getChildCount() != 1)
                        throw new AssertionError("missing figure on page " + i);
                }
                reopened.canvas.exportPng(png);
                if (ImageIO.read(png) == null) throw new AssertionError("invalid PNG");
                System.out.println("PASS: toolbar, two pages, save, undo/redo, reopen, PNG");
            } catch (IOException e) {
                throw new AssertionError(e);
            } finally {
                frame.dispose();
                reopened.dispose();
            }
        });
    }
}
