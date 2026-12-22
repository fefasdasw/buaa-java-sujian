package com.tonghui.ui;

import com.tonghui.canvas.OpJson;
import com.tonghui.canvas.TeachingCanvas;
import com.tonghui.contract.Operation;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.util.function.Consumer;
import java.util.function.Function;

final class QuestionPanel extends JPanel {
    private final TeachingCanvas canvas;
    private final Function<String, String> displayName;
    private final JLabel header = new JLabel("课堂答题");
    private final JLabel hint = new JLabel("等待教师出题");
    private final JButton back = new JButton("返回题目");
    final JButton publish = new JButton("发布题目…");
    final JTextArea conversation = new JTextArea();
    final JTextField answer = new JTextField();
    final JButton submit = new JButton("提交答案");
    private final JPanel actions = new JPanel(new GridLayout(1, 2, 6, 0));
    private String question;
    private int page = -1;
    private int answers;

    QuestionPanel(TeachingCanvas canvas, Consumer<Operation> send,
                  Function<String, String> displayName) {
        super(new BorderLayout(0, 8));
        this.canvas = canvas;
        this.displayName = displayName;
        setPreferredSize(new Dimension(320, 0));
        setBackground(new Color(0xF7FAFA));
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 1, 0, 0, new Color(0xD3DFE4)),
                BorderFactory.createEmptyBorder(10, 10, 10, 10)));
        setVisible(false);

        header.setFont(header.getFont().deriveFont(Font.BOLD, 16f));
        header.setForeground(new Color(0x006B62));
        hint.setForeground(new Color(0x455969));
        JPanel top = new JPanel(new BorderLayout(0, 4));
        top.setOpaque(false);
        top.add(header, BorderLayout.NORTH);
        top.add(hint, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        conversation.setEditable(false);
        conversation.setLineWrap(true);
        conversation.setWrapStyleWord(true);
        conversation.setFont(conversation.getFont().deriveFont(14f));
        conversation.setForeground(new Color(0x203E48));
        conversation.setBackground(Color.WHITE);
        conversation.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        JScrollPane scroll = new JScrollPane(conversation);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(0xD3DFE4)));
        add(scroll, BorderLayout.CENTER);

        JPanel composer = new JPanel(new BorderLayout(0, 6));
        composer.setOpaque(false);
        answer.setToolTipText("文字答案最多 60 字，只有老师能看到");
        answer.addActionListener(e -> submit.doClick());
        composer.add(answer, BorderLayout.CENTER);
        actions.setOpaque(false);
        actions.add(back);
        actions.add(submit);
        actions.setVisible(false);
        composer.add(actions, BorderLayout.SOUTH);
        add(composer, BorderLayout.SOUTH);

        back.setEnabled(false);
        submit.setEnabled(false);
        answer.setEnabled(false);
        answer.setVisible(false);
        back.addActionListener(e -> {
            if (page >= 0) canvas.gotoPage(page);
        });
        submit.addActionListener(e -> {
            if (question == null) return;
            String text = answer.getText().strip();
            if (text.isEmpty() || text.length() > 60) {
                hint.setText("请输入 1 至 60 字");
                return;
            }
            send.accept(Operation.of("ANSWER", question, text, "student"));
            appendLine("我：" + text);
            answer.setText("");
            hint.setText("已发送 · 答案仅老师可见");
        });
        publish.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setFileFilter(new FileNameExtensionFilter(
                    "题目图片 (PNG / JPEG)", "png", "jpg", "jpeg"));
            if (chooser.showOpenDialog(publish) != JFileChooser.APPROVE_OPTION) return;
            try {
                publish(chooser.getSelectedFile());
            } catch (IOException | RuntimeException ex) {
                JOptionPane.showMessageDialog(publish,
                        "请检查图片格式和大小：" + ex.getMessage(),
                        "题目导入失败", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    void publish(File file) throws IOException {
        if (file.length() > 8 * 1024 * 1024) throw new IOException("图片不能超过 8 MB");
        question = canvas.publishQuestion(file);
        page = canvas.currentPage();
        answers = 0;
        header.setText("学生答案");
        hint.setText("第 " + (page + 1) + " 页 · 等待学生作答");
        conversation.setText("等待学生作答…\n");
        answer.setVisible(false);
        answer.setEnabled(false);
        submit.setEnabled(false);
        actions.setVisible(false);
        publish.setText("再出题…");
        showPanel();
    }

    boolean receive(Operation op, boolean teacher) {
        if ("QUESTION".equals(op.type())) {
            int target = OpJson.getInt(OpJson.decode(op.json()), "page", -1);
            if (!teacher && target >= 0 && target < canvas.pageCount()) {
                question = op.figureId();
                page = target;
                answers = 0;
                canvas.gotoPage(page);
                header.setText("课堂答题");
                hint.setText("第 " + (page + 1) + " 页 · 答案仅老师可见");
                conversation.setText("请在第 " + (page + 1)
                        + " 页输入答案，提交后只有老师能看到。\n");
                answer.setText("");
                answer.setVisible(true);
                answer.setEnabled(true);
                submit.setEnabled(true);
                back.setEnabled(true);
                actions.setVisible(true);
                showPanel();
            }
            return true;
        }
        if (!"ANSWER".equals(op.type())) return false;
        if (!teacher || question == null || !question.equals(op.figureId())) return true;
        answers++;
        if (answers == 1) conversation.setText("");
        appendLine(displayName.apply(op.author()) + "：" + op.json());
        hint.setText("已收到 " + answers + " 条回答 · 仅老师可见");
        publish.setText("再出题… (" + answers + " 条)");
        return true;
    }

    private void appendLine(String line) {
        conversation.append(line + "\n");
        conversation.setCaretPosition(conversation.getDocument().getLength());
    }

    private void showPanel() {
        setVisible(true);
        if (getParent() != null) getParent().revalidate();
    }

    void hidePanel() {
        setVisible(false);
        if (getParent() != null) getParent().revalidate();
    }
}
