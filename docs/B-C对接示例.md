# C 端对接示例（B → C）

> 面向 C（界面与教学整合）的最短接线指南。B 只依赖契约 `com.tonghui.contract`，C 面向 `NetService` / `NetListener` 编程即可。

## 0. 依赖方式（二选一）

- **源码**：把 `part-B-network/src/main/java/com/tonghui/` 拷进工程（若团队包名为 `com.sujian`，全局改名即可）。
- **Jar**：把 `part-B-network/out/sujian-net.jar` 加进 C 的 classpath（含 `contract` + `net` 全部类，纯 JDK 17）。

## 1. 回调在线程上的注意

`NetListener` 的回调由**网络读线程**触发，不是 Swing 的 EDT。更新界面/画布务必切回 EDT：

```java
NetListener listener = new NetListener() {
    public void onRemoteOperation(Operation op) {
        SwingUtilities.invokeLater(() -> canvas.applyRemote(op));   // 切 EDT
    }
    public void onAuthGrant(String id, long ttl) {
        SwingUtilities.invokeLater(() -> authLabel.setText("已授权：" + id));
    }
    public void onAuthRevoke(String id) { /* 刷新 UI */ }
    public void onMemberList(java.util.List<String> m) {
        SwingUtilities.invokeLater(() -> studentListModel.replaceAll(m));
    }
    public void onModeChange(String mode) {
        SwingUtilities.invokeLater(() -> refreshEditable(mode));
    }
    public void onPageChange(int page) { /* 切到第 page 页 */ }
    public void onError(String msg) {
        SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame, msg, "提示", JOptionPane.WARNING_MESSAGE));
    }
    public void onConnectionState(ConnectionState s) {
        SwingUtilities.invokeLater(() -> statusLabel.setText(s.name()));
    }
    public void onSelfIdentity(String id, String role) { /* 显示"我：id" */ }
};
```

## 2. 教师端（建课堂 + 控制）

```java
SocketNetService net = new SocketNetService(yourName, "TEACHER");
net.addListener(listener);
net.host(8888);                       // 失败时回调 onError + onConnectionState(ERROR)

// 画布把本地操作交给 B（A 的画布产生"本地操作"时回调）：
canvas.addListener(op -> net.send(op));

// 课堂控制栏按钮：
pointButton.addActionListener(e -> net.sendAuth(selectedStudentId, 60_000)); // 点名授权 60s
revokeButton.addActionListener(e -> net.sendRevoke(selectedStudentId));        // 撤销
allCanDrawCheck.addActionListener(e -> net.setAllCanDraw(allCanDrawCheck.isSelected())); // 全员可画
prevButton.addActionListener(e -> { canvas.gotoPage(cur - 1); net.sendPage(cur - 1, total); }); // 翻页
nextButton.addActionListener(e -> { canvas.gotoPage(cur + 1); net.sendPage(cur + 1, total); });
```

> 点名授权是"临时授权"：到期（ttlMs）或教师撤销后自动回到只读。教师端本身恒可画。

## 3. 学生端（加入 + 只读/可批注联动）

```java
SocketNetService net = new SocketNetService(yourName, "STUDENT");
net.addListener(listener);
net.join(hostIp, 8888);               // 失败时回调 onError("加入课堂失败: ...")

canvas.addListener(op -> net.send(op));   // 仅在被授权时 B 才会真正上行（否则 onError 并丢弃）

// 权限联动：根据模式 + 是否被点名，切换画布可编辑性
void refreshEditable(String mode, boolean amIPointed) {
    boolean editable =
        "ALL_CAN_DRAW".equals(mode) || amIPointed;
    canvas.setEditable(editable);
}
```

## 4. 没接真实网络前：用 MockNetService 先搭界面

```java
NetService net = new MockNetService();   // 与 SocketNetService 同一接口
net.addListener(listener);

// 手动注入"远端事件"调试界面：
mock.simulateRemoteOperation(Operation.of("ADD", "f1", "{}", "S1"));
mock.simulateMemberList(java.util.List.of("教师(主持)", "李同学(S1,学生)"));
mock.simulateError("演示：无批注权限");
```

界面搭好后，把 `new MockNetService()` 换成 `new SocketNetService(...)` 即可，无需改界面代码。

## 5. 状态机速查

| 场景 | 教师操作 | 学生收到 | 学生可画 |
| --- | --- | --- | --- |
| 初始 | — | MODE(TEACHER_ONLY) | 否 |
| 点名 | sendAuth(S1,ttl) | AUTH_GRANT + MODE(POINTED) | S1 是，其余否 |
| 撤销 | sendRevoke(S1) | AUTH_REVOKE + MODE(TEACHER_ONLY) | 否 |
| 全员可画 | setAllCanDraw(true) | MODE(ALL_CAN_DRAW) | 是 |
| 翻页 | sendPage(p,total) | PAGE(p) | — |
| 断线 | — | onConnectionState(DISCONNECTED)+onError | 否 |
