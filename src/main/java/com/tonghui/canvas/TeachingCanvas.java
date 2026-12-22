package com.tonghui.canvas;

import com.tonghui.contract.CanvasListener;
import com.tonghui.contract.CanvasService;
import com.tonghui.contract.Operation;
import org.jhotdraw.draw.AttributeKey;
import org.jhotdraw.draw.AttributeKeys;
import org.jhotdraw.draw.BezierFigure;
import org.jhotdraw.draw.DefaultDrawing;
import org.jhotdraw.draw.DefaultDrawingEditor;
import org.jhotdraw.draw.DefaultDrawingView;
import org.jhotdraw.draw.EllipseFigure;
import org.jhotdraw.draw.Figure;
import org.jhotdraw.draw.ImageFigure;
import org.jhotdraw.draw.ImageHolderFigure;
import org.jhotdraw.draw.LineFigure;
import org.jhotdraw.draw.RectangleFigure;
import org.jhotdraw.draw.TextAreaFigure;
import org.jhotdraw.draw.TextHolderFigure;
import org.jhotdraw.draw.event.FigureAdapter;
import org.jhotdraw.draw.event.FigureEvent;
import org.jhotdraw.draw.event.ToolAdapter;
import org.jhotdraw.draw.event.ToolEvent;
import java.awt.RenderingHints;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import org.jhotdraw.draw.tool.CreationTool;
import org.jhotdraw.draw.tool.ImageTool;
import org.jhotdraw.draw.tool.Tool;
import org.jhotdraw.geom.BezierPath;
import org.jhotdraw.undo.UndoRedoManager;

