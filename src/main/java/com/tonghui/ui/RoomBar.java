package com.tonghui.ui;

import com.tonghui.contract.*;
import com.tonghui.net.SocketNetService;
import javax.swing.*;
import java.awt.*;
import java.net.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class RoomBar extends JPanel implements NetListener {
    record MemberItem(String id, String name) {
        @Override public String toString() {
            return name;
        }
    }

    private final MainFrame frame;
    final QuestionPanel questions;
    final JButton importSlides = new JButton("导入文件…");
    final JButton jump = new JButton("跳转…");
    private final List<Component> navigation = new ArrayList<>();
    final JLabel state = new JLabel();
    final JLabel permission = new JLabel("", SwingConstants.CENTER);
    private final JButton leave = new JButton();
    final JComboBox<String> addresses = new JComboBox<>();
    private List<String> hostIps = List.of();
    final JComboBox<MemberItem> members = new JComboBox<>();
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "room-io");
        t.setDaemon(true);
        return t;
    });
    private final CanvasListener outgoing = this::send;
    private SocketNetService net;
    private final JPanel teacherBar = new JPanel(new GridLayout(2, 1, 0, 2));
    private final Map<String, String> names = new LinkedHashMap<>();
    final JButton grant = new JButton("点名授权");
    final JButton revoke = new JButton("收回");
    final JButton everyone = new JButton("全员可画");
    final JButton teacherOnly = new JButton("仅教师");
    final JSpinner seconds = new JSpinner(new SpinnerNumberModel(60, 1, 3600, 1));
    final JSpinner questionSeconds = new JSpinner(new SpinnerNumberModel(60, 0, 3600, 10));
    private final List<String> ids = new ArrayList<>();
    private String pointed;
    private String selfId;
    private long expires;
    private String policy = "仅教师";
    private final Timer countdown = new Timer(200, e -> tick());
    private boolean hosting;
    private boolean connected;
    private String address;
    private String name;

    RoomBar(MainFrame frame) {
        super(new BorderLayout(10, 0));
        this.frame = frame;
        questions = new QuestionPanel(frame.canvas, this::send, this::displayName);
        frame.canvas.addPropertyChangeListener("currentPage", e -> {
            if (connected && hosting) {
                int current = frame.canvas.currentPage(), total = frame.canvas.pageCount();
                io.execute(() -> net.sendPage(current, total));
            }
        });
        importSlides.addActionListener(e -> frame.importFile(importSlides));
        jump.addActionListener(e -> {
            var picker = new JSpinner(new SpinnerNumberModel(frame.canvas.currentPage() + 1,
                    1, frame.canvas.pageCount(), 1));
            if (JOptionPane.showConfirmDialog(frame, picker, "跳转至课堂页",
                    JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                frame.canvas.gotoPage((Integer) picker.getValue() - 1);
            }
        });
        setVisible(false);
        setBackground(new Color(0xE6F4F1));
        setBorder(BorderFactory.createEmptyBorder(5, 14, 5, 12));
        state.setForeground(new Color(0x006B62));
        add(state);
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        controls.setOpaque(false);
        permission.setOpaque(true);
        permission.setVisible(false);
        permission.setPreferredSize(new Dimension(144, 26));
        controls.add(permission);
        addresses.setVisible(false);
        addresses.setToolTipText("教师 IPv4 地址，选择与学生在同一网络的地址");
        addresses.getAccessibleContext().setAccessibleName("教师 IP");
        controls.add(addresses);
        members.setPreferredSize(new Dimension(148, 26));
        members.getAccessibleContext().setAccessibleName("在线学生");
        controls.add(members);
        controls.add(leave);
        add(controls, BorderLayout.EAST);
        teacherBar.setOpaque(false);
        JPanel permissionRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        permissionRow.setOpaque(false);
        permissionRow.add(teacherOnly);
        permissionRow.add(everyone);
        permissionRow.add(new JLabel("点名时长"));
        permissionRow.add(seconds);
        permissionRow.add(new JLabel("秒"));
        permissionRow.add(grant);
        permissionRow.add(revoke);
        teacherBar.add(permissionRow);
        JPanel questionRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        questionRow.setOpaque(false);
        questionRow.add(new JLabel("答题时长"));
        questionRow.add(questionSeconds);
        questionRow.add(new JLabel("秒（0 为不限时）"));
        questionSeconds.setToolTipText("学生答题时长，0 表示不限时");
        questionRow.add(questions.publish);
        questionRow.add(questions.withdraw);
        teacherBar.add(questionRow);
        teacherBar.setVisible(false);
        add(teacherBar, BorderLayout.SOUTH);
        grant.setEnabled(false);
        revoke.setEnabled(false);
        members.addActionListener(e -> refreshMemberActions());
        questions.publish.addActionListener(e -> {
            if (!hosting || !connected) return;
            try {
                questionSeconds.commitEdit();
            } catch (java.text.ParseException invalid) {
                JOptionPane.showMessageDialog(this, "答题时长为 0 至 3600 秒");
                return;
            }
            questions.publish((Integer) questionSeconds.getValue());
        });
        teacherOnly.addActionListener(e -> io.execute(() -> net.setAllCanDraw(false)));
        everyone.addActionListener(e -> io.execute(() -> net.setAllCanDraw(true)));
        revoke.addActionListener(e -> {
            if (!hosting || !connected) return;
            if (pointed == null) {
                JOptionPane.showMessageDialog(this, "当前没有已点名授权可以收回。",
                        "收回", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            recall();
        });
        grant.addActionListener(e -> {
            String id = selectedId();
            if (id == null && !ids.isEmpty()) id = ids.get(0);
            if (id == null) {
                JOptionPane.showMessageDialog(this,
                        "当前没有在线学生。请先让学生在另一台设备或窗口加入课堂。",
                        "点名授权", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            try {
                seconds.commitEdit();
            } catch (java.text.ParseException invalid) {
                JOptionPane.showMessageDialog(this, "点名时长为 1 至 3600 秒");
                return;
            }
            long ttl = (Integer) seconds.getValue() * 1000L;
            String studentId = id;
            io.execute(() -> net.sendAuth(studentId, ttl));
        });
        leave.addActionListener(e -> {
            if (confirmLeave()) disconnect();
        });
    }

    @Override public void onPageChange(int page) {
        if (!hosting) ui(() -> frame.canvas.followPage(page));
    }

    static void prompt(MainFrame parent, boolean host) {
        JPanel fields = new JPanel(new GridLayout(0, 2, 8, 10));
        JTextField nickname = new JTextField("同学", 16);
        JTextField ip = new JTextField("127.0.0.1");
        JTextField port = new JTextField("9527");
        if (!host) {
            fields.add(new JLabel("昵称"));
            fields.add(nickname);
            fields.add(new JLabel("教师 IPv4 地址"));
            fields.add(ip);
        }
        fields.add(new JLabel("端口"));
        fields.add(port);
        String title = host ? "创建课堂" : "加入课堂";
        while (JOptionPane.showConfirmDialog(parent, fields, title + "（新窗口）",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            String user = nickname.getText().strip();
            String target = ip.getText().strip();
            String value = port.getText().strip();
            if (!value.matches("[0-9]{1,5}") || Integer.parseInt(value) < 1 || Integer.parseInt(value) > 65535) {
                JOptionPane.showMessageDialog(parent, "端口应为 1 至 65535 的整数");
            } else if (!validIp(target)) {
                JOptionPane.showMessageDialog(parent, "请输入正确的 IPv4 地址");
            } else if (user.isBlank() || user.length() > 20 || user.matches(".*[<>,()].*")) {
                JOptionPane.showMessageDialog(parent, "昵称限 1 至 20 个字符，不能包含 < > , ( )");
            } else {
                MainFrame window = new MainFrame();
                window.room.start(host, user, target, Integer.parseInt(value));
                window.setVisible(true);
                return;
            }
        }
    }

    static boolean validIp(String value) {
        String[] parts = value.split("[.]", -1);
        if (parts.length != 4) return false;
        for (String part : parts) {
            if (!part.matches("[0-9]{1,3}") || Integer.parseInt(part) > 255) return false;
        }
        return true;
    }

    static List<String> localIps() {
        record Candidate(Inet4Address ip, boolean virtual) {}
        List<Candidate> found = new ArrayList<>();
        try {
            var interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface nic = interfaces.nextElement();
                if (!nic.isUp() || nic.isLoopback()) continue;
                String label = (nic.getName() + " " + nic.getDisplayName()).toLowerCase(java.util.Locale.ROOT);
                boolean virtual = nic.isVirtual() || label.matches(".*(vmware|virtual|vbox|hyper-v|docker|vpn|wsl).*");
                nic.inetAddresses().filter(a -> a instanceof Inet4Address && !a.isLoopbackAddress()
                        && !a.isLinkLocalAddress() && !a.isAnyLocalAddress() && !a.isMulticastAddress())
                        .forEach(a -> found.add(new Candidate((Inet4Address) a, virtual)));
            }
        } catch (SocketException ignored) {
            // A network adapter may disappear during enumeration.
        }
        return found.stream().sorted(Comparator.comparing(Candidate::virtual)
                        .thenComparing(c -> !c.ip().isSiteLocalAddress())).map(Candidate::ip)
                .map(InetAddress::getHostAddress).distinct().toList();
    }

    void start(boolean host, String user, String ip, int port) {
        hosting = host;
        name = host ? "教师" : user;
        address = host ? "端口 " + port : ip + ":" + port;
        net = new SocketNetService(user, host ? "TEACHER" : "STUDENT");
        net.addListener(this);
        frame.setDrawingEnabled(false);
        frame.setTitle("同绘课堂 · 课堂 · " + name);
        state.setText(host ? "正在创建课堂…" : "正在连接 " + address);
        leave.setText("取消");
        setVisible(true);
        io.execute(() -> {
            if (host) {
                hostIps = localIps();
                net.host(port);
            } else {
                net.join(ip, port);
            }
        });
    }

    private void send(Operation op) {
        if (connected) io.execute(() -> net.send(op));
    }

    private void ui(Runnable task) {
        SwingUtilities.invokeLater(() -> {
            if (!io.isShutdown()) task.run();
        });
    }

    @Override public void onRemoteOperation(Operation op) {
        ui(() -> {
            if (!questions.receive(op, hosting)) frame.canvas.applyRemote(op);
        });
    }

    @Override public void onMemberList(List<String> people) {
        ui(() -> {
            String selected = selectedId();
            members.removeAllItems();
            ids.clear();
            names.clear();
            // B sends the teacher first, then "nickname(internalId,role)".
            members.addItem(new MemberItem(null,
                    "在线学生  ·  " + Math.max(0, people.size() - 1) + " 人"));
            for (int i = 1; i < people.size(); i++) {
                String person = people.get(i);
                int start = person.lastIndexOf('(');
                int end = person.lastIndexOf(',');
                if (start < 0 || end <= start) continue;
                String id = person.substring(start + 1, end);
                String nickname = person.substring(0, start).trim();
                if (nickname.isEmpty()) nickname = "学生";
                ids.add(id);
                names.put(id, nickname);
                members.addItem(new MemberItem(id, nickname));
            }
            members.setSelectedIndex(ids.indexOf(selected) + 1);
            if (selectedId() == null && !ids.isEmpty()) {
                members.setSelectedIndex(1);
            }
            refreshMemberActions();
            if (hosting && pointed != null && !ids.contains(pointed)) recall();
        });
    }

    @Override public void onConnectionState(ConnectionState value) {
        ui(() -> {
            switch (value) {
                case HOSTING, CONNECTED -> {
                    connected = true;
                    Container footer = frame.mode.getParent();
                    if (hosting) {
                        footer.add(jump);
                        footer.add(importSlides);
                    } else {
                        for (Component control : footer.getComponents()) {
                            if (control instanceof JButton) {
                                navigation.add(control);
                                control.setVisible(false);
                            }
                        }
                    }
                    footer.revalidate();
                    if (!hosting) {
                        remove(teacherBar);
                        revalidate();
                    }
                    if (hosting) {
                        teacherBar.setVisible(true);
                        for (String ip : hostIps) addresses.addItem("IP  " + ip);
                        if (hostIps.isEmpty()) addresses.addItem("未检测到局域网 IP");
                        addresses.setVisible(true);
                    }
                    frame.mode.setText("课堂教学");
                    frame.canvas.addListener(outgoing);
                    leave.setText(hosting ? "结束课堂" : "退出课堂");
                    refreshPermission();
                }
                case DISCONNECTED -> finish("连接已断开，画面已保留在本地");
                case ERROR -> finish(hosting ? "创建失败，请检查端口是否被占用" : "连接失败，请检查教师地址及端口");
                default -> { }
            }
        });
    }

    int online() { return connected ? ids.size() + 1 : 0; }

    String selectedId() {
        int index = members.getSelectedIndex() - 1;
        return index < 0 || index >= ids.size() ? null : ids.get(index);
    }

    private void recall() {
        String id = pointed;
        if (id != null && hosting && connected) io.execute(() -> net.sendRevoke(id));
    }

    private void tick() {
        if (System.currentTimeMillis() >= expires) {
            countdown.stop();
            recall();
        }
        refreshPermission();
    }

    private void refreshPermission() {
        if (!connected) return;
        boolean draw = net.canDrawLocal();
        if (frame.canvas.isEditable() != draw) frame.setDrawingEnabled(draw);
        String label = hosting ? policy : (draw ? "可绘制" : "只读");
        if (pointed != null && (hosting || pointed.equals(selfId))) {
            long left = Math.max(0, expires - System.currentTimeMillis() + 999) / 1000;
            label = (hosting ? "已点名 " + displayName(pointed) : draw ? "可绘制" : "只读")
                    + "  " + left + " 秒";
        }
        state.setText(name + "    " + address);
        state.setToolTipText(state.getText());
        permission.setText(label);
        permission.setVisible(true);
        permission.setBackground(new Color(draw ? 0x006B62 : 0x72521B));
        permission.setForeground(Color.WHITE);
        refreshMemberActions();
    }

    private void refreshMemberActions() {
        boolean active = hosting && connected;
        grant.setEnabled(active);
        revoke.setEnabled(active);
    }

    private String displayName(String id) {
        return names.getOrDefault(id, "学生");
    }

    @Override public void onSelfIdentity(String id, String role) {
        if (!hosting) ui(() -> selfId = id);
    }

    @Override public void onModeChange(String mode) {
        ui(() -> {
            if (!"POINTED".equals(mode)) {
                pointed = null;
                countdown.stop();
            }
            policy = "ALL_CAN_DRAW".equals(mode) ? "全员可画" : "仅教师";
            refreshPermission();
        });
    }

    @Override public void onAuthGrant(String id, long ttl) {
        ui(() -> {
            pointed = id;
            expires = System.currentTimeMillis() + ttl;
            countdown.restart();
            refreshPermission();
        });
    }

    @Override public void onAuthRevoke(String id) {
        ui(() -> {
            pointed = null;
            countdown.stop();
            refreshPermission();
        });
    }
    @Override public void onError(String message) { ui(() -> state.setText("提示：" + message)); }

    boolean confirmLeave() {
        return !connected || !hosting || JOptionPane.showConfirmDialog(frame,
                "结束课堂后，所有学生将断开连接。确定结束吗？", "结束课堂",
                JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
    }

    void disconnect() {
        finish(null);
        setVisible(false);
    }

    private void finish(String message) {
        if (net == null || io.isShutdown()) return;
        connected = false;
        permission.setVisible(false);
        for (Component control : navigation) control.setVisible(true);
        jump.setVisible(false);
        importSlides.setVisible(false);
        questions.hidePanel();
        countdown.stop();
        teacherBar.setVisible(false);
        grant.setEnabled(false);
        revoke.setEnabled(false);
        frame.mode.setText("本地白板");
        frame.canvas.removeListener(outgoing);
        io.execute(net::leave);
        io.shutdown();
        frame.setDrawingEnabled(true);
        frame.setTitle("同绘课堂 · 本地白板");
        if (message != null) {
            state.setText(message);
            members.setVisible(false);
            addresses.setVisible(false);
            leave.setText("知道了");
        }
    }
}
