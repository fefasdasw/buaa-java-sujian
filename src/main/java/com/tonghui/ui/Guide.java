package com.tonghui.ui;

import javax.swing.*;
import java.awt.*;

final class Guide extends JDialog {
    private record Topic(String title, String text) {}
    private static final Topic[] TOPICS = {
            new Topic("进入课堂", """
                    教师：点「创建课堂」，确认端口（默认 9527）。在新窗口查看教师 IP 和端口，发给学生。原窗口中的本地白板不会自动进入课堂。

                    学生：点「加入课堂」，输入昵称、教师 IP 和端口。加入后默认只读。仅同一台电脑多窗口测试时使用 127.0.0.1。
                    """),
            new Topic("绘图与图层", """
                    选择矩形、椭圆、直线或画笔，在白板上拖动绘制；画笔支持连续自由手写。用「选择」移动对象，拖动手柄缩放。文本默认不显示外框，点一次即可创建一行宽的输入框；双击文字可编辑。鼠标滚轮缩放白板，放大后可拖动滚动条查看。工具栏可调整描边色、填充色和线宽。

                    连续绘制的对象归入当前层。点「新建图层」分层，右侧上下移动整层。「对象排序」调整同层遮挡。图层面板默认收起，点顶栏「图层」可展开。
                    """),
            new Topic("作答与点名", """
                    教师设置答题时长（0 至 3600 秒，0 为不限时），点「出题」立即把当前页作为题目页，并在右侧打开答题聊天栏。题目可以直接在 PPT 或白板上，无需添加图片；需要题图时点「添加题目图片…」，选择不超过 8 MB 的 PNG 或 JPEG，图片会加到当前页且不显示黑框。学生在题目页输入 1 至 60 字，按回车或点「提交答案」。只读时也能答题，老师能看到所有学生的回答，学生只能看到自己发送的内容。

                    点「收回题目」会结束作答并关闭右侧答题聊天框；答题时间到后也会自动停止接收答案，老师再点「收回题目」即可关闭聊天框。再次点「出题」会重新打开聊天框。

                    教师在「在线学生」中按昵称选择学生，设置 1 至 3600 秒，点「点名授权」。到期自动收回，也可手动「收回」。没有学生或没有授权时按钮会提示原因。共同批注时选「全员可画」，结束后选「仅教师」。
                    """),
            new Topic("课件放映", """
                    教师从「文件 → 导入文件」或底部「导入文件」选择 PDF、Word（.doc/.docx）、PNG 或 PPTX，每次最多 40 页。初始空白页会直接用于第一个导入页，已有内容不会被覆盖。Word 和 PPTX 均由 Java 直接解析并渲染为静态页，不依赖 Office 或 WPS；旧版 .doc 读取文字和图片，旧版 .ppt 请先另存为 .pptx。静态页按顺序追加，不含动画和音视频。教师使用「上一页」「下一页」或「跳转」切换课堂页码，学生自动跟随，各页分别保留批注。
                    """),
            new Topic("保存导出", """
                    Ctrl+S 或 Ctrl+Shift+S 可选择 PPTX、PDF、Word（.docx）或 PNG。PPTX、PDF、Word 导出全部页面，每页是当前白板的完整静态画面；PNG 导出当前页。

                    Ctrl+E 可直接导出当前页为 1280×720 PNG。导出文件不能再导回本程序编辑，请保留原窗口到课堂结束。
                    """),
            new Topic("常见问题", """
                    连不上？确认教师已建课、双方在同一局域网，地址选中实际联网的网卡，端口一致。掉线后先另存本地画面，再重新加入。

                    无法绘图？查看权限标签。只读学生需要教师点名或开启全员可画。

                    Word 或 PPTX 导入失败？确认文件未损坏且未加密。旧版 .ppt 请先另存为 .pptx，大文件可分段导入。
                    """)
    };

    final JList<String> topics = new JList<>(java.util.Arrays.stream(TOPICS)
            .map(Topic::title).toArray(String[]::new));
    final JTextArea content = new JTextArea();

    Guide(JFrame owner) {
        super(owner, "素笺 · 使用说明", false);
        setDefaultCloseOperation(HIDE_ON_CLOSE);
        setMinimumSize(new Dimension(440, 310));
        setSize(660, 430);
        setLocationRelativeTo(owner);

        topics.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        topics.setFixedCellHeight(38);
        topics.setFixedCellWidth(120);
        topics.setBackground(new Color(0xF1F5F7));
        topics.setSelectionBackground(new Color(0x006B62));
        topics.setSelectionForeground(Color.WHITE);
        DefaultListCellRenderer renderer = new DefaultListCellRenderer();
        renderer.setHorizontalAlignment(SwingConstants.CENTER);
        topics.setCellRenderer(renderer);
        topics.getAccessibleContext().setAccessibleName("帮助目录");
        JScrollPane sidebar = new JScrollPane(topics);
        sidebar.setBorder(null);
        sidebar.setPreferredSize(new Dimension(144, 0));
        add(sidebar, BorderLayout.WEST);

        JPanel reading = new JPanel(new BorderLayout(0, 14));
        reading.setBackground(Color.WHITE);
        reading.setBorder(BorderFactory.createEmptyBorder(20, 22, 10, 14));
        JLabel title = new JLabel();
        title.setFont(title.getFont().deriveFont(Font.BOLD, 19f));
        title.setForeground(new Color(0x006B62));
        reading.add(title, BorderLayout.NORTH);
        content.setFont(topics.getFont().deriveFont(15f));
        content.setForeground(new Color(0x203E48));
        content.setEditable(false);
        content.setLineWrap(true);
        content.setWrapStyleWord(true);
        JScrollPane scroll = new JScrollPane(content);
        scroll.setBorder(null);
        reading.add(scroll);
        add(reading);
        topics.addListSelectionListener(e -> {
            if (e.getValueIsAdjusting() || topics.isSelectionEmpty()) return;
            Topic topic = TOPICS[topics.getSelectedIndex()];
            title.setText(topic.title());
            content.getAccessibleContext().setAccessibleName(topic.title());
            content.setText(topic.text());
            content.setCaretPosition(0);
        });
        topics.setSelectedIndex(0);

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT, 14, 9));
        bottom.setBackground(Color.WHITE);
        JButton close = new JButton("关闭");
        Workspace.command(close, true);
        close.addActionListener(e -> setVisible(false));
        bottom.add(close);
        add(bottom, BorderLayout.SOUTH);
        getRootPane().registerKeyboardAction(e -> setVisible(false),
                KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
    }
}
