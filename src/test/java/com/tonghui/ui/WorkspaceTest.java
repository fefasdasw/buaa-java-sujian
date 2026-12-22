package com.tonghui.ui;

import com.tonghui.canvas.ExportFormat;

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
            try {
                frame.pack();
                frame.setSize(800, 600);
                frame.validate();
                var help = java.util.Arrays.stream(frame.getJMenuBar().getComponents())
                        .filter(c -> c instanceof JMenu m && "帮助".equals(m.getText()))
                        .map(c -> ((JMenu) c).getItem(0)).findFirst().orElseThrow();
                if (!"使用说明".equals(help.getText()) || !KeyStroke.getKeyStroke("F1").equals(help.getAccelerator()))
                    throw new AssertionError("help shortcut");
                JButton brush = findButton(frame.getContentPane(), "画笔");
                if (brush.getIcon() == null) throw new AssertionError("brush icon");
                help.doClick();
                Guide guide = java.util.Arrays.stream(frame.getOwnedWindows())
                        .filter(Guide.class::isInstance).map(Guide.class::cast).findFirst().orElseThrow();
                if (!guide.isShowing() || guide.isModal() || !guide.isResizable())
                    throw new AssertionError("help window");
                JMenu fileMenu = java.util.Arrays.stream(frame.getJMenuBar().getComponents())
                        .filter(c -> c instanceof JMenu m && "文件".equals(m.getText()))
                        .map(JMenu.class::cast).findFirst().orElseThrow();
                if (java.util.Arrays.stream(fileMenu.getMenuComponents())
                        .noneMatch(c -> c instanceof JMenuItem i && "导入文件…".equals(i.getText())))
                    throw new AssertionError("import menu");
                if (java.util.Arrays.stream(fileMenu.getMenuComponents())
                        .anyMatch(c -> c instanceof JMenuItem i
                                && ("打开工程…".equals(i.getText())
                                || KeyStroke.getKeyStroke("ctrl O").equals(i.getAccelerator()))))
                    throw new AssertionError("open project menu");
                if (java.util.Arrays.stream(fileMenu.getMenuComponents())
                        .noneMatch(c -> c instanceof JMenuItem i && "另存为…".equals(i.getText())))
                    throw new AssertionError("save as menu");
                for (String extension : java.util.List.of("pptx", "pdf", "docx", "png")) {
                    if (java.util.Arrays.stream(ExportFormat.values())
                            .noneMatch(format -> extension.equals(format.extension())))
                        throw new AssertionError("missing export format: " + extension);
                }
                if (!java.util.Arrays.asList(FileImport.filter().getExtensions())
                        .containsAll(java.util.List.of("pdf", "doc", "docx", "png", "pptx")))
                    throw new AssertionError("import formats");
                String[] keywords = {"9527", "图层", "点名", "PPTX", "PNG", "连不上"};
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
                JScrollPane canvasScroll = canvasScrollPane(frame.canvas, frame.canvas.getDrawingView());
                if (!Color.WHITE.equals(frame.canvas.getDrawingView().getBackground())
                        || !Color.WHITE.equals(canvasScroll.getViewport().getBackground()))
                    throw new AssertionError("canvas background must be white");
                double initialScale = frame.canvas.getDrawingView().getScaleFactor();
                Point anchorViewPoint = SwingUtilities.convertPoint(
                        canvasScroll, new Point(100, 100), frame.canvas.getDrawingView());
                var anchorDrawing =
                        frame.canvas.getDrawingView().viewToDrawing(anchorViewPoint);
                canvasScroll.dispatchEvent(new java.awt.event.MouseWheelEvent(
                        canvasScroll, java.awt.event.MouseEvent.MOUSE_WHEEL,
                        System.currentTimeMillis(), 0, 100, 100, 0, false,
                        java.awt.event.MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, -1));
                double zoomedIn = frame.canvas.getDrawingView().getScaleFactor();
                if (zoomedIn <= initialScale)
                    throw new AssertionError("mouse wheel did not zoom in");
                Point movedViewPoint = SwingUtilities.convertPoint(
                        canvasScroll, new Point(100, 100), frame.canvas.getDrawingView());
                var movedDrawing =
                        frame.canvas.getDrawingView().viewToDrawing(movedViewPoint);
                if (Math.abs(movedDrawing.x - anchorDrawing.x) > 1.5
                        || Math.abs(movedDrawing.y - anchorDrawing.y) > 1.5)
                    throw new AssertionError("mouse wheel zoom moved the pointer anchor");
                canvasScroll.dispatchEvent(new java.awt.event.MouseWheelEvent(
                        canvasScroll, java.awt.event.MouseEvent.MOUSE_WHEEL,
                        System.currentTimeMillis(), 0, 100, 100, 0, false,
                        java.awt.event.MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, 1));
                if (frame.canvas.getDrawingView().getScaleFactor() >= zoomedIn)
                    throw new AssertionError("mouse wheel did not zoom out");
                var presentation = Files.createTempFile("白板", ".pptx").toFile();
                var png = Files.createTempFile("白板", ".png").toFile();
                presentation.deleteOnExit();
                png.deleteOnExit();
                frame.canvas.addRectangle(10, 10, 90, 60);
                frame.canvas.newPage();
                frame.canvas.addText("同绘测试", 50, 30);
                frame.saveTo(presentation);
                if (!frame.getTitle().contains(presentation.getName())
                        || presentation.length() == 0)
                    throw new AssertionError("PPTX not exported");
                frame.canvas.undo();
                if (frame.canvas.getDrawingView().getDrawing().getChildCount() != 0)
                    throw new AssertionError("undo history lost after save");
                frame.canvas.redo();
                if (frame.canvas.getDrawingView().getDrawing().getChildCount() != 1)
                    throw new AssertionError("redo failed");
                if (frame.canvas.pageCount() != 2)
                    throw new AssertionError("pages lost after export");
                for (int i = 0; i < 2; i++) {
                    frame.canvas.gotoPage(i);
                    if (frame.canvas.getDrawingView().getDrawing().getChildCount() != 1)
                        throw new AssertionError("missing figure on page " + i);
                }
                try (var zip = new java.util.zip.ZipFile(presentation)) {
                    long slides = zip.stream().filter(e ->
                            e.getName().matches("ppt/slides/slide\\d+\\.xml")).count();
                    if (slides != 2) throw new AssertionError("wrong exported slide count");
                }
                frame.canvas.exportPng(png);
                if (ImageIO.read(png) == null) throw new AssertionError("invalid PNG");
                System.out.println("PASS: toolbar, wheel zoom, two pages, exports, undo/redo, no open project");
            } catch (IOException e) {
                throw new AssertionError(e);
            } finally {
                frame.dispose();
            }
        });
    }

    private static JButton findButton(Container container, String text) {
        for (Component child : container.getComponents()) {
            if (child instanceof JButton button && text.equals(button.getText())) {
                return button;
            }
            if (!(child instanceof JButton) && child instanceof Container nested) {
                JButton found = findButton(nested, text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static JScrollPane canvasScrollPane(Container container, Component view) {
        for (Component child : container.getComponents()) {
            if (child instanceof JScrollPane scroll
                    && scroll.getViewport().getView() == view) {
                return scroll;
            }
            if (child instanceof Container nested) {
                JScrollPane found = canvasScrollPane(nested, view);
                if (found != null) return found;
            }
        }
        return null;
    }
}
