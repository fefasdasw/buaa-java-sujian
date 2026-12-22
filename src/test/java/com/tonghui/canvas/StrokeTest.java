package com.tonghui.canvas;

import com.tonghui.contract.Operation;
import org.jhotdraw.draw.AttributeKeys;
import org.jhotdraw.draw.DefaultDrawingView;
import org.jhotdraw.draw.Figure;
import org.jhotdraw.draw.tool.Tool;
import org.jhotdraw.geom.BezierPath;

import javax.swing.JButton;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;
import java.awt.BasicStroke;
import java.awt.Component;
import java.awt.Container;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.io.File;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

public final class StrokeTest {
    public static void main(String[] args) throws Exception {
        List<Operation> operations = new CopyOnWriteArrayList<>();
        AtomicReference<TeachingStroke> sourceStroke = new AtomicReference<>();
        AtomicReference<File> presentationFile = new AtomicReference<>();

        SwingUtilities.invokeAndWait(() -> {
            try {
                TeachingCanvas canvas = new TeachingCanvas();
                canvas.setSize(1280, 720);
                canvas.doLayout();
                canvas.addListener(operations::add);

                button(canvas, "画笔").doClick();
                JToolBar toolbar = toolBar(canvas);
                int selectIndex = componentIndex(toolbar, "选择");
                int brushIndex = componentIndex(toolbar, "画笔");
                check(brushIndex == selectIndex + 1, "画笔按钮应紧挨在选择右侧");
                DefaultDrawingView view = canvas.getDrawingView();
                Tool tool = view.getEditor().getTool();
                check(tool instanceof TeachingStrokeTool, "画笔应使用连续采样工具");

                Point[] points = {
                        new Point(120, 160), new Point(155, 130), new Point(195, 120),
                        new Point(235, 132), new Point(275, 160), new Point(315, 170),
                        new Point(355, 150), new Point(395, 120)
                };
                tool.mousePressed(mouseEvent(view, points[0], MouseEvent.MOUSE_PRESSED));
                for (int i = 1; i < points.length; i++) {
                    tool.mouseDragged(mouseEvent(view, points[i], MouseEvent.MOUSE_DRAGGED));
                }
                tool.mouseReleased(mouseEvent(view, points[points.length - 1],
                        MouseEvent.MOUSE_RELEASED));

                check(count(canvas) == 1, "拖动后应生成 1 条画笔路径");
                Figure figure = canvas.getDrawingView().getDrawing()
                        .getFiguresFrontToBack().get(0);
                check(figure instanceof TeachingStroke, "画笔应保存为矢量路径");
                TeachingStroke stroke = (TeachingStroke) figure;
                check(stroke.getNodeCount() > 30, "稀疏鼠标事件之间应自动补足密集采样点");
                boolean curved = false;
                for (int i = 0; i < stroke.getNodeCount(); i++) {
                    BezierPath.Node node = stroke.getNode(i);
                    curved |= node.getMask() != 0;
                }
                check(curved, "画笔路径应包含平滑曲线控制点");
                check(stroke.createHandles(0).size() <= 10, "选中画笔时不应显示所有采样节点手柄");
                check(Integer.valueOf(BasicStroke.CAP_ROUND).equals(
                        stroke.get(AttributeKeys.STROKE_CAP)), "画笔端点应为圆头");
                check(Double.valueOf(2.0).equals(
                        stroke.get(AttributeKeys.STROKE_WIDTH)), "画笔应沿用当前线宽");
                check(canvas.getDrawingView().getSelectionCount() == 0,
                        "画笔松开后不应自动选中或显示边框");
                if (args.length > 0) canvas.exportPng(new File(args[0]));

                canvas.undo();
                check(count(canvas) == 0, "撤销应移除画笔");
                canvas.redo();
                check(count(canvas) == 1, "重做应恢复画笔");
                canvas.getDrawingView().clearSelection();

                button(canvas, "选择").doClick();
                DefaultDrawingView selectionView = canvas.getDrawingView();
                Tool selectionTool = selectionView.getEditor().getTool();
                selectionTool.mousePressed(mouseEvent(selectionView,
                        new Point(155, 130), MouseEvent.MOUSE_PRESSED));
                selectionTool.mouseReleased(mouseEvent(selectionView,
                        new Point(155, 130), MouseEvent.MOUSE_RELEASED));
                check(selectionView.getSelectionCount() == 1,
                        "使用选择工具点中画笔后才应显示边框");

                File file = File.createTempFile("tonghui-stroke-", ".pptx");
                file.deleteOnExit();
                canvas.save(file);
                check(file.length() > 0, "导出 PPTX 后应保留画笔内容");

                presentationFile.set(file);
                sourceStroke.set(stroke);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });

        SwingUtilities.invokeAndWait(() -> {
            TeachingCanvas target = new TeachingCanvas();
            for (Operation operation : operations) target.applyRemote(operation);
            check(count(target) == 1, "远端应同步到 1 条画笔路径");
            Figure figure = target.getDrawingView().getDrawing()
                    .getFiguresFrontToBack().get(0);
            check(figure instanceof TeachingStroke, "远端应恢复为画笔路径");
            check(((TeachingStroke) figure).getNodeCount() == sourceStroke.get().getNodeCount(),
                    "远端画笔路径节点应完整同步");
            if (presentationFile.get() != null) presentationFile.get().delete();
        });
        System.out.println("PASS: 画笔绘制、撤销重做、PPTX 导出、课堂同步");
    }

    private static MouseEvent mouseEvent(Component source, Point point, int id) {
        return new MouseEvent(source, id, System.currentTimeMillis(), 0,
                point.x, point.y, 1, false, MouseEvent.BUTTON1);
    }

    private static JButton button(Container container, String text) {
        JButton found = findButton(container, text);
        if (found != null) return found;
        throw new AssertionError("未找到按钮: " + text);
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

    private static JToolBar toolBar(Container container) {
        for (Component child : container.getComponents()) {
            if (child instanceof JToolBar toolbar) return toolbar;
            if (child instanceof Container nested) {
                JToolBar found = toolBar(nested);
                if (found != null) return found;
            }
        }
        throw new AssertionError("未找到工具栏");
    }

    private static int componentIndex(JToolBar toolbar, String text) {
        for (int i = 0; i < toolbar.getComponentCount(); i++) {
            if (toolbar.getComponent(i) instanceof JButton button && text.equals(button.getText())) {
                return i;
            }
        }
        throw new AssertionError("工具栏中未找到按钮: " + text);
    }

    private static int count(TeachingCanvas canvas) {
        return canvas.getDrawingView().getDrawing().getFiguresFrontToBack().size();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
