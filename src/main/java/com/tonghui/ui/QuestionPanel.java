package com.tonghui.ui;

import com.tonghui.canvas.OpJson;
import com.tonghui.canvas.TeachingCanvas;
import com.tonghui.contract.Operation;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

final class QuestionPanel extends JPanel {
    private final TeachingCanvas canvas;
    private final Consumer<Operation> send;
    private final Function<String, String> displayName;
    private final JLabel header = new JLabel("课堂答题");
    private final JLabel hint = new JLabel("等待教师出题");
    private final JButton back = new JButton("返回题目");
    final JButton publish = new JButton("出题");
    final JButton withdraw = new JButton("收回题目");
    private final JButton attach = new JButton("添加题目图片…");
    final JTextArea conversation = new JTextArea();
    final JTextField answer = new JTextField();
    final JButton submit = new JButton("提交答案");
    private final JPanel actions = new JPanel(new GridLayout(1, 2, 6, 0));
    private final JPanel teacherTools = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
    private final Timer countdown = new Timer(200, e -> tick());
    private String question;
    private int page = -1;
    private int answers;
    private long deadline;
    private boolean accepting;
    private boolean teacher;
    private boolean withdrawn;
    private String status = "等待教师出题";

    QuestionPanel(TeachingCanvas canvas, Consumer<Operation> send,
                  Function<String, String> displayName) {
        super(new BorderLayout(0, 8));
        this.canvas = canvas;
        this.send = send;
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
        teacherTools.setOpaque(false);
        teacherTools.add(attach);
        teacherTools.setVisible(false);
        JPanel buttonStack = new JPanel();
        buttonStack.setOpaque(false);
        buttonStack.setLayout(new BoxLayout(buttonStack, BoxLayout.Y_AXIS));
        buttonStack.add(actions);
        buttonStack.add(teacherTools);
        composer.add(buttonStack, BorderLayout.SOUTH);
        add(composer, BorderLayout.SOUTH);

        back.setEnabled(false);
        submit.setEnabled(false);
        answer.setEnabled(false);
        answer.setVisible(false);
        withdraw.setEnabled(false);
        attach.setToolTipText("把图片添加到当前页，题目仍以右侧聊天为准");
        back.addActionListener(e -> {
            if (page >= 0) canvas.gotoPage(page);
        });
        submit.addActionListener(e -> {
            if (question == null || !accepting || withdrawn) return;
            if (expiredNow()) {
                expire();
                return;
            }
            String text = answer.getText().strip();
            if (text.isEmpty() || text.length() > 60) {
                status = "请输入 1 至 60 字";
                refreshHint();
                return;
            }
            send.accept(Operation.of("ANSWER", question, text, "student"));
            appendLine("我：" + text);
            answer.setText("");
            status = "已发送";
            refreshHint();
        });
        attach.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setFileFilter(new FileNameExtensionFilter(
                    "题目图片 (PNG / JPEG)", "png", "jpg", "jpeg"));
            if (chooser.showOpenDialog(attach) != JFileChooser.APPROVE_OPTION) return;
            try {
                attachImage(chooser.getSelectedFile());
            } catch (IOException | RuntimeException ex) {
                JOptionPane.showMessageDialog(attach,
                        "请检查图片格式和大小：" + ex.getMessage(),
                        "题目图片添加失败", JOptionPane.ERROR_MESSAGE);
            }
        });
        withdraw.addActionListener(e -> {
            if (!teacher || question == null || withdrawn) return;
            String id = question;
            send.accept(Operation.of("QUESTION_END", id, "{\"reason\":\"收回\"}", "teacher"));
            closeQuestion("教师已收回题目");
        });
    }

    void publish(int seconds) {
        int duration = Math.max(0, Math.min(3600, seconds));
        countdown.stop();
        teacher = true;
        question = UUID.randomUUID().toString();
        page = canvas.currentPage();
        answers = 0;
        deadline = duration == 0 ? 0 : System.currentTimeMillis() + duration * 1000L;
        accepting = true;
        withdrawn = false;
        status = "等待学生作答";
        header.setText("学生答案");
        conversation.setText("等待学生作答…\n");
        answer.setText("");
        answer.setVisible(false);
        answer.setEnabled(false);
        actions.setVisible(false);
        teacherTools.setVisible(true);
        attach.setEnabled(true);
        withdraw.setEnabled(true);
        publish.setText("再出题");
        String payload = OpJson.encode(Map.of(
                "page", page, "seconds", duration, "deadline", deadline));
        send.accept(Operation.of("QUESTION", question, payload, "teacher"));
        refreshHint();
        countdown.restart();
        showPanel();
    }

    void attachImage(File file) throws IOException {
        if (!teacher || question == null || !accepting || withdrawn) return;
        if (file.length() > 8 * 1024 * 1024) throw new IOException("图片不能超过 8 MB");
        canvas.addQuestionImage(file);
        status = "已添加题目图片";
        refreshHint();
    }

    boolean receive(Operation op, boolean teacher) {
        if ("QUESTION".equals(op.type())) {
            Map<String, String> payload = OpJson.decode(op.json());
            int target = OpJson.getInt(payload, "page", -1);
            if (!teacher && target >= 0) {
                this.teacher = false;
                question = op.figureId();
                page = target;
                answers = 0;
                deadline = OpJson.getLong(payload, "deadline", 0);
                withdrawn = false;
                canvas.followPage(page);
                header.setText("课堂答题");
                conversation.setText("请在第 " + (page + 1)
                        + " 页输入答案，提交后只有老师能看到。\n");
                answer.setText("");
                answer.setVisible(true);
                back.setEnabled(true);
                actions.setVisible(true);
                teacherTools.setVisible(false);
                if (expiredNow()) {
                    expire();
                } else {
                    accepting = true;
                    answer.setEnabled(true);
                    submit.setEnabled(true);
                    status = "答案仅老师可见";
                    refreshHint();
                    countdown.restart();
                }
                showPanel();
            }
            return true;
        }
        if ("QUESTION_END".equals(op.type())) {
            if (!teacher && question != null && question.equals(op.figureId()) && !withdrawn) {
                closeQuestion("教师已收回题目");
            }
            return true;
        }
        if (!"ANSWER".equals(op.type())) return false;
        if (!teacher || question == null || !question.equals(op.figureId())) return true;
        answers++;
        if (answers == 1) conversation.setText("");
        appendLine(displayName.apply(op.author()) + "：" + op.json());
        status = "已收到 " + answers + " 条回答";
        publish.setText("再出题 (" + answers + " 条)");
        refreshHint();
        return true;
    }

    private boolean expiredNow() {
        return deadline > 0 && System.currentTimeMillis() >= deadline;
    }

    private long remainingSeconds() {
        if (deadline <= 0) return 0;
        return Math.max(0, (deadline - System.currentTimeMillis() + 999) / 1000);
    }

    private void tick() {
        if (!accepting || withdrawn) return;
        if (expiredNow()) {
            expire();
            return;
        }
        refreshHint();
    }

    private void expire() {
        accepting = false;
        countdown.stop();
        answer.setEnabled(false);
        submit.setEnabled(false);
        attach.setEnabled(false);
        status = "答题时间已到";
        refreshHint();
    }

    private void closeQuestion(String message) {
        accepting = false;
        withdrawn = true;
        countdown.stop();
        answer.setEnabled(false);
        submit.setEnabled(false);
        attach.setEnabled(false);
        withdraw.setEnabled(false);
        status = message;
        appendLine(message + "。");
        refreshHint();
    }

    private void refreshHint() {
        if (question == null) return;
        String time = deadline <= 0 ? "不限时" : "剩余 " + remainingSeconds() + " 秒";
        hint.setText("第 " + (page + 1) + " 页 · " + time + " · " + status);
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
        countdown.stop();
        setVisible(false);
        if (getParent() != null) getParent().revalidate();
    }
}
