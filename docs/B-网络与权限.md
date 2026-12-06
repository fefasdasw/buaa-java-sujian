# B 部分：网络与权限（NetService）

> 三人接力第 2 棒（B：胡翔宇）。对应 P2 网络通信与同步 + P3 角色权限与点名授权。
> 代码位于 `src/main/java/com/tonghui/`，纯 JDK 17、零第三方依赖，不依赖 JHotDraw。

## 一、包结构

```
src/main/java/com/tonghui/contract/   第 0 步冻结契约（A/B/C 共用）
  CanvasService / CanvasListener / Operation(record)
  NetService / NetListener / Role / Mode / ConnectionState
src/main/java/com/tonghui/net/        B 实现
  SocketNetService   对外入口（host=服务端 / join=客户端）
  TeachingServer     服务端：成员/排序广播/授权/翻页/断线
  TeachingClient     客户端：握手/回放/上行/断线
  WireProtocol / MessageType / Message   二进制帧协议（无 JSON 库）
  AuthToken / PermissionPolicy           授权令牌与权限裁决（服务端强校验）
  ListenerHub        事件分发
  MockNetService     内存 Mock，供 C 先搭界面
src/test/java/com/tonghui/net/IntegrationTest.java   端到端自测（29 项断言，纯 main 可直接跑）
```

## 二、如何被 A / C 使用

- A 的画布：`canvas.addListener(op -> net.send(op));`（本地操作交给 B 上行/广播）
- C 的界面：
  ```java
  SocketNetService net = new SocketNetService("老师", "TEACHER");
  net.addListener(listener);   // onRemoteOperation→canvas.applyRemote；onModeChange/onAuthGrant→canvas.setEditable...
  net.host(8888);              // 学生端： net.join(host, 8888)
  net.sendAuth(studentId, 60_000);  // 点名授权
  net.sendRevoke(studentId);        // 撤销
  net.setAllCanDraw(true);          // 全员可画
  net.sendPage(page, total);        // 翻页
  ```
- 回调在网络线程，更新 Swing 请 `SwingUtilities.invokeLater(...)`。

## 三、构建与自测

```powershell
# 仅编译 B（不依赖 JHotDraw，纯 JDK 17）
javac -encoding UTF-8 -d out-b/classes (Get-ChildItem src/main/java/com -Recurse -Filter *.java).FullName
# 运行端到端自测（单 JVM 起 1 教师 + 3 学生真实 Socket）
java -cp out-b/classes com.tonghui.net.IntegrationTest   # 期望 PASS=29 FAIL=0
```

## 四、要点

- 排序一致性：seq 分配 + 广播在服务端同一把锁内完成，各端顺序一致。
- 服务端强校验：学生每次提交 OP 由 `PermissionPolicy.canSubmit` 裁决；客户端只读仅为 UI 辅助。
- 中途加入：WELCOME 携带完整历史回放重建。
- 契约 v1.1 以 default 方法向后兼容扩展（onPageChange/onError/onConnectionState、sendRevoke/setAllCanDraw/sendPage）。
- 详细协议与时序见随附文档（协议消息表、点名授权时序图、线程模型）。
