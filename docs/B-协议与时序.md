# 素笺 B 部分 · 网络协议与时序

## 1. 角色与拓扑

```
                ┌───────────────────────────────┐
                │  教师端进程（host）             │
                │  SocketNetService(host)        │
                │  └ TeachingServer              │
                │       ├─ clients: S1,S2,S3 ... │
                │       ├─ history[] 权威操作史    │
                │       ├─ seq 全局序号            │
                │       └─ 授权令牌/模式/当前页     │
                └───────────────┬───────────────┘
        TCP(明文, 内网)          │ 每学生一条 Socket
        ┌───────────────────────┼───────────────────────┐
   ┌────▼─────┐            ┌────▼─────┐            ┌────▼─────┐
   │ 学生端 S1 │            │ 学生端 S2 │            │ 学生端 S3 │
   │ Teaching │            │ Teaching │            │ Teaching │
   │ Client   │            │ Client   │            │ Client   │
   └──────────┘            └──────────┘            └──────────┘
```

教师端即服务端宿主（单进程既有画布又有 `TeachingServer`）；学生端纯客户端。

## 2. 帧格式

每帧：`1 字节 type + 字段序列`。字符串统一 `int32 长度(-1 表示 null) + UTF-8 字节`；数值 `int32/int64`。

| type | 方向 | 字段 |
| --- | --- | --- |
| HELLO | C→S | a=id?, b=name, c=role |
| WELCOME | S→C | a=assignedId, b=role, mode, page(int), num1=lastSeq(long), history[Operation], members[String] |
| MEMBER_LIST | S→all | members[String] |
| OP | 双向 | op: {type,figureId,json,author,seq} |
| AUTH_GRANT | S→all | a=studentId, num1=ttlMs(long), b=token |
| AUTH_REVOKE | S→all | a=studentId |
| MODE | S→all | mode |
| PAGE | S→all | page(int), num1=totalPages(int) |
| ERROR | S→C | a=message |
| PING / PONG | 双向 | 空 |
| LEAVE / BYE | C→S | a=id |

## 3. 连接与中途加入时序

```
学生                        服务端(教师)
 │  ── HELLO(name,role) ─────────────▶ │  读握手，分配 id=S1，登记
 │  ◀─ WELCOME(id,mode,page,seq,       │  快照：完整 history + members
 │        history[],members[]) ─────── │
 │  ◀─ MEMBER_LIST(全体广播) ────────── │
 │  (启动读线程)                        │
```

- 中途加入：`WELCOME.history` 为该时刻**全量历史**，客户端逐条 `onRemoteOperation` 回放即重建，天然一致。
- `WELCOME.lastSeq` 供后续增量衔接/乱序检测。

## 4. 教师操作（本地画 → 广播）

```
教师画布 --本地操作--> CanvasListener.onLocalOperation(op)
   → NetService.send(op) → TeachingServer.submitTeacherOp
   → [锁内] seq++, history.add, 广播 OP 给所有学生
教师画布本身已本地应用，不回显，避免重复。
```

## 5. 学生操作（授权后画 → 上行 → 强校验 → 广播）

```
学生画布 --本地操作--> NetService.send(op)
   → TeachingClient.submitOp：先本地预判 canDraw（UI 辅助）
       ├─ 否 → onError("无批注权限")，丢弃
       └─ 是 → 上行 OP(author=S1)
服务端 TeachingServer.handleSubmit：
   PermissionPolicy.canSubmit(role,mode,token)  ← 服务端强校验（唯一权威）
       ├─ 否 → 回 ERROR("无批注权限：模式=…")，不广播
       └─ 是 → author 强制为连接真实身份(防伪造)
               → [锁内] seq++, history.add
               → 广播给"除发起者外"的全体学生
               → hub.remoteOp 给教师画布（教师不在 clients 中）
```

## 6. 点名授权 / 撤销 / 全员可画

```
教师点"点名 S1"  → sendAuth(S1, ttlMs)
   → 服务端生成 token(studentId,token,exp)，mode=POINTED
   → 广播 AUTH_GRANT(S1,ttl,token) + MODE(POINTED)
   → 全体学生 onAuthGrant / onModeChange；被点名者切可编辑，其余只读

教师点"撤销"     → sendRevoke(S1) → activeToken=null, mode=TEACHER_ONLY
   → 广播 AUTH_REVOKE + MODE → 全部回到只读

教师点"全员可画"  → setAllCanDraw(true) → mode=ALL_CAN_DRAW
   → 广播 MODE → 全体可编辑；再点关闭回到 TEACHER_ONLY
```

> 客户端 `setEditable` 只是 UI 层；即使恶意客户端绕过，服务端 `PermissionPolicy` 仍拒绝其操作（见自测用例 [3]）。

## 7. 翻页

```
教师翻页 → sendPage(page,total) → 服务端广播 PAGE → 各端 onPageChange(page)
（每页批注内容仍由画布按页 Drawing 保存，B 只负责把"当前页"同步一致。）
```

## 8. 断线 / 连接失败

- 学生读线程 `readMessage` 返回 null / 抛 `IOException` → `onConnectionState(DISCONNECTED)` + `onError("与课堂的连接已断开")`。
- 服务端 `removeClient`：移出 clients、关闭 socket、广播新 `MEMBER_LIST`。
- 连接失败（`join` 超时 5s）：`onConnectionState(ERROR)` + `onError("加入课堂失败: …")`。
- 主动离开：客户端先发 `LEAVE` 再关 socket（服务端据此正常清理，不误报断线错误）。

## 9. 线程模型

| 线程 | 职责 |
| --- | --- |
| `net-accept` | 服务端 accept 新连接 |
| `net-client`(池) | 每个新连接一次 `register` |
| `net-reader-<id>` | 每连接一个读线程，解析消息 |
| `net-reader-client` | 学生端读线程 |
| 调用线程 | `send/sendAuth/...` 由 A/C 线程调用，写操作用 `writeLock`/`clients` 同步 |

一致性与线程安全：`seq/history/clients/mode/token/page` 均在同一把 `lock` 内读写；广播在锁内完成以保证各端顺序一致；单连接写操作 `synchronized(client)`，避免多线程交叉写坏帧。
