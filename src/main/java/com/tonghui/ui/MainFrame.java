package com.tonghui.ui;

import com.tonghui.canvas.ExportFormat;
import com.tonghui.canvas.TeachingCanvas;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.util.List;
import java.util.Locale;

final class MainFrame extends JFrame {
    final TeachingCanvas canvas = new TeachingCanvas();
    final JLabel mode;
    final JCheckBox showLayers = new JCheckBox("图层", false);
    final JButton createClass = new JButton("创建课堂");
    final JButton joinClass = new JButton("加入课堂");
    final RoomBar room = new RoomBar(this);
    private final JMenu edit = new JMenu("编辑");
    private final JMenu layers = new JMenu("对象排序");
    private final JLabel status = new JLabel("未命名白板");

    MainFrame() {
        super("同绘课堂 · 未命名白板");
        mode = Workspace.arrange(canvas);
        add(canvas);
        add(room, BorderLayout.NORTH);
        add(room.questions, BorderLayout.EAST);
        setJMenuBar(buildMenu());
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent event) {
                closeProject();
            }
        });
        Rectangle available = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setMinimumSize(new Dimension(740, 480));
        setSize(Math.min(1440, available.width), Math.min(900, available.height));
        setLocationByPlatform(true);
    }

    private JMenuBar buildMenu() {
        JMenuBar bar = new JMenuBar();
        bar.setBackground(Color.WHITE);
        bar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(0xD3DFE4)));
        JLabel brand = new JLabel("同绘课堂");
        brand.setFont(brand.getFont().deriveFont(Font.BOLD, 17f));
        brand.setForeground(new Color(0x006B62));
        brand.setBorder(BorderFactory.createEmptyBorder(7, 14, 7, 22));
        bar.add(brand);
        JMenu file = bar.add(new JMenu("文件"));
        item(file, "新建窗口", "ctrl N", () -> new MainFrame().setVisible(true));
        item(file, "导入文件…", null, () -> importFile(null));
        file.addSeparator();
        item(file, "保存", "ctrl S", () -> save(false));
        item(file, "另存为…", "ctrl shift S", () -> save(true));
        item(file, "导出当前页 PNG…", "ctrl E", this::export);
        file.addSeparator();
        item(file, "关闭窗口", "ctrl W", this::closeProject);
        JMenu rooms = bar.add(new JMenu("课堂"));
        item(rooms, "教师创建课堂…", null, () -> RoomBar.prompt(this, true));
        item(rooms, "学生加入课堂…", null, () -> RoomBar.prompt(this, false));
        bar.add(edit);
        item(edit, "撤销", null, canvas::undo);
        item(edit, "重做", null, canvas::redo);
        item(edit, "全选", null, canvas::selectAll);
        item(edit, "删除所选", null, canvas::deleteSelection);
        bar.add(layers);
        item(layers, "置于顶层", null, canvas::bringSelectionToFront);
        item(layers, "上移一层", null, canvas::bringSelectionForward);
        item(layers, "下移一层", null, canvas::sendSelectionBackward);
        item(layers, "置于底层", null, canvas::sendSelectionToBack);
        JMenu help = bar.add(new JMenu("帮助"));
        item(help, "使用说明", "F1", this::showGuide);
        bar.add(Box.createHorizontalGlue());
        status.setMinimumSize(new Dimension(0, 24));
        status.setMaximumSize(new Dimension(210, 32));
        status.setForeground(new Color(0x455969));
        status.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 16));
        bar.add(status);
        showLayers.setOpaque(false);
        showLayers.setToolTipText("显示或收起右侧图层面板");
        showLayers.addActionListener(e -> {
            Component panel = ((BorderLayout) canvas.getLayout()).getLayoutComponent(BorderLayout.EAST);
            panel.setVisible(showLayers.isSelected());
            canvas.revalidate();
            canvas.repaint();
        });
        ((BorderLayout) canvas.getLayout()).getLayoutComponent(BorderLayout.EAST)
                .setVisible(showLayers.isSelected());
        bar.add(showLayers);
        bar.add(Box.createHorizontalStrut(12));
        Workspace.command(joinClass, false);
        Workspace.command(createClass, true);
        joinClass.addActionListener(e -> RoomBar.prompt(this, false));
        createClass.addActionListener(e -> RoomBar.prompt(this, true));
        bar.add(joinClass);
        bar.add(Box.createHorizontalStrut(6));
        bar.add(createClass);
        bar.add(Box.createHorizontalStrut(12));
        return bar;
    }

    private Guide guide;

    private void showGuide() {
        if (guide == null) guide = new Guide(this);
        guide.setVisible(true);
        guide.toFront();
    }

    private static void item(JMenu menu, String label, String key, Runnable command) {
        JMenuItem item = menu.add(label);
        if (key != null) item.setAccelerator(KeyStroke.getKeyStroke(key));
        item.addActionListener(e -> command.run());
    }

    void setDrawingEnabled(boolean enabled) {
        canvas.setEditable(enabled);
        edit.setEnabled(enabled);
        layers.setEnabled(enabled);
    }

    @Override public void dispose() {
        room.disconnect();
        super.dispose();
    }

    private void closeProject() {
        if (!room.confirmLeave()) return;
        int choice = JOptionPane.showOptionDialog(this, "关闭前导出当前白板吗？", "关闭白板",
                JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE, null,
                new String[]{"导出", "不导出", "取消"}, "导出");
        if (choice == 1 || (choice == 0 && save(false))) dispose();
    }

    void importFile(JButton button) {
        JFileChooser picker = new JFileChooser();
        picker.setDialogTitle("导入文件");
        picker.setAcceptAllFileFilterUsed(false);
        picker.setFileFilter(FileImport.filter());
        if (picker.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File source = picker.getSelectedFile();
        String label = button == null ? null : button.getText();
        if (button != null) {
            button.setEnabled(false);
            button.setText("转换中…");
        }
        new SwingWorker<List<byte[]>, Void>() {
            @Override protected List<byte[]> doInBackground() throws Exception {
                return FileImport.convert(source);
            }

            @Override protected void done() {
                if (button != null) {
                    button.setEnabled(true);
                    button.setText(label);
                }
                try {
                    canvas.appendSlides(get());
                    status.setText("已导入   " + source.getName());
                    status.setToolTipText(source.getAbsolutePath());
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                    String message = cause.getMessage() == null ? "请检查文件后重试。" : cause.getMessage();
                    JOptionPane.showMessageDialog(MainFrame.this, message,
                            "导入失败", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private boolean save(boolean chooseName) {
        File target = canvas.getCurrentFile();
        if (chooseName || target == null) target = saveDestination();
        if (target == null) return false;
        try {
            saveTo(target);
            return true;
        } catch (RuntimeException e) {
            error("保存", e);
            return false;
        }
    }

    void saveTo(File target) {
        canvas.save(target);
        showProject("已保存", target);
    }

    private void showProject(String action, File file) {
        setTitle("同绘课堂 · " + file.getName());
        status.setText(action + "   " + file.getName());
        status.setToolTipText(file.getAbsolutePath());
    }

    private void export() {
        File target = destination("png");
        if (target == null) return;
        try {
            canvas.exportPng(target);
            status.setText("已导出   " + target.getName());
            status.setToolTipText(target.getAbsolutePath());
        } catch (RuntimeException e) {
            error("导出", e);
        }
    }

    private JFileChooser chooser(String ext) {
        JFileChooser chooser = saveChooser();
        chooser.setFileFilter(new FileNameExtensionFilter(
                ext.equals("png") ? "PNG 图片 (*.png)" : "PowerPoint 演示文稿 (*.pptx)", ext));
        return chooser;
    }

    private JFileChooser saveChooser() {
        File current = canvas.getCurrentFile();
        return new JFileChooser(current == null ? null : current.getParentFile());
    }

    private File saveDestination() {
        JFileChooser chooser = saveChooser();
        chooser.setDialogTitle("导出白板");
        ExportFormat.installFilters(chooser, ExportFormat.PPTX);
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return null;
        ExportFormat format = ExportFormat.selected(chooser, ExportFormat.PPTX);
        return confirmOverwrite(format.ensureExtension(chooser.getSelectedFile()));
    }

    private File destination(String ext) {
        JFileChooser chooser = chooser(ext);
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return null;
        File file = chooser.getSelectedFile();
        if (!file.getName().toLowerCase(Locale.ROOT).endsWith("." + ext)) {
            file = new File(file.getPath() + "." + ext);
        }
        return confirmOverwrite(file);
    }

    private File confirmOverwrite(File file) {
        if (file.exists() && JOptionPane.showConfirmDialog(this,
                "覆盖已有文件 " + file.getName() + " 吗？", "确认覆盖",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return null;
        return file;
    }

    private void error(String action, Exception error) {
        Throwable cause = error instanceof java.io.UncheckedIOException ? error.getCause() : error;
        String message;
        if (cause instanceof java.nio.file.AtomicMoveNotSupportedException) {
            message = "此位置不支持完整替换文件，请另存到本机磁盘。";
        } else if (cause instanceof java.nio.file.FileSystemException || cause instanceof java.io.FileNotFoundException) {
            message = "请检查文件路径和访问权限，关闭占用文件的程序后重试。";
        } else if ("保存".equals(action) && cause instanceof java.io.IOException) {
            message = "文件导出失败，原文件已保留。";
        } else {
            message = cause.getMessage() == null ? "请检查文件后重试。" : cause.getMessage();
        }
        JOptionPane.showMessageDialog(this, message, action + "失败", JOptionPane.ERROR_MESSAGE);
    }
}
