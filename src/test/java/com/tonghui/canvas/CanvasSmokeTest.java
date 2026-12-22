package com.tonghui.canvas;

import com.tonghui.contract.Operation;
import com.tonghui.net.MockNetService;
import org.jhotdraw.draw.AttributeKeys;
import org.jhotdraw.draw.DefaultDrawingView;
import org.jhotdraw.draw.Figure;
import org.jhotdraw.draw.TextHolderFigure;
import org.jhotdraw.draw.event.FigureListener;
import org.jhotdraw.draw.handle.Handle;
import org.jhotdraw.draw.handle.RotateHandle;
import org.jhotdraw.draw.tool.TextAreaCreationTool;
import org.jhotdraw.draw.tool.Tool;

import javax.imageio.ImageIO;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

/** 不依赖 JUnit 的 A 部分冒烟测试，直接 java 运行。 */
public final class CanvasSmokeTest {

    private CanvasSmokeTest() {
    }

    public static void main(String[] args) throws Exception {
        verifyEditBeforePageSwitch();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            try {
                run();
            } catch (Throwable t) {
                failure.set(t);
            }
        });
        if (failure.get() != null) {
            failure.get().printStackTrace();
            System.exit(1);
        }
        System.out.println("PASS: A 画布底座冒烟测试全部通过");
    }

    private static void run() throws Exception {
        File imageFile = File.createTempFile("tonghui-image-", ".png");
        BufferedImage image = new BufferedImage(120, 80, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(new Color(30, 120, 220));
        g.fillRect(0, 0, 120, 80);
        g.dispose();
        ImageIO.write(image, "png", imageFile);

        TeachingCanvas canvas = new TeachingCanvas();
        List<Operation> localOps = new CopyOnWriteArrayList<>();
        canvas.addListener(localOps::add);

        String rect = canvas.addRectangle(60, 60, 220, 120);
        String ellipse = canvas.addEllipse(320, 60, 180, 120);
        String line = canvas.addLine(60, 240, 420, 300);
        String text = canvas.addText("课堂便签", 520, 80);
        String imageId = canvas.addImageFigure(imageFile, 0);
        check(rect != null && ellipse != null && line != null && text != null && imageId != null,
                "所有图形都应返回 id");
        check(canvas.pageCount() == 1, "初始应只有 1 页");
        check(count(canvas) == 5, "当前页应有 5 个图形，实际 " + count(canvas));
        check(localOps.size() >= 5, "本地操作应产生 Operation，实际 " + localOps.size());
        Figure imageFigure = canvas.getDrawingView().getDrawing()
                .getFiguresFrontToBack().stream()
                .filter(f -> f instanceof org.jhotdraw.draw.ImageFigure)
                .findFirst()
                .orElseThrow(() -> new AssertionError("未找到图片图形"));
        Color imageStroke = imageFigure.get(AttributeKeys.STROKE_COLOR);
        check(imageStroke == null || imageStroke.getAlpha() == 0, "图片不应显示默认黑框");

        Figure textFigure = canvas.getDrawingView().getDrawing()
                .getFiguresFrontToBack().stream()
                .filter(f -> f instanceof TeachingText)
                .findFirst()
                .orElseThrow(() -> new AssertionError("未找到文本图形"));
        check(AttributeKeys.getFont(textFigure).canDisplayUpTo("中文测试") == -1,
                "文本应使用可显示中文的字体");

        Figure rectangle = findRectangle(canvas);
        List<Handle> handles = new ArrayList<>(rectangle.createHandles(0));
        check(handles.stream().anyMatch(h -> h instanceof RotateHandle),
                "矩形应有旋转手柄");
        check(handles.size() >= 9,
                "矩形应有八向缩放手柄和旋转手柄，实际 " + handles.size());
        for (Handle handle : handles) {
            if (handle instanceof FigureListener listener) {
                rectangle.removeFigureListener(listener);
            }
        }

        canvas.undo();
        check(count(canvas) == 4, "撤销后当前页应有 4 个图形，实际 " + count(canvas));
        canvas.redo();
        check(count(canvas) == 5, "重做后当前页应有 5 个图形，实际 " + count(canvas));

        canvas.selectAll();
        canvas.rotateSelection(15);
        check(count(canvas) == 5, "旋转不应改变图形数量");
        canvas.undo();
        check(count(canvas) == 5, "撤销旋转不应改变图形数量");
        canvas.redo();

        canvas.newPage();
        check(canvas.pageCount() == 2, "新建页后应有 2 页");
        check(canvas.currentPage() == 1, "新建页后应切到第 2 页");
        canvas.gotoPage(0);

        File presentation = File.createTempFile("tonghui-export-", ".pptx");
        canvas.save(presentation);
        check(presentation.length() > 0, "PPTX 导出应写入内容");
        TeachingCanvas loaded = canvas;
        File png = File.createTempFile("tonghui-export-", ".png");
        loaded.exportPng(png);
        check(png.length() > 0, "PNG 导出应写入内容");

        loaded.setEditable(false);
        check(!loaded.isEditable(), "setEditable(false) 后应为只读");
        check(!loaded.getDrawingView().isEnabled(), "只读时画布视图应禁用鼠标输入");
        loaded.selectAll();
        check(loaded.getDrawingView().getSelectionCount() == 0, "只读时不应允许全选");
        int beforeDelete = count(loaded);
        loaded.deleteSelection();
        check(count(loaded) == beforeDelete, "只读时删除应无副作用");
        try {
            loaded.addRectangle(0, 0, 10, 10);
            throw new AssertionError("只读状态下不应允许添加图形");
        } catch (IllegalStateException expected) {
            // 预期异常。
        }
        try {
            loaded.newPage();
            throw new AssertionError("只读状态下不应允许新建页");
        } catch (IllegalStateException expected) {
            // 预期异常。
        }
        try {
            loaded.rotateSelection(10);
            throw new AssertionError("只读状态下不应允许旋转");
        } catch (IllegalStateException expected) {
            // 预期异常。
        }
        loaded.undo();
        loaded.redo();
        loaded.setEditable(true);
        check(loaded.getDrawingView().isEnabled(), "恢复可编辑后画布视图应启用");

        verifyRotationSync();
        verifyLayerOrderSync();
        verifyTextEditing();
        verifyNetBridge();

        TeachingCanvas remote = new TeachingCanvas();
        remote.applyRemote(Operation.of("ADD", "remote-1",
                "{\"page\":0,\"shape\":\"ellipse\",\"x\":10,\"y\":10,\"w\":100,\"h\":50}", "S1"));
        check(count(remote) == 1, "远端 ADD 应添加 1 个图形");
        remote.applyRemote(Operation.of("UPDATE", "remote-1",
                "{\"page\":0,\"x\":20,\"y\":20,\"w\":120,\"h\":60}", "S1"));
        check(count(remote) == 1, "远端 UPDATE 不应重复添加图形");
        remote.applyRemote(Operation.of("DELETE", "remote-1", "{\"page\":0}", "S1"));
        check(count(remote) == 0, "远端 DELETE 应移除图形");
    }

    private static void verifyEditBeforePageSwitch() throws Exception {
        List<Operation> updates = new ArrayList<>();
        SwingUtilities.invokeAndWait(() -> {
            TeachingCanvas source = new TeachingCanvas();
            String id = source.addText("旧内容", 200, 160);
            source.newPage();
            source.gotoPage(0);

            List<String> events = new ArrayList<>();
            source.addListener(op -> {
                if ("UPDATE".equals(op.type())) {
                    updates.add(op);
                    events.add(op.type());
                }
            });
            source.addPropertyChangeListener("currentPage", event -> events.add("currentPage"));

            TeachingText text = (TeachingText) source.getDrawingView().getDrawing()
                    .getFiguresFrontToBack().get(0);
            text.setText("切页前修改");
            source.gotoPage(1);

            check(events.equals(List.of("UPDATE", "currentPage")),
                    "切页前必须先同步旧页编辑，实际事件顺序 " + events);
            Operation update = updates.get(0);
            check(id.equals(update.figureId()), "UPDATE 应指向已编辑的对象");
            var payload = OpJson.decode(update.json());
            check(OpJson.getInt(payload, "page", -1) == 0, "UPDATE 应指向旧页");
            check("切页前修改".equals(payload.get("text")), "UPDATE 应携带修改后的文字");
        });
        SwingUtilities.invokeAndWait(() ->
                check(updates.size() == 1, "延迟同步不应重复发送 UPDATE"));
    }

    private static void verifyRotationSync() {
        TeachingCanvas source = new TeachingCanvas();
        List<Operation> ops = new CopyOnWriteArrayList<>();
        source.addListener(ops::add);

        String id = source.addRectangle(100, 100, 200, 100);
        source.selectAll();
        source.rotateSelection(30);

        RotatableFigure local = (RotatableFigure) source.getDrawingView()
                .getDrawing().getFiguresFrontToBack().get(0);
        check(Math.abs(Math.toDegrees(local.getRotationRadians()) - 30) < 0.01,
                "本地矩形应旋转 30°，实际 " + Math.toDegrees(local.getRotationRadians()));

        Operation update = null;
        for (Operation op : ops) {
            if ("UPDATE".equals(op.type()) && id.equals(op.figureId())) {
                update = op;
            }
        }
        check(update != null, "旋转后应产生 UPDATE Operation");
        check(Math.abs(OpJson.getDouble(OpJson.decode(update.json()), "rot", 0) - 30) < 0.01,
                "Operation 应携带旋转角");

        TeachingCanvas target = new TeachingCanvas();
        for (Operation op : ops) {
            target.applyRemote(op);
        }
        RotatableFigure synced = (RotatableFigure) target.getDrawingView()
                .getDrawing().getFiguresFrontToBack().get(0);
        check(Math.abs(Math.toDegrees(synced.getRotationRadians()) - 30) < 0.01,
                "远端应同步到 30°，实际 " + Math.toDegrees(synced.getRotationRadians()));

        source.undo();
        check(Math.abs(Math.toDegrees(local.getRotationRadians())) < 0.01,
                "撤销旋转后应回到 0°");
        source.redo();
        check(Math.abs(Math.toDegrees(local.getRotationRadians()) - 30) < 0.01,
                "重做旋转后应回到 30°");
    }

    private static void verifyTextEditing() {
        TeachingCanvas canvas = new TeachingCanvas();
        canvas.addText("旧内容", 200, 160);
        DefaultDrawingView view = canvas.getDrawingView();
        TeachingText figure = (TeachingText) view.getDrawing().getFiguresFrontToBack().get(0);
        check(figure.get(AttributeKeys.STROKE_COLOR).getAlpha() == 0,
                "文本默认不显示文字框");
        view.clearSelection();
        view.addToSelection(figure);

        Tool tool = view.getEditor().getTool();
        check(tool instanceof TeachingSelectionTool, "默认选择工具应支持文本编辑");
        TeachingSelectionTool selection = (TeachingSelectionTool) tool;

        Point inside = view.drawingToView(new Point2D.Double(
                figure.getBounds().x + figure.getBounds().width / 2,
                figure.getBounds().y + figure.getBounds().height / 2));
        selection.mousePressed(mouseEvent(view, inside, MouseEvent.MOUSE_PRESSED));
        selection.mouseClicked(mouseEvent(view, inside, MouseEvent.MOUSE_CLICKED));

        JTextArea editor = findTextArea(view);
        check(editor != null, "单击已选中的文本应打开编辑框");
        check(editor.getBackground().getAlpha() == 255,
                "编辑框背景应不透明，避免底层文字透出形成重影");
        check("旧内容".equals(editor.getText()), "编辑框应带出原有文本");
        editor.setText("新内容");

        selection.mousePressed(mouseEvent(view, new Point(5, 5), MouseEvent.MOUSE_PRESSED));
        check("新内容".equals(figure.getText()), "编辑完成后应写回文本");
        check(findTextArea(view) == null, "编辑完成后应关闭编辑框");

        TextAreaCreationTool creation = (TextAreaCreationTool) canvas.textTool();
        check("".equals(((TextHolderFigure) creation.getPrototype()).getText()),
                "新建文本应从空内容开始，不带默认 Text");

        canvas.setTextBorderVisible(false);
        check(figure.get(AttributeKeys.STROKE_COLOR).getAlpha() == 0,
                "关闭文字框后文本描边应透明");
        canvas.setTextBorderVisible(true);
        check(figure.get(AttributeKeys.STROKE_COLOR).getAlpha() == 255,
                "重新打开文字框后文本描边应恢复");
    }

    private static MouseEvent mouseEvent(Component source, Point point, int id) {
        return new MouseEvent(source, id, System.currentTimeMillis(), 0,
                point.x, point.y, 1, false, MouseEvent.BUTTON1);
    }

    private static JTextArea findTextArea(Container container) {
        for (Component child : container.getComponents()) {
            if (child instanceof JTextArea area) {
                return area;
            }
            if (child instanceof Container nested) {
                JTextArea area = findTextArea(nested);
                if (area != null) {
                    return area;
                }
            }
        }
        return null;
    }

    private static void verifyLayerOrderSync() {
        TeachingCanvas source = new TeachingCanvas();
        List<Operation> ops = new CopyOnWriteArrayList<>();
        source.addListener(ops::add);

        source.addRectangle(40, 40, 160, 80);
        source.addEllipse(220, 40, 120, 80);
        source.addLine(40, 180, 360, 220);

        Figure rectangle = findRectangle(source);
        source.getDrawingView().clearSelection();
        source.getDrawingView().addToSelection(rectangle);
        source.bringSelectionToFront();

        check(source.getDrawingView().getDrawing().getFiguresFrontToBack().get(0) == rectangle,
                "置顶后矩形应位于最上层");
        Operation zOrder = ops.stream()
                .filter(op -> "Z_ORDER".equals(op.type()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("图层调整应产生 Z_ORDER Operation"));
        check(!OpJson.getString(OpJson.decode(zOrder.json()), "order", "").isBlank(),
                "Z_ORDER Operation 应携带完整图层顺序");

        source.sendSelectionToBack();
        check(source.getDrawingView().getDrawing().getFiguresFrontToBack()
                        .get(count(source) - 1) == rectangle,
                "置底后矩形应位于最下层");
        source.undo();
        check(source.getDrawingView().getDrawing().getFiguresFrontToBack().get(0) == rectangle,
                "撤销置底后矩形应回到最上层");
        source.redo();
        check(source.getDrawingView().getDrawing().getFiguresFrontToBack()
                        .get(count(source) - 1) == rectangle,
                "重做置底后矩形应回到最下层");

        TeachingCanvas target = new TeachingCanvas();
        for (Operation op : ops) {
            target.applyRemote(op);
        }
        check(target.getDrawingView().getDrawing().getFiguresFrontToBack()
                        .get(count(target) - 1) instanceof TeachingRectangle,
                "远端应同步为相同的图层顺序");
    }

    private static void verifyNetBridge() {
        MockNetService net = new MockNetService();
        TeachingCanvas canvas = new TeachingCanvas();
        CanvasNetBridge bridge = CanvasNetBridge.connect(canvas, net);

        canvas.addRectangle(10, 10, 50, 50);
        check(count(canvas) == 1, "本地操作经 Mock 回声后不应重复添加");

        net.simulateRemoteOperation(Operation.of("ADD", "bridge-remote",
                "{\"page\":0,\"shape\":\"ellipse\",\"x\":100,\"y\":100,\"w\":80,\"h\":40}", "S1"));
        check(count(canvas) == 2, "远端操作应经桥接器落到画布");

        bridge.close();
        net.simulateRemoteOperation(Operation.of("ADD", "bridge-closed",
                "{\"page\":0,\"shape\":\"rect\",\"x\":200,\"y\":200,\"w\":40,\"h\":40}", "S1"));
        check(count(canvas) == 2, "关闭桥接器后不应继续应用远端操作");
    }

    private static Figure findRectangle(TeachingCanvas canvas) {
        return canvas.getDrawingView().getDrawing().getFiguresFrontToBack().stream()
                .filter(f -> f instanceof TeachingRectangle)
                .findFirst()
                .orElseThrow(() -> new AssertionError("未找到矩形"));
    }

    private static int count(TeachingCanvas canvas) {
        return canvas.getDrawingView().getDrawing().getFiguresFrontToBack().size();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
