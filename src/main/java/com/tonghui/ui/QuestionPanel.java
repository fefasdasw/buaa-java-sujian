package com.tonghui.ui;

import com.tonghui.canvas.OpJson;
import com.tonghui.canvas.TeachingCanvas;
import com.tonghui.contract.Operation;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

final class QuestionPanel extends JPanel {
    private record Note(int page, int slot, String id) {}
    private final Map<String, Note> notes = new HashMap<>();
    private final TeachingCanvas canvas;
    private final JButton back = new JButton("返回题目");
    final JButton publish = new JButton("发布题目…");
    final JTextField answer = new JTextField();
    final JButton submit = new JButton("提交答案");
    private final JLabel hint = new JLabel("等待教师出题");
    private String question;
    private int page;
    private int sheet;

    QuestionPanel(TeachingCanvas canvas, Consumer<Operation> send) {
        super(new BorderLayout(8, 0));
        this.canvas = canvas;
        canvas.addPropertyChangeListener("currentPage", e -> {
            if (question != null) setVisible(canvas.currentPage() == page);
        });
        setVisible(false);
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
        add(hint, BorderLayout.WEST);
        add(answer);
        JPanel actions = new JPanel(new GridLayout(1, 2, 6, 0));
        actions.setOpaque(false);
        actions.add(back);
        actions.add(submit);
        add(actions, BorderLayout.EAST);
        back.setEnabled(false);
        submit.setEnabled(false);
        answer.setEnabled(false);
        answer.setToolTipText("文字便签，最多 60 字，全班可见");
        back.addActionListener(e -> canvas.gotoPage(page));
        answer.addActionListener(e -> submit.doClick());
        submit.addActionListener(e -> {
            String text = answer.getText().strip();
            if (text.isEmpty() || text.length() > 60) {
                hint.setText("请输入 1 至 60 字");
                return;
            }
            send.accept(Operation.of("ANSWER", question, text, "student"));
            hint.setText("已发送 · 第 " + (page + 1) + " 页");
        });
        publish.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setFileFilter(new FileNameExtensionFilter("题目图片 (PNG / JPEG)", "png", "jpg", "jpeg"));
            if (chooser.showOpenDialog(publish) != JFileChooser.APPROVE_OPTION) return;
            try {
                publish(chooser.getSelectedFile());
            } catch (IOException | RuntimeException ex) {
                JOptionPane.showMessageDialog(publish, "请检查图片格式和大小：" + ex.getMessage(),
                        "题目导入失败", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    void publish(File file) throws IOException {
        if (file.length() > 8 * 1024 * 1024) throw new IOException("图片不能超过 8 MB");
        question = canvas.publishQuestion(file);
        page = sheet = canvas.currentPage();
        notes.clear();
        publish.setText("再出题…");
    }

    boolean receive(Operation op, boolean teacher) {
        if ("QUESTION".equals(op.type())) {
            int target = OpJson.getInt(OpJson.decode(op.json()), "page", -1);
            if (!teacher && target >= 0 && target < canvas.pageCount()) {
                question = op.figureId();
                page = target;
                canvas.gotoPage(page);
                setVisible(true);
                answer.setText("");
                answer.setEnabled(true);
                submit.setEnabled(true);
                back.setEnabled(true);
                hint.setText("第 " + (page + 1) + " 页 · 全班可见");
            }
            return true;
        }
        if (!"ANSWER".equals(op.type())) return false;
        if (!teacher || question == null || !question.equals(op.figureId())) return true;
        Note old = notes.get(op.author());
        if (old == null) {
            int slot = notes.size() % 6;
            if (slot == 0 && !notes.isEmpty()) {
                canvas.newPage();
                sheet = canvas.currentPage();
            }
            old = new Note(sheet, slot, null);
        }
        String id = canvas.putAnswer(old.page(), old.id(), old.slot(), op.author() + "： " + op.json());
        notes.put(op.author(), new Note(old.page(), old.slot(), id));
        publish.setText("再出题… (" + notes.size() + " 人已答)");
        return true;
    }
}