import javax.imageio.ImageIO;
import javax.swing.AbstractAction;
import javax.swing.ActionMap;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JColorChooser;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.DefaultListModel;
import javax.swing.InputMap;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JToggleButton;
import javax.swing.JToolBar;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.undo.AbstractUndoableEdit;
import javax.swing.undo.CannotRedoException;
import javax.swing.undo.CannotUndoException;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.event.MouseWheelListener;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A 部分画布底座：JHotDraw 视图 + 课堂画布服务。
 *
 * <p>本类同时是 Swing 组件和 {@link CanvasService} 实现，C 可以直接把它放进窗口，
 * B 可以通过 {@link #addListener(CanvasListener)} 接收本地操作。</p>
 */
public final class TeachingCanvas extends JPanel implements CanvasService {

    public static final double PAGE_WIDTH = 1280.0;
    public static final double PAGE_HEIGHT = 720.0;

    private static final String LOCAL_AUTHOR = "local";
    private static final double EPS = 0.01;
    private static final String[] CJK_FONT_FAMILIES = {
            "Microsoft YaHei UI", "Microsoft YaHei", "Noto Sans SC",
            "Source Han Sans SC", "SimHei", "Dialog"
    };
    private static final Font CJK_FONT = chooseCjkFont();
    private static final Color TRANSPARENT_STROKE = new Color(0, 0, 0, 0);

    private final DefaultDrawingEditor editor = new DefaultDrawingEditor();
    private final DefaultDrawingView view = new TeachingDrawingView();
    private final UndoRedoManager undoManager = new UndoRedoManager();
    private final List<DefaultDrawing> pages = new ArrayList<>();
    private final Map<String, Figure> figuresById = new HashMap<>();
    private final Map<Figure, String> idsByFigure = new IdentityHashMap<>();
    private final Map<String, Integer> pageByFigureId = new HashMap<>();
    private final Map<String, FigureState> states = new HashMap<>();
    private final List<CanvasListener> listeners = new CopyOnWriteArrayList<>();
    private final List<JComponent> editControls = new ArrayList<>();
    private final DefaultListModel<String> layerModel = new DefaultListModel<>();
    private final List<PageLayers> layers = new ArrayList<>();
    private final JLabel pageLabel = new JLabel();

    private final FigureAdapter figureWatcher = new FigureAdapter() {
        @Override
        public void figureChanged(FigureEvent e) {
            scheduleSync();
        }

        @Override
        public void attributeChanged(FigureEvent e) {
            scheduleSync();
        }
    };

    private Tool selectionTool;
    private Tool currentTool;
    private JCheckBox editableBox;
    private JList<String> layerList;
    private JScrollPane scrollPane;
    private int currentPageIndex;
    private boolean editable = true;
    private boolean fittingCanvas;
    private boolean refreshingLayers;
    private boolean suppressOps;
    private boolean syncScheduled;
    private boolean manualZoom;
    private boolean textBorderVisible = false;
    private File currentFile;
    private JToggleButton textBorderToggle;

    public TeachingCanvas() {
        super(new BorderLayout());

        view.setDrawingDoubleBuffered(false);
        view.setHandleDetailLevel(0);
        view.setBackground(Color.WHITE);
        editor.add(view);
        editor.setActiveView(view);
        installKeyBindings();
        selectionTool = new TeachingSelectionTool();
        currentTool = selectionTool;
        editor.setTool(selectionTool);

        editor.setDefaultAttribute(AttributeKeys.STROKE_COLOR, Color.BLACK);
        editor.setDefaultAttribute(AttributeKeys.STROKE_WIDTH, 2.0);
        editor.setDefaultAttribute(AttributeKeys.FILL_COLOR, new Color(255, 255, 255, 0));
        editor.setDefaultAttribute(AttributeKeys.TEXT_COLOR, Color.BLACK);
        editor.setDefaultAttribute(AttributeKeys.FONT_FACE, CJK_FONT);
        editor.setDefaultAttribute(AttributeKeys.FONT_SIZE, 18.0);

        add(buildToolBar(), BorderLayout.NORTH);
        scrollPane = new JScrollPane(view);
        scrollPane.setBorder(null);
        scrollPane.setBackground(Color.WHITE);
        scrollPane.getViewport().setBackground(Color.WHITE);
        scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        scrollPane.setPreferredSize(new Dimension(1000, 640));
        installWheelZoom();
        scrollPane.getViewport().addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                fitCanvasToView();
            }
        });
        add(scrollPane, BorderLayout.CENTER);
        add(buildLayerPanel(), BorderLayout.EAST);

        JPanel status = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        status.add(pageLabel);
        status.add(new JLabel("鼠标滚轮缩放 · 文本：双击编辑，或选中后再单击一次"));
        add(status, BorderLayout.SOUTH);

        createPage();
        showPage(0);
        syncFromDrawing(true);
        SwingUtilities.invokeLater(this::fitCanvasToView);
    }

    @Override
    public void addNotify() {
        super.addNotify();
        SwingUtilities.invokeLater(this::ensureCanvasVisible);
    }

    // ------------------------------------------------------------------
    // CanvasService
    // ------------------------------------------------------------------

    @Override
    public void setEditable(boolean editable) {
        this.editable = editable;
        view.setEnabled(editable);
        view.setFocusable(editable);
        view.setCursor(java.awt.Cursor.getDefaultCursor());
        if (!editable) {
            view.clearSelection();
            editor.setTool(selectionTool);
        } else {
            editor.setTool(currentTool == null ? selectionTool : currentTool);
        }
        for (JComponent c : editControls) {
            c.setEnabled(editable);
        }
        if (editableBox != null && editableBox.isSelected() != editable) {
            editableBox.setSelected(editable);
        }
        refreshPageLabel();
        view.repaint();
    }

    public boolean isEditable() {
        return editable;
    }

    @Override
    public String addImageFigure(File image, int page) {
        requireEditable();
        if (image == null || !image.isFile()) {
            throw new IllegalArgumentException("图片文件不存在: " + image);
        }
        try {
            TeachingImage figure = new TeachingImage();
            figure.loadImage(image);
            BufferedImage buffered = figure.getBufferedImage();
            if (buffered != null && buffered.getWidth() > 0 && buffered.getHeight() > 0) {
                double maxW = PAGE_WIDTH - 100;
                double maxH = PAGE_HEIGHT - 100;
                double scale = Math.min(1.0, Math.min(maxW / buffered.getWidth(), maxH / buffered.getHeight()));
                double w = buffered.getWidth() * scale;
                double h = buffered.getHeight() * scale;
                double x = (PAGE_WIDTH - w) / 2.0;
                double y = (PAGE_HEIGHT - h) / 2.0;
                figure.setBounds(new Point2D.Double(x, y), new Point2D.Double(x + w, y + h));
            }
            return addFigure(figure, page);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void newPage() {
        requireEditable();
        createPage();
        showPage(pages.size() - 1);
    }

    public String addQuestionImage(File file) throws IOException {
        requireEditable();
        TeachingImage image = new TeachingImage();
        image.loadImage(file);
        BufferedImage data = image.getBufferedImage();
        if (data == null) throw new IOException("无法读取题目图片");
        double scale = Math.min(1100.0 / data.getWidth(), 620.0 / data.getHeight());
        double w = data.getWidth() * scale, h = data.getHeight() * scale;
        double x = (PAGE_WIDTH - w) / 2, y = (PAGE_HEIGHT - h) / 2;
        image.setBounds(new Point2D.Double(x, y), new Point2D.Double(x + w, y + h));
        pinQuestion(image);
        String id = addFigure(image, currentPageIndex);
        view.clearSelection();
        return id;
    }

    public void appendSlides(List<byte[]> slides) {
        requireEditable();
        if (slides == null || slides.isEmpty()) return;
        int last = pages.size() - 1;
        boolean reuseBlank = last >= 0 && pages.get(last).getChildCount() == 0;
        int first = reuseBlank ? last : pages.size();
        for (int index = 0; index < slides.size(); index++) {
            byte[] bytes = slides.get(index);
            TeachingImage image = new TeachingImage();
            image.setImageData(bytes);
            BufferedImage data = image.getBufferedImage();
            double scale = Math.min(PAGE_WIDTH / data.getWidth(), PAGE_HEIGHT / data.getHeight());
            double dx = (PAGE_WIDTH - data.getWidth() * scale) / 2;
            double dy = (PAGE_HEIGHT - data.getHeight() * scale) / 2;
            image.setBounds(new Point2D.Double(dx, dy), new Point2D.Double(PAGE_WIDTH - dx, PAGE_HEIGHT - dy));
            pinQuestion(image);
            int page;
            if (index == 0 && reuseBlank) {
                page = last;
            } else {
                createPage();
                page = pages.size() - 1;
            }
            addFigure(image, page);
        }
        gotoPage(first);
    }

    public void followPage(int page) {
        if (page < 0) return;
        ensurePage(page);
        if (currentPageIndex != page) gotoPage(page);
        else refreshPageLabel();
    }

    private static void pinQuestion(TeachingImage image) {
        image.setSelectable(false);
        image.setRemovable(false);
        image.setTransformable(false);
    }

    public String putAnswer(int page, String previous, int slot, String text) {
        requireEditable();
        if (previous != null && figuresById.get(previous) instanceof TeachingText note) {
            withSuppress(() -> {
                note.willChange();
                note.setText(text);
                note.changed();
            });
            states.put(previous, FigureState.of(note));
            emit("UPDATE", previous, stateJson(note, page, false));
            view.repaint();
            return previous;
        }
        TeachingText note = new TeachingText(text);
        double y = 18 + slot * 114;
        note.setBounds(new Point2D.Double(844, y), new Point2D.Double(1260, y + 104));
        String id = addFigure(note, page);
        view.clearSelection();
        return id;
    }

    @Override
    public void gotoPage(int page) {
        if (pages.isEmpty()) {
            createPage();
        }
        if (page < 0 || page >= pages.size()) {
            throw new IndexOutOfBoundsException("页码超出范围: " + page + ", 总页数=" + pages.size());
        }
        showPage(page);
    }

    @Override
    public int pageCount() {
        return pages.size();
    }

    @Override
    public void applyRemote(Operation op) {
        if (op == null) {
            return;
        }
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> applyRemote(op));
            return;
        }

        Map<String, String> payload;
        try {
            payload = OpJson.decode(op.json());
        } catch (RuntimeException e) {
            return;
        }

        String type = op.type() == null ? "" : op.type().trim().toUpperCase(Locale.ROOT);
        int page = OpJson.getInt(payload, "page", currentPageIndex);
        String id = op.figureId();
        if (id == null || id.isBlank()) {
            id = OpJson.getString(payload, "id", null);
        }

        switch (type) {
            case "ADD", "UPDATE" -> applyUpsert(id, page, payload);
            case "DELETE", "REMOVE" -> applyDelete(id);
            case "CLEAR" -> applyClear(page);
            case "Z_ORDER" -> applyRemoteOrder(page, payload.get("order"));
            case "LAYERS" -> receiveLayers(page, payload.get("layers"));
            default -> {
                // 未知类型由 C/B 决定是否处理，画布不吞掉其他事件。
            }
        }
    }

    @Override
    public void save(File f) {
        if (f == null) {
            throw new IllegalArgumentException("导出文件不能为空");
        }
        ExportFormat format = ExportFormat.from(f);
        if (format == ExportFormat.PNG) {
            exportPng(f);
            currentFile = f;
            return;
        }
        try {
            List<BufferedImage> renderedPages = new ArrayList<>(pages.size());
            for (DefaultDrawing page : pages) {
                renderedPages.add(renderPage(page));
            }
            switch (format) {
                case PPTX -> writeComplete(f, tmp -> PptxExporter.write(tmp, renderedPages));
                case PDF -> writeComplete(f, tmp -> PdfExporter.write(tmp, renderedPages));
                case DOCX -> writeComplete(f, tmp -> DocxExporter.write(tmp, renderedPages));
                default -> throw new IllegalArgumentException("不支持的导出格式");
            }
            currentFile = f;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void exportPng(File f) {
        if (f == null) {
            throw new IllegalArgumentException("导出文件不能为空");
        }
        try {
            BufferedImage page = renderPage(currentDrawing());
            writeComplete(f, tmp -> {
                if (!ImageIO.write(page, "png", tmp)) throw new IOException("PNG 编码失败");
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static BufferedImage renderPage(DefaultDrawing drawing) {
        BufferedImage page = new BufferedImage(
                (int) PAGE_WIDTH, (int) PAGE_HEIGHT, BufferedImage.TYPE_INT_RGB);
        var g = page.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, page.getWidth(), page.getHeight());
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setClip(0, 0, page.getWidth(), page.getHeight());
            drawing.draw(g);
        } finally {
            g.dispose();
        }
        return page;
    }

    @FunctionalInterface
    interface FileWriter {
        void write(File temporary) throws IOException;
    }

    static void writeComplete(File target, FileWriter writer) throws IOException {
        var path = target.toPath().toAbsolutePath();
        Files.createDirectories(path.getParent());
        var tmp = Files.createTempFile(path.getParent(), ".tonghui-", ".tmp");
        try {
            writer.write(tmp.toFile());
            Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    @Override
    public void addListener(CanvasListener l) {
        if (l != null) {
            listeners.add(l);
        }
    }

    public void removeListener(CanvasListener l) {
        listeners.remove(l);
    }

    // ------------------------------------------------------------------
    // A 的扩展 API（C 可直接调用）
    // ------------------------------------------------------------------

    public String addRectangle(double x, double y, double w, double h) {
        requireEditable();
        return addFigure(new TeachingRectangle(x, y, w, h), currentPageIndex);
    }

    public String addEllipse(double x, double y, double w, double h) {
        requireEditable();
        return addFigure(new TeachingEllipse(x, y, w, h), currentPageIndex);
    }

    public String addLine(double x1, double y1, double x2, double y2) {
        requireEditable();
        TeachingLine line = new TeachingLine();
        line.setStartPoint(new Point2D.Double(x1, y1));
        line.setEndPoint(new Point2D.Double(x2, y2));
        return addFigure(line, currentPageIndex);
    }

    public String addText(String text, double x, double y) {
        requireEditable();
        TeachingText figure = new TeachingText(text == null ? "" : text);
        figure.setBounds(new Point2D.Double(x, y), new Point2D.Double(x + 260, y + 90));
        return addFigure(figure, currentPageIndex);
    }

    public void bringSelectionToFront() {
        reorderSelection(LayerMove.FRONT);
    }

    public void bringSelectionForward() {
        reorderSelection(LayerMove.UP);
    }

    public void sendSelectionBackward() {
        reorderSelection(LayerMove.DOWN);
    }

    public void sendSelectionToBack() {
        reorderSelection(LayerMove.BACK);
    }

    public void deleteSelection() {
        if (!editable) {
            return;
        }
        List<Figure> selected = new ArrayList<>(view.getSelectedFigures());
        if (selected.isEmpty()) {
            return;
        }
        DefaultDrawing drawing = currentDrawing();
        withSuppress(() -> removeWithUndo(drawing, selected));
        view.clearSelection();
        syncFromDrawing(false);
    }

    public void selectAll() {
        if (!editable) {
            return;
        }
        view.selectAll();
    }

    /** 控制文字框是否显示；有选中文本时作用于选中项，否则作用于当前页全部文本。 */
    public void setTextBorderVisible(boolean visible) {
        requireEditable();
        textBorderVisible = visible;
        if (textBorderToggle != null && textBorderToggle.isSelected() != visible) {
            textBorderToggle.setSelected(visible);
        }

        List<Figure> targets = new ArrayList<>();
        for (Figure figure : view.getSelectedFigures()) {
            if (figure instanceof TextHolderFigure) {
                targets.add(figure);
            }
        }
        if (targets.isEmpty()) {
            for (Figure figure : currentDrawing().getFiguresFrontToBack()) {
                if (figure instanceof TeachingText) {
                    targets.add(figure);
                }
            }
        }
        for (Figure figure : targets) {
            figure.set(AttributeKeys.STROKE_COLOR,
                    visible ? Color.BLACK : TRANSPARENT_STROKE);
        }
        if (!targets.isEmpty()) {
            syncFromDrawing(false);
            view.repaint();
        }
    }

    public void undo() {
        if (!editable) {
            return;
        }
        String beforeOrder = orderCsv(currentDrawing().getFiguresFrontToBack());
        try {
            undoManager.undo();
        } catch (CannotUndoException e) {
            return;
        }
        syncFromDrawing(false);
        refreshLayerList();
        emitOrderIfChanged(beforeOrder);
    }

    public void redo() {
        if (!editable) {
            return;
        }
        String beforeOrder = orderCsv(currentDrawing().getFiguresFrontToBack());
        try {
            undoManager.redo();
        } catch (CannotRedoException e) {
            return;
        }
        syncFromDrawing(false);
        refreshLayerList();
        emitOrderIfChanged(beforeOrder);
    }

    public boolean canUndo() {
        return undoManager.canUndo();
    }

    public boolean canRedo() {
        return undoManager.canRedo();
    }

    public int currentPage() {
        return currentPageIndex;
    }

    public File getCurrentFile() {
        return currentFile;
    }

    public DefaultDrawingView getDrawingView() {
        return view;
    }

    public void rotateSelection(double degrees) {
        requireEditable();
        List<Figure> figures = new ArrayList<>(view.getSelectedFigures());
        if (figures.isEmpty()) {
            return;
        }
        DefaultDrawing drawing = currentDrawing();
        Object[] restore = new Object[figures.size()];
        AffineTransform[] transforms = new AffineTransform[figures.size()];
        for (int i = 0; i < figures.size(); i++) {
            Figure figure = figures.get(i);
            restore[i] = figure.getTransformRestoreData();
            Rectangle2D.Double bounds = figure.getBounds();
            transforms[i] = AffineTransform.getRotateInstance(
                    Math.toRadians(degrees), bounds.getCenterX(), bounds.getCenterY());
        }
        applyTransforms(figures, transforms);
        drawing.fireUndoableEditHappened(new AbstractUndoableEdit() {
            @Override
            public void undo() {
                super.undo();
                for (int i = 0; i < figures.size(); i++) {
                    figures.get(i).restoreTransformTo(restore[i]);
                    figures.get(i).changed();
                }
            }

            @Override
            public void redo() {
                super.redo();
                applyTransforms(figures, transforms);
            }

            @Override
            public String getPresentationName() {
                return "旋转";
            }
        });
        syncFromDrawing(false);
    }

    private void reorderSelection(LayerMove move) {
        requireEditable();
        DefaultDrawing drawing = currentDrawing();
        List<Figure> current = new ArrayList<>(drawing.getFiguresFrontToBack());
        Set<Figure> selected = new HashSet<>(view.getSelectedFigures());
        if (selected.isEmpty()) {
            return;
        }
        List<Figure> chosen = new ArrayList<>();
        for (Figure figure : current) {
            if (selected.contains(figure)) {
                chosen.add(figure);
            }
        }
        if (chosen.isEmpty()) {
            return;
        }

        List<Figure> next = new ArrayList<>(current);
        switch (move) {
            case FRONT -> {
                next.removeAll(chosen);
                next.addAll(0, chosen);
            }
            case BACK -> {
                next.removeAll(chosen);
                next.addAll(chosen);
            }
            case UP -> {
                for (int i = 1; i < next.size(); i++) {
                    if (selected.contains(next.get(i))
                            && !selected.contains(next.get(i - 1))) {
                        Collections.swap(next, i, i - 1);
                    }
                }
            }
            case DOWN -> {
                for (int i = next.size() - 2; i >= 0; i--) {
                    if (selected.contains(next.get(i))
                            && !selected.contains(next.get(i + 1))) {
                        Collections.swap(next, i, i + 1);
                    }
                }
            }
        }
        layers.get(currentPageIndex).sort(next);
        if (current.equals(next)) {
            return;
        }

        String before = orderCsv(current);
        String after = orderCsv(next);
        withSuppress(() -> {
            applyFigureOrder(drawing, next);
            drawing.fireUndoableEditHappened(new AbstractUndoableEdit() {
                @Override
                public void undo() {
                    super.undo();
                    withSuppress(() -> applyFigureOrder(drawing, current));
                    refreshLayerList();
                    view.repaint();
                }

                @Override
                public void redo() {
                    super.redo();
                    withSuppress(() -> applyFigureOrder(drawing, next));
                    refreshLayerList();
                    view.repaint();
                }

                @Override
                public String getPresentationName() {
                    return "调整图层";
                }
            });
        });
        emit("Z_ORDER", null, Map.of("page", currentPageIndex, "order", after));
        refreshLayerList();
        view.repaint();
    }

    private void applyFigureOrder(DefaultDrawing drawing, List<Figure> frontToBack) {
        List<Figure> current = new ArrayList<>(drawing.getFiguresFrontToBack());
        if (current.isEmpty()) {
            return;
        }
        List<Figure> ordered = new ArrayList<>(frontToBack);
        ordered.retainAll(current);
        for (Figure figure : current) {
            if (!ordered.contains(figure)) {
                ordered.add(figure);
            }
        }
        layers.get(pages.indexOf(drawing)).sort(ordered);
        if (ordered.equals(current)) return;
        for (Figure figure : current) {
            drawing.basicRemove(figure);
        }
        for (int i = ordered.size() - 1; i >= 0; i--) {
            drawing.basicAdd(drawing.getChildCount(), ordered.get(i));
        }
        drawing.fireAreaInvalidated();
    }

    private String orderCsv(List<Figure> frontToBack) {
        StringBuilder order = new StringBuilder();
        for (Figure figure : frontToBack) {
            String id = idsByFigure.get(figure);
            if (id == null || id.isBlank()) {
                continue;
            }
            if (order.length() > 0) {
                order.append(',');
            }
            order.append(id);
        }
        return order.toString();
    }

    private void applyRemoteOrder(int page, String orderCsv) {
        if (page < 0 || page >= pages.size() || orderCsv == null || orderCsv.isBlank()) {
            return;
        }
        DefaultDrawing drawing = pages.get(page);
        Map<String, Figure> byId = new LinkedHashMap<>();
        for (Figure figure : drawing.getFiguresFrontToBack()) {
            String id = idsByFigure.get(figure);
            if (id != null) {
                byId.put(id, figure);
            }
        }
        List<Figure> ordered = new ArrayList<>();
        for (String id : orderCsv.split(",")) {
            Figure figure = byId.remove(id.trim());
            if (figure != null) {
                ordered.add(figure);
            }
        }
        ordered.addAll(byId.values());
        withSuppress(() -> applyFigureOrder(drawing, ordered));
        if (page == currentPageIndex) {
            refreshLayerList();
            view.repaint();
        }
    }

    private void emitOrderIfChanged(String before) {
        String after = orderCsv(currentDrawing().getFiguresFrontToBack());
        if (!before.equals(after)) {
            emit("Z_ORDER", null, Map.of("page", currentPageIndex, "order", after));
        }
    }

    // ------------------------------------------------------------------
    // 页面与工具
    // ------------------------------------------------------------------

    private JPanel buildLayerPanel() {
        JPanel panel = new JPanel(new BorderLayout(4, 4));
        panel.setBorder(BorderFactory.createTitledBorder("图层（上 → 下）"));

        layerList = new JList<>(layerModel);
        layerList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        layerList.setFixedCellHeight(32);
        layerList.setVisibleRowCount(20);
        layerList.addListSelectionListener(e -> {
            if (e.getValueIsAdjusting() || refreshingLayers) {
                return;
            }
            int index = layerList.getSelectedIndex();
            if (index >= 0) {
                layers.get(currentPageIndex).active = layers.get(currentPageIndex).order.get(index);
                view.clearSelection();
            }
        });
        editControls.add(layerList);

        JScrollPane layerScroll = new JScrollPane(layerList);
        layerScroll.setPreferredSize(new Dimension(190, 300));
        panel.add(layerScroll, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new GridLayout(0, 1, 4, 4));
        buttons.add(editButton("＋ 新建图层", this::newLayer));
        JPanel moves = new JPanel(new GridLayout(1, 2, 4, 0));
        moves.add(editButton("↑ 上移", () -> moveLayer(-1)));
        moves.add(editButton("↓ 下移", () -> moveLayer(1)));
        buttons.add(moves);
        panel.add(buttons, BorderLayout.SOUTH);
        return panel;
    }

    private JToolBar buildToolBar() {
        JToolBar bar = new JToolBar();
        bar.setFloatable(false);
        bar.add(toolButton("选择", () -> setTool(new TeachingSelectionTool())));
        bar.add(toolButton("画笔", () -> setTool(strokeTool())));
        bar.add(toolButton("矩形", () -> setTool(creationTool(new TeachingRectangle()))));
        bar.add(toolButton("椭圆", () -> setTool(creationTool(new TeachingEllipse()))));
        bar.add(toolButton("直线", () -> setTool(creationTool(new TeachingLine()))));
        bar.add(toolButton("文本", () -> setTool(textTool())));
        textBorderToggle = new JToggleButton("文字框", false);
        textBorderToggle.setToolTipText("取消选中后只显示文字，不显示文字框");
        textBorderToggle.addActionListener(
                e -> setTextBorderVisible(textBorderToggle.isSelected()));
        editControls.add(textBorderToggle);
        bar.add(textBorderToggle);
        bar.add(toolButton("图片", () -> setTool(imageTool())));
        bar.addSeparator();
        bar.add(editButton("删除", this::deleteSelection));
        bar.add(editButton("撤销", this::undo));
        bar.add(editButton("重做", this::redo));
        bar.add(editButton("旋转15°", () -> rotateSelection(15)));
        bar.addSeparator();
        bar.add(editButton("描边色", () -> chooseColor(true)));
        bar.add(editButton("填充色", () -> chooseColor(false)));
        bar.add(new JLabel("线宽 "));
        JSpinner widthSpinner = new JSpinner(new SpinnerNumberModel(2.0, 0.5, 30.0, 0.5));
        widthSpinner.setMaximumSize(new Dimension(70, 28));
        widthSpinner.addChangeListener(e ->
                applyStrokeWidth(((Number) widthSpinner.getValue()).doubleValue()));
        editControls.add(widthSpinner);
        bar.add(widthSpinner);
        bar.addSeparator();
        bar.add(button("上一页", this::previousPage));
        bar.add(button("下一页", this::nextPage));
        bar.add(editButton("新建页", this::newPage));
        bar.addSeparator();
        bar.add(button("保存", this::saveProject));
        bar.add(button("导出PNG", this::exportPngDialog));
        bar.addSeparator();
        editableBox = new JCheckBox("可编辑", true);
        editableBox.addActionListener(e -> setEditable(editableBox.isSelected()));
        bar.add(editableBox);
        return bar;
    }

    private void installKeyBindings() {
        view.setFocusable(true);
        view.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                view.requestFocusInWindow();
            }
        });
        InputMap input = view.getInputMap(JComponent.WHEN_FOCUSED);
        ActionMap actions = view.getActionMap();
        bind(input, actions, KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0),
                "tonghui.delete", this::deleteSelection);
        bind(input, actions, KeyStroke.getKeyStroke(KeyEvent.VK_BACK_SPACE, 0),
                "tonghui.delete2", this::deleteSelection);
        bind(input, actions, KeyStroke.getKeyStroke(KeyEvent.VK_Z, KeyEvent.CTRL_DOWN_MASK),
                "tonghui.undo", this::undo);
        bind(input, actions, KeyStroke.getKeyStroke(KeyEvent.VK_Y, KeyEvent.CTRL_DOWN_MASK),
                "tonghui.redo", this::redo);
        bind(input, actions, KeyStroke.getKeyStroke(KeyEvent.VK_Z,
                        KeyEvent.CTRL_DOWN_MASK | KeyEvent.SHIFT_DOWN_MASK),
                "tonghui.redo2", this::redo);
        bind(input, actions, KeyStroke.getKeyStroke(KeyEvent.VK_A, KeyEvent.CTRL_DOWN_MASK),
                "tonghui.selectAll", this::selectAll);
        bind(input, actions, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                "tonghui.selectTool", () -> setTool(new TeachingSelectionTool()));
    }

    private void bind(InputMap input, ActionMap actions, KeyStroke key,
                      String name, Runnable action) {
        input.put(key, name);
        actions.put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    private JButton toolButton(String text, Runnable action) {
        JButton button = new JButton(text);
        button.addActionListener(e -> action.run());
        editControls.add(button);
        return button;
    }

    private JButton editButton(String text, Runnable action) {
        JButton button = new JButton(text);
        button.addActionListener(e -> action.run());
        editControls.add(button);
        return button;
    }

    private JButton button(String text, Runnable action) {
        JButton button = new JButton(text);
        button.addActionListener(e -> action.run());
        return button;
    }

    private Tool creationTool(Figure prototype) {
        CreationTool tool = new CreationTool(prototype);
        tool.setToolDoneAfterCreation(true);
        return tool;
    }

    private Tool strokeTool() {
        TeachingStrokeTool tool = new TeachingStrokeTool(new TeachingStroke());
        tool.setToolDoneAfterCreation(true);
        return tool;
    }

    Tool textTool() {
        TeachingTextCreationTool tool = new TeachingTextCreationTool(
                new TeachingText(""),
                textBorderVisible ? Map.of()
                        : Map.of(AttributeKeys.STROKE_COLOR, TRANSPARENT_STROKE));
        tool.setToolDoneAfterCreation(true);
        tool.addToolListener(new ToolAdapter() {
            @Override
            public void toolDone(ToolEvent event) {
                discardEmptyTextSelection();
                setTool(new TeachingSelectionTool());
            }
        });
        return tool;
    }

    private void discardEmptyTextSelection() {
        List<Figure> empty = new ArrayList<>();
        for (Figure figure : view.getSelectedFigures()) {
            if (figure instanceof TeachingText text
                    && (text.getText() == null || text.getText().isBlank())) {
                empty.add(figure);
            }
        }
        if (empty.isEmpty()) {
            return;
        }
        withSuppress(() -> removeWithUndo(currentDrawing(), empty));
        view.clearSelection();
        syncFromDrawing(false);
    }

    private Tool imageTool() {
        ImageTool tool = new ImageTool(new TeachingImage(),
                Map.of(AttributeKeys.STROKE_COLOR, TRANSPARENT_STROKE));
        tool.setToolDoneAfterCreation(true);
        return tool;
    }

    private void setTool(Tool tool) {
        if (!editable) {
            return;
        }
        currentTool = tool;
        editor.setTool(tool);
        view.requestFocusInWindow();
    }

    private void chooseColor(boolean stroke) {
        requireEditable();
        AttributeKey<Color> key = stroke ? AttributeKeys.STROKE_COLOR : AttributeKeys.FILL_COLOR;
        Color initial = stroke
                ? editor.getDefaultAttribute(AttributeKeys.STROKE_COLOR)
                : editor.getDefaultAttribute(AttributeKeys.FILL_COLOR);
        Color color = JColorChooser.showDialog(this, stroke ? "描边颜色" : "填充颜色", initial);
        if (color == null) {
            return;
        }
        if (stroke) {
            editor.setDefaultAttribute(AttributeKeys.STROKE_COLOR, color);
        } else {
            editor.setDefaultAttribute(AttributeKeys.FILL_COLOR, color);
        }
        for (Figure figure : view.getSelectedFigures()) {
            figure.set(key, color);
        }
        syncFromDrawing(false);
    }

    private void applyStrokeWidth(double width) {
        requireEditable();
        editor.setDefaultAttribute(AttributeKeys.STROKE_WIDTH, width);
        for (Figure figure : view.getSelectedFigures()) {
            figure.set(AttributeKeys.STROKE_WIDTH, width);
        }
        syncFromDrawing(false);
    }

    private void previousPage() {
        if (currentPageIndex > 0) {
            showPage(currentPageIndex - 1);
        }
    }

    private void nextPage() {
        if (currentPageIndex + 1 < pages.size()) {
            showPage(currentPageIndex + 1);
        }
    }

    private DefaultDrawing createPage() {
        DefaultDrawing drawing = new DefaultDrawing();
        AttributeKeys.CANVAS_WIDTH.set(drawing, PAGE_WIDTH);
        AttributeKeys.CANVAS_HEIGHT.set(drawing, PAGE_HEIGHT);
        AttributeKeys.CANVAS_FILL_COLOR.set(drawing, Color.WHITE);
        int index = pages.size();
        pages.add(drawing);
        layers.add(new PageLayers());
        drawing.addUndoableEditListener(e -> onPageEdited(index));
        return drawing;
    }

    private DefaultDrawing ensurePage(int page) {
        if (page < 0) {
            throw new IndexOutOfBoundsException("页码不能为负数: " + page);
        }
        while (pages.size() <= page) {
            createPage();
        }
        return pages.get(page);
    }

    private void showPage(int page) {
        if (pages.isEmpty()) {
            createPage();
        }
        DefaultDrawing previousDrawing = pages.get(currentPageIndex);
        // Flush edits while the outgoing page is still current. A project load
        // replaces the page list before calling this method.
        if (syncScheduled && !suppressOps && view.getDrawing() == previousDrawing) {
            syncFromDrawing(false);
        }
        previousDrawing.removeUndoableEditListener(undoManager);
        int oldPage = currentPageIndex;
        currentPageIndex = Math.max(0, Math.min(page, pages.size() - 1));
        DefaultDrawing drawing = pages.get(currentPageIndex);
        view.setDrawing(drawing);
        drawing.addUndoableEditListener(undoManager);
        undoManager.discardAllEdits();
        view.clearSelection();
        view.setEnabled(editable);
        syncFromDrawing(true);
        refreshPageLabel();
        firePropertyChange("currentPage", oldPage, currentPageIndex);
        view.repaint();
    }

    private void refreshPageLabel() {
        pageLabel.setText("第 " + (currentPageIndex + 1) + " / " + pages.size()
                + " 页 · " + Math.round(view.getScaleFactor() * 100) + "%"
                + (editable ? "" : "  [只读]"));
    }

    private DefaultDrawing currentDrawing() {
        if (pages.isEmpty()) {
            createPage();
        }
        return pages.get(currentPageIndex);
    }

    private void requireEditable() {
        if (!editable) {
            throw new IllegalStateException("画布当前为只读");
        }
    }

    // ------------------------------------------------------------------
    // 图形注册与本地 Operation
    // ------------------------------------------------------------------

    private String addFigure(Figure figure, int page) {
        DefaultDrawing drawing = ensurePage(page);
        String id = UUID.randomUUID().toString();
        editor.applyDefaultAttributesTo(figure);
        if (figure instanceof TeachingImage
                || (figure instanceof TeachingText && !textBorderVisible)) {
            figure.set(AttributeKeys.STROKE_COLOR, TRANSPARENT_STROKE);
        }
        applyCjkFont(figure);
        withSuppress(() -> addWithUndo(drawing, figure));
        registerFigure(id, figure, page);
        arrangeLayers(page);
        states.put(id, FigureState.of(figure));
        if (page == currentPageIndex && figure.isSelectable()) {
            view.clearSelection();
            view.addToSelection(figure);
        }
        emit("ADD", id, stateJson(figure, page, true));
        if (page == currentPageIndex) {
            refreshLayerList();
        }
        view.repaint();
        return id;
    }

    private void registerFigure(String id, Figure figure, int page) {
        idsByFigure.put(figure, id);
        figuresById.put(id, figure);
        pageByFigureId.put(id, page);
        layers.get(page).assign(figure);
        figure.addFigureListener(figureWatcher);
    }

    private void syncFromDrawing(boolean silent) {
        DefaultDrawing drawing = currentDrawing();
        List<Figure> figures = new ArrayList<>(drawing.getFiguresFrontToBack());
        Set<String> present = new HashSet<>();

        for (Figure figure : figures) {
            String id = idsByFigure.get(figure);
            FigureState now = FigureState.of(figure);
            if (id == null) {
                id = UUID.randomUUID().toString();
                registerFigure(id, figure, currentPageIndex);
                states.put(id, now);
                present.add(id);
                if (!silent) {
                    emit("ADD", id, stateJson(figure, currentPageIndex, true));
                }
                continue;
            }
            present.add(id);
            FigureState old = states.get(id);
            if (old == null || !old.same(now)) {
                states.put(id, now);
                if (!silent) {
                    emit("UPDATE", id, stateJson(figure, currentPageIndex,
                            old == null || old.imageHash != now.imageHash));
                }
            }
        }

        for (String id : new ArrayList<>(pageByFigureId.keySet())) {
            Integer page = pageByFigureId.get(id);
            if (page != null && page == currentPageIndex && !present.contains(id)) {
                Figure removed = figuresById.remove(id);
                pageByFigureId.remove(id);
                states.remove(id);
                if (removed != null) {
                    idsByFigure.remove(removed);
                    removed.removeFigureListener(figureWatcher);
                }
                if (!silent) {
                    emit("DELETE", id, Map.of("page", currentPageIndex));
                }
            }
        }
        arrangeLayers(currentPageIndex);
        refreshLayerList();
    }

    private void onPageEdited(int page) {
        if (page != currentPageIndex || suppressOps) {
            return;
        }
        scheduleSync();
    }

    private void scheduleSync() {
        if (suppressOps || syncScheduled) {
            return;
        }
        syncScheduled = true;
        SwingUtilities.invokeLater(() -> {
            syncScheduled = false;
            if (!suppressOps) {
                syncFromDrawing(false);
            }
        });
    }

    private void emit(String type, String id, Map<String, ?> payload) {
        if (suppressOps) {
            return;
        }
        Operation op = Operation.of(type, id, OpJson.encode(payload), LOCAL_AUTHOR);
        for (CanvasListener listener : listeners) {
            try {
                listener.onLocalOperation(op);
            } catch (RuntimeException ignored) {
                // 单个监听器异常不影响画布。
            }
        }
    }

    private Map<String, Object> stateJson(Figure figure, int page, boolean includeImage) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("page", page);
        values.put("layer", layers.get(page).owner(figure));
        values.put("shape", shapeOf(figure));
        if (figure instanceof TeachingImage && !figure.isSelectable()) values.put("question", 1);
        Rectangle2D.Double bounds = figure instanceof RotatableFigure rotatable
                ? rotatable.getBaseBounds() : figure.getBounds();
        values.put("x", round(bounds.x));
        values.put("y", round(bounds.y));
        values.put("w", round(bounds.width));
        values.put("h", round(bounds.height));
        if (figure instanceof RotatableFigure rotatable) {
            values.put("rot", round(Math.toDegrees(rotatable.getRotationRadians())));
        }

        if (figure instanceof TeachingStroke stroke) {
            values.put("path", pathValue(stroke));
        } else if (figure instanceof BezierFigure bezier) {
            Point2D.Double start = bezier.getStartPoint();
            Point2D.Double end = bezier.getEndPoint();
            values.put("x1", round(start.x));
            values.put("y1", round(start.y));
            values.put("x2", round(end.x));
            values.put("y2", round(end.y));
        }
        if (figure instanceof TextHolderFigure text) {
            values.put("text", text.getText());
        }

        values.put("stroke", colorHex(figure.get(AttributeKeys.STROKE_COLOR)));
        values.put("fill", colorHex(figure.get(AttributeKeys.FILL_COLOR)));
        Double strokeWidth = figure.get(AttributeKeys.STROKE_WIDTH);
        values.put("sw", strokeWidth == null ? 1.0 : strokeWidth);

        if (includeImage && figure instanceof ImageHolderFigure image) {
            byte[] data = image.getImageData();
            if (data != null) {
                values.put("data", Base64.getEncoder().encodeToString(data));
            }
        }
        return values;
    }

    // ------------------------------------------------------------------
    // 远端 Operation 落地
    // ------------------------------------------------------------------

    private void applyUpsert(String id, int page, Map<String, String> payload) {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
        Figure figure = figuresById.get(id);
        Integer knownPage = pageByFigureId.get(id);
        int targetPage = knownPage == null ? page : knownPage;
        DefaultDrawing drawing = ensurePage(targetPage);

        if (figure == null) {
            String shape = OpJson.getString(payload, "shape", "rect");
            figure = createFigure(shape);
            Figure created = figure;
            withSuppress(() -> {
                drawing.add(created);
                applyState(created, payload);
            });
            layers.get(targetPage).receive(figure, payload.getOrDefault("layer", "1"));
            registerFigure(id, figure, targetPage);
            arrangeLayers(targetPage);
        } else {
            Figure existing = figure;
            withSuppress(() -> applyState(existing, payload));
        }
        states.put(id, FigureState.of(figure));
        if (targetPage == currentPageIndex) {
            refreshLayerList();
            view.repaint();
        }
    }

    private void applyDelete(String id) {
        if (id == null || id.isBlank()) {
            return;
        }
        Figure figure = figuresById.remove(id);
        Integer page = pageByFigureId.remove(id);
        states.remove(id);
        if (figure != null) {
            idsByFigure.remove(figure);
            figure.removeFigureListener(figureWatcher);
            DefaultDrawing drawing = page == null || page >= pages.size()
                    ? currentDrawing() : pages.get(page);
            withSuppress(() -> drawing.remove(figure));
            if (page != null && page == currentPageIndex) {
                view.clearSelection();
            }
            refreshLayerList();
            view.repaint();
        }
    }

    private void applyClear(int page) {
        DefaultDrawing drawing = ensurePage(page);
        List<Figure> figures = new ArrayList<>(drawing.getFiguresFrontToBack());
        withSuppress(() -> {
            for (Figure figure : figures) {
                drawing.remove(figure);
            }
        });
        for (Figure figure : figures) {
            String id = idsByFigure.remove(figure);
            if (id != null) {
                figuresById.remove(id);
                pageByFigureId.remove(id);
                states.remove(id);
            }
            figure.removeFigureListener(figureWatcher);
        }
        if (page == currentPageIndex) {
            view.clearSelection();
            refreshLayerList();
            view.repaint();
        }
    }

    private Figure createFigure(String shape) {
        Figure figure = switch (shape == null ? "" : shape.toLowerCase(Locale.ROOT)) {
            case "ellipse", "circle" -> new TeachingEllipse();
            case "line" -> new TeachingLine();
            case "path", "stroke" -> new TeachingStroke();
            case "text", "textarea" -> new TeachingText();
            case "image" -> new TeachingImage();
            default -> new TeachingRectangle();
        };
        editor.applyDefaultAttributesTo(figure);
        applyCjkFont(figure);
        return figure;
    }

    private void applyState(Figure figure, Map<String, String> payload) {
        if (figure instanceof TeachingImage picture && "1".equals(payload.get("question"))) pinQuestion(picture);
        if (figure instanceof ImageFigure image && payload.containsKey("data")) {
            try {
                image.setImageData(Base64.getDecoder().decode(payload.get("data")));
            } catch (IllegalArgumentException ignored) {
                // 损坏的图片数据不影响其他属性。
            }
        }
        if (figure instanceof TextHolderFigure text && payload.containsKey("text")) {
            text.setText(payload.get("text"));
        }
        applyCjkFont(figure);

        if (figure instanceof RotatableFigure rotatable) {
            rotatable.setRotationRadians(0);
        }
        if (figure instanceof TeachingStroke stroke && payload.containsKey("path")) {
            BezierPath path = parsePath(payload.get("path"));
            if (path != null) stroke.setBezierPath(path);
        } else if (figure instanceof BezierFigure bezier
                && payload.containsKey("x1") && payload.containsKey("y1")
                && payload.containsKey("x2") && payload.containsKey("y2")) {
            bezier.setStartPoint(new Point2D.Double(
                    OpJson.getDouble(payload, "x1", 0), OpJson.getDouble(payload, "y1", 0)));
            bezier.setEndPoint(new Point2D.Double(
                    OpJson.getDouble(payload, "x2", 0), OpJson.getDouble(payload, "y2", 0)));
        } else if (payload.containsKey("x") && payload.containsKey("y")
                && payload.containsKey("w") && payload.containsKey("h")) {
            double x = OpJson.getDouble(payload, "x", 0);
            double y = OpJson.getDouble(payload, "y", 0);
            double w = OpJson.getDouble(payload, "w", 0);
            double h = OpJson.getDouble(payload, "h", 0);
            figure.setBounds(new Point2D.Double(x, y), new Point2D.Double(x + w, y + h));
        }
        if (figure instanceof RotatableFigure rotatable && payload.containsKey("rot")) {
            rotatable.setRotationRadians(
                    Math.toRadians(OpJson.getDouble(payload, "rot", 0)));
        }

        Color stroke = parseColor(payload.get("stroke"));
        if (stroke != null) {
            figure.set(AttributeKeys.STROKE_COLOR, stroke);
        }
        Color fill = parseColor(payload.get("fill"));
        if (fill != null) {
            figure.set(AttributeKeys.FILL_COLOR, fill);
        }
        if (payload.containsKey("sw")) {
            figure.set(AttributeKeys.STROKE_WIDTH, OpJson.getDouble(payload, "sw", 1.0));
        }
    }

    private void applyTransforms(List<Figure> figures, AffineTransform[] transforms) {
        for (int i = 0; i < figures.size(); i++) {
            Figure figure = figures.get(i);
            figure.willChange();
            figure.transform(transforms[i]);
            figure.changed();
        }
    }

    // ------------------------------------------------------------------
    // 文件对话框
    // ------------------------------------------------------------------

    private void saveProject() {
        JFileChooser chooser = new JFileChooser();
        ExportFormat.installFilters(chooser, ExportFormat.PPTX);
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        ExportFormat format = ExportFormat.selected(chooser, ExportFormat.PPTX);
        File file = format.ensureExtension(chooser.getSelectedFile());
        try {
            save(file);
            JOptionPane.showMessageDialog(this, "已导出: " + file,
                    "同绘课堂", JOptionPane.INFORMATION_MESSAGE);
        } catch (RuntimeException e) {
            JOptionPane.showMessageDialog(this, "保存失败: " + e.getMessage(),
                    "同绘课堂", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void exportPngDialog() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("PNG 图片 (*.png)", "png"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File file = ensureExtension(chooser.getSelectedFile(), ".png");
        try {
            exportPng(file);
            JOptionPane.showMessageDialog(this, "已导出: " + file,
                    "同绘课堂", JOptionPane.INFORMATION_MESSAGE);
        } catch (RuntimeException e) {
            JOptionPane.showMessageDialog(this, "导出失败: " + e.getMessage(),
                    "同绘课堂", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static File ensureExtension(File file, String extension) {
        return file.getName().toLowerCase(Locale.ROOT).endsWith(extension)
                ? file : new File(file.getParentFile(), file.getName() + extension);
    }

    private void fitCanvasToView() {
        if (scrollPane == null || fittingCanvas || manualZoom) {
            return;
        }
        Dimension extent = scrollPane.getViewport().getExtentSize();
        if (extent.width <= 0 || extent.height <= 0) {
            return;
        }
        double scale = Math.min(extent.width / PAGE_WIDTH, extent.height / PAGE_HEIGHT);
        if (scale > 0) {
            fittingCanvas = true;
            try {
                view.setScaleFactor(scale);
            } finally {
                fittingCanvas = false;
            }
            refreshPageLabel();
        }
    }

    private void installWheelZoom() {
        for (MouseWheelListener listener : scrollPane.getMouseWheelListeners()) {
            scrollPane.removeMouseWheelListener(listener);
        }
        scrollPane.addMouseWheelListener(this::zoomByWheel);
    }

    private void zoomByWheel(MouseWheelEvent event) {
        int rotation = event.getWheelRotation();
        if (rotation == 0) return;
        double current = view.getScaleFactor();
        double target = Math.max(0.2, Math.min(5.0,
                current * Math.pow(1.12, -rotation)));
        if (Math.abs(target - current) < 0.0001) {
            event.consume();
            return;
        }
        java.awt.Component source = event.getComponent();
        Point anchorInView = SwingUtilities.convertPoint(source, event.getPoint(), view);
        Point2D.Double drawingAnchor = view.viewToDrawing(anchorInView);
        manualZoom = true;
        view.setScaleFactor(target);
        view.setSize(view.getPreferredSize());
        scrollPane.getViewport().validate();
        Point movedAnchor = view.drawingToView(drawingAnchor);
        Point position = scrollPane.getViewport().getViewPosition();
        position.x += movedAnchor.x - anchorInView.x;
        position.y += movedAnchor.y - anchorInView.y;
        scrollPane.getViewport().setViewPosition(position);
        refreshPageLabel();
        event.consume();
    }

    private void ensureCanvasVisible() {
        if (scrollPane != null) {
            fitCanvasToView();
            SwingUtilities.invokeLater(this::fitCanvasToView);
        }
    }

    void newLayer() {
        requireEditable();
        PageLayers page = layers.get(currentPageIndex);
        page.active = (page.order.size() + 1) + "-" + UUID.randomUUID();
        page.order.add(0, page.active);
        view.clearSelection();
        publishLayers();
    }

    void moveLayer(int delta) {
        requireEditable();
        PageLayers page = layers.get(currentPageIndex);
        int from = page.order.indexOf(page.active);
        int to = from + delta;
        if (to < 0 || to >= page.order.size()) return;
        List<String> before = List.copyOf(page.order);
        Collections.swap(page.order, from, to);
        List<String> after = List.copyOf(page.order);
        currentDrawing().fireUndoableEditHappened(new AbstractUndoableEdit() {
            @Override public void undo() {
                super.undo();
                page.merge(before);
                publishLayers();
            }
            @Override public void redo() {
                super.redo();
                page.merge(after);
                publishLayers();
            }
        });
        publishLayers();
    }

    private void publishLayers() {
        arrangeLayers(currentPageIndex);
        refreshLayerList();
        emit("LAYERS", null, Map.of("page", currentPageIndex,
                "layers", String.join(",", layers.get(currentPageIndex).order)));
    }

    private void receiveLayers(int page, String csv) {
        if (page < 0 || csv == null || csv.isBlank()) return;
        ensurePage(page);
        layers.get(page).merge(List.of(csv.split(",")));
        arrangeLayers(page);
        if (page == currentPageIndex) refreshLayerList();
    }

    private void arrangeLayers(int page) {
        if (layers.get(page).order.size() == 1) return;
        DefaultDrawing drawing = pages.get(page);
        List<Figure> sorted = new ArrayList<>(drawing.getFiguresFrontToBack());
        layers.get(page).sort(sorted);
        if (!sorted.equals(drawing.getFiguresFrontToBack())) {
            withSuppress(() -> applyFigureOrder(drawing, sorted));
            view.repaint();
        }
    }

    private void refreshLayerList() {
        if (layerList == null || layers.isEmpty()) return;
        refreshingLayers = true;
        try {
            PageLayers page = layers.get(currentPageIndex);
            Map<String, Integer> counts = new HashMap<>();
            for (Figure figure : currentDrawing().getFiguresFrontToBack()) {
                counts.merge(page.owner(figure), 1, Integer::sum);
            }
            layerModel.clear();
            for (String id : page.order) {
                layerModel.addElement("  图层 " + id.split("-", 2)[0] + "     ·     "
                        + counts.getOrDefault(id, 0) + " 个对象");
            }
            int index = page.order.indexOf(page.active);
            layerList.setSelectedIndex(index);
            layerList.ensureIndexIsVisible(index);
        } finally {
            refreshingLayers = false;
        }
    }

    private static void applyCjkFont(Figure figure) {
        if (figure instanceof TextHolderFigure) {
            figure.set(AttributeKeys.FONT_FACE, CJK_FONT);
        }
    }

    private static Font chooseCjkFont() {
        Set<String> available = new HashSet<>(Arrays.asList(
                GraphicsEnvironment.getLocalGraphicsEnvironment()
                        .getAvailableFontFamilyNames(Locale.CHINA)));
        for (String family : CJK_FONT_FAMILIES) {
            if (available.contains(family)) {
                return new Font(family, Font.PLAIN, 18);
            }
        }
        return new Font(Font.DIALOG, Font.PLAIN, 18);
    }

    // ------------------------------------------------------------------
    // 工具方法
    // ------------------------------------------------------------------

    private void withSuppress(Runnable action) {
        boolean old = suppressOps;
        suppressOps = true;
        try {
            action.run();
        } finally {
            suppressOps = old;
        }
    }

    private void addWithUndo(DefaultDrawing drawing, Figure figure) {
        drawing.add(figure);
        drawing.fireUndoableEditHappened(new AbstractUndoableEdit() {
            @Override
            public void undo() {
                super.undo();
                drawing.remove(figure);
            }

            @Override
            public void redo() {
                super.redo();
                drawing.add(figure);
            }

            @Override
            public String getPresentationName() {
                return "添加图形";
            }
        });
    }

    private void removeWithUndo(DefaultDrawing drawing, List<Figure> figures) {
        for (Figure figure : figures) {
            drawing.remove(figure);
        }
        drawing.fireUndoableEditHappened(new AbstractUndoableEdit() {
            @Override
            public void undo() {
                super.undo();
                for (Figure figure : figures) {
                    drawing.add(figure);
                }
            }

            @Override
            public void redo() {
                super.redo();
                for (Figure figure : figures) {
                    drawing.remove(figure);
                }
            }

            @Override
            public String getPresentationName() {
                return "删除图形";
            }
        });
    }

    private static String shapeOf(Figure figure) {
        if (figure instanceof ImageFigure) {
            return "image";
        }
        if (figure instanceof TextHolderFigure) {
            return "text";
        }
        if (figure instanceof TeachingStroke) {
            return "path";
        }
        if (figure instanceof EllipseFigure) {
            return "ellipse";
        }
        if (figure instanceof RectangleFigure) {
            return "rect";
        }
        if (figure instanceof LineFigure) {
            return "line";
        }
        if (figure instanceof BezierFigure) {
            return "path";
        }
        return "figure";
    }

    private static String pathValue(BezierFigure figure) {
        StringBuilder value = new StringBuilder();
        for (int i = 0; i < figure.getNodeCount(); i++) {
            BezierPath.Node node = figure.getNode(i);
            if (i > 0) value.append(';');
            value.append(node.mask & 3);
            for (int j = 0; j < 3; j++) {
                value.append(',').append(round(node.x[j]))
                        .append(',').append(round(node.y[j]));
            }
        }
        return value.toString();
    }

    private static BezierPath parsePath(String value) {
        if (value == null || value.isBlank()) return null;
        BezierPath path = new BezierPath();
        try {
            for (String item : value.split(";", -1)) {
                String[] parts = item.split(",", -1);
                if (parts.length != 7 || path.size() >= 10000) return null;
                path.add(new BezierPath.Node(
                        Integer.parseInt(parts[0]) & 3,
                        Double.parseDouble(parts[1]), Double.parseDouble(parts[2]),
                        Double.parseDouble(parts[3]), Double.parseDouble(parts[4]),
                        Double.parseDouble(parts[5]), Double.parseDouble(parts[6])));
            }
        } catch (NumberFormatException ignored) {
            return null;
        }
        return path;
    }

    private static String colorHex(Color color) {
        return color == null ? "none" : String.format("#%08X", color.getRGB());
    }

    private static Color parseColor(String value) {
        if (value == null || value.isBlank() || "none".equalsIgnoreCase(value)) {
            return null;
        }
        try {
            String hex = value.startsWith("#") ? value.substring(1) : value;
            if (hex.length() == 6) {
                return new Color(Integer.parseInt(hex, 16));
            }
            if (hex.length() == 8) {
                return new Color((int) Long.parseLong(hex, 16), true);
            }
        } catch (NumberFormatException ignored) {
            // 回退到黑色。
        }
        return Color.BLACK;
    }

    private static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    private record FigureState(String shape,
                               double x, double y, double w, double h,
                               double x1, double y1, double x2, double y2,
                               String path, String text, String stroke, String fill,
                               double strokeWidth, int imageHash, double rotation) {

        static FigureState of(Figure figure) {
            Rectangle2D.Double bounds = figure instanceof RotatableFigure rotatable
                    ? rotatable.getBaseBounds() : figure.getBounds();
            double x1 = 0;
            double y1 = 0;
            double x2 = 0;
            double y2 = 0;
            if (figure instanceof BezierFigure bezier) {
                Point2D.Double start = bezier.getStartPoint();
                Point2D.Double end = bezier.getEndPoint();
                x1 = start.x;
                y1 = start.y;
                x2 = end.x;
                y2 = end.y;
            }
            String path = figure instanceof TeachingStroke stroke ? pathValue(stroke) : null;
            String text = figure instanceof TextHolderFigure holder ? holder.getText() : null;
            Double width = figure.get(AttributeKeys.STROKE_WIDTH);
            byte[] imageData = figure instanceof ImageHolderFigure image ? image.getImageData() : null;
            double rotation = figure instanceof RotatableFigure rotatable
                    ? rotatable.getRotationRadians() : 0;
            return new FigureState(shapeOf(figure),
                    bounds.x, bounds.y, bounds.width, bounds.height,
                    x1, y1, x2, y2,
                    path, text,
                    colorHex(figure.get(AttributeKeys.STROKE_COLOR)),
                    colorHex(figure.get(AttributeKeys.FILL_COLOR)),
                    width == null ? 1.0 : width,
                    Arrays.hashCode(imageData),
                    rotation);
        }

        boolean same(FigureState other) {
            return other != null
                    && shape.equals(other.shape)
                    && close(x, other.x) && close(y, other.y)
                    && close(w, other.w) && close(h, other.h)
                    && close(x1, other.x1) && close(y1, other.y1)
                    && close(x2, other.x2) && close(y2, other.y2)
                    && java.util.Objects.equals(path, other.path)
                    && java.util.Objects.equals(text, other.text)
                    && java.util.Objects.equals(stroke, other.stroke)
                    && java.util.Objects.equals(fill, other.fill)
                    && close(strokeWidth, other.strokeWidth)
                    && imageHash == other.imageHash
                    && close(rotation, other.rotation);
        }

        private static boolean close(double a, double b) {
            return Math.abs(a - b) < EPS;
        }
    }

    private enum LayerMove {
        FRONT, UP, DOWN, BACK
    }

    private static final class TeachingDrawingView extends DefaultDrawingView {

        @Override
        protected Rectangle2D.Double getDrawingArea() {
            if (getDrawing() == null) {
                return super.getDrawingArea();
            }
            Double width = getDrawing().get(AttributeKeys.CANVAS_WIDTH);
            Double height = getDrawing().get(AttributeKeys.CANVAS_HEIGHT);
            if (width == null || height == null) {
                return super.getDrawingArea();
            }
            return new Rectangle2D.Double(0, 0, width, height);
        }

        @Override
        protected void repaintDrawingArea(Rectangle2D.Double area) {
            repaint();
        }
    }
}
