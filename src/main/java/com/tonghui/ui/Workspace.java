package com.tonghui.ui;

import com.tonghui.canvas.TeachingCanvas;
import javax.swing.*;
import java.awt.*;
import java.util.Map;

final class Workspace {
    private static final Map<String, String> ICONS = Map.ofEntries(
            Map.entry("选择", "selectionTool"), Map.entry("画笔", "createScribble"),
            Map.entry("矩形", "createRectangle"), Map.entry("椭圆", "createEllipse"),
            Map.entry("直线", "createLine"), Map.entry("文本", "createText"),
            Map.entry("图片", "createImage"), Map.entry("描边色", "attributeStrokeColor"),
            Map.entry("填充色", "attributeFillColor"), Map.entry("撤销", "editUndo"),
            Map.entry("重做", "editRedo"));

    private Workspace() {}

    // Reuse the original controls so the canvas retains ownership of edit permissions.
    static JLabel arrange(TeachingCanvas canvas) {
        BorderLayout layout = (BorderLayout) canvas.getLayout();
        JToolBar tools = (JToolBar) layout.getLayoutComponent(BorderLayout.NORTH);
        JPanel footer = (JPanel) layout.getLayoutComponent(BorderLayout.SOUTH);
        footer.setBackground(new Color(0xF1F5F7));
        footer.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(0xD3DFE4)));
        JPanel layers = (JPanel) layout.getLayoutComponent(BorderLayout.EAST);
        layers.setBackground(Color.WHITE);
        layers.setBorder(BorderFactory.createEmptyBorder(6, 8, 8, 8));
        JLabel title = new JLabel("图层");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 14f));
        title.setBorder(BorderFactory.createEmptyBorder(2, 6, 6, 0));
        layers.add(title, BorderLayout.NORTH);
        JScrollPane listArea = (JScrollPane) ((BorderLayout) layers.getLayout()).getLayoutComponent(BorderLayout.CENTER);
        listArea.setBorder(null);
        JList<?> list = (JList<?>) listArea.getViewport().getView();
        list.setSelectionBackground(new Color(0xD9F3EC));
        list.setSelectionForeground(new Color(0x005A50));
        list.setFixedCellHeight(36);
        footer.remove(1);
        tools.setRollover(true);
        tools.setBackground(Color.WHITE);
        tools.setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 8));
        for (Component child : tools.getComponents()) {
            if (!(child instanceof AbstractButton button)) continue;
            String label = button.getText();
            switch (label) {
                case "上一页", "下一页", "新建页" -> footer.add(button);
                case "打开", "保存", "导出PNG", "可编辑" -> tools.remove(button);
                default -> style(button, label);
            }
        }
        while (tools.getComponent(tools.getComponentCount() - 1) instanceof JSeparator) {
            tools.remove(tools.getComponentCount() - 1);
        }
        JLabel local = new JLabel("本地白板");
        local.setForeground(new Color(0x006B62));
        local.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 16));
        footer.add(local, 0);
        JScrollPane scroll = new JScrollPane(tools, JScrollPane.VERTICAL_SCROLLBAR_NEVER,
                JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED) {
            @Override public Dimension getPreferredSize() {
                Dimension size = super.getPreferredSize();
                if (canvas.getWidth() > 0 && canvas.getWidth() < tools.getPreferredSize().width) {
                    size.height += getHorizontalScrollBar().getPreferredSize().height;
                }
                return size;
            }
        };
        scroll.setBorder(null);
        scroll.getHorizontalScrollBar().setUnitIncrement(36);
        canvas.add(scroll, BorderLayout.NORTH);
        return local;
    }

    static void command(JButton button, boolean primary) {
        button.setUI(new javax.swing.plaf.basic.BasicButtonUI());
        button.setRolloverEnabled(true);
        button.setBorder(BorderFactory.createEmptyBorder(5, 12, 5, 12));
        button.setForeground(primary ? Color.WHITE : new Color(0x00584F));
        Color normal = new Color(primary ? 0x006B62 : 0xE2F3EF);
        Color hover = new Color(primary ? 0x00574F : 0xCDE9E2);
        button.setBackground(normal);
        button.addChangeListener(e -> button.setBackground(button.getModel().isRollover() ? hover : normal));
    }

    private static void style(AbstractButton button, String label) {
        button.setForeground(new Color(0x203E48));
        if (button.getToolTipText() == null) button.setToolTipText(label);
        button.setMargin(new Insets(5, 6, 5, 6));
        String name = ICONS.get(label);
        if (name == null) return;
        String group = name.startsWith("edit") ? "app" : "draw";
        var url = Workspace.class.getResource("/org/jhotdraw/" + group + "/action/images/" + name + ".png");
        if (url != null) {
            button.setIcon(new ImageIcon(url));
            if (group.equals("app")) {
                button.getAccessibleContext().setAccessibleName(label);
                button.setText(null);
            }
        }
    }
}
