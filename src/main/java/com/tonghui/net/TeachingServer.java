package com.tonghui.net;

import com.tonghui.canvas.OpJson;
import com.tonghui.contract.ConnectionState;
import com.tonghui.contract.Mode;
import com.tonghui.contract.Operation;
import com.tonghui.contract.Role;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 教师端（课堂服务端）。
 * 职责：接受学生连接、维护在线成员、维护权威操作历史与全局序号、
 * 统一排序后广播、中途加入快照回放、点名授权令牌强校验、翻页/模式广播、断线清理。
 * <p>
 * 排序保证：所有 Operation 的 seq 分配与广播都在 {@link #lock} 内完成，
 * 因此各客户端收到的 op 顺序一致（单连接 TCP 保序 + 广播顺序一致）。
 */
final class TeachingServer {

    private final int requestedPort;
    private final ListenerHub hub;

    private ServerSocket serverSocket;
    private Thread acceptThread;
    private final ExecutorService pool = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "net-client");
        t.setDaemon(true);
        return t;
    });

    /** 保护 seq / history / clients / mode / token / page 的一致性。 */
    private final Object lock = new Object();
    private final Map<String, ClientConn> clients = new LinkedHashMap<>();
    private final List<Operation> history = new ArrayList<>();
    private long seq = 0;
    private Mode mode = Mode.TEACHER_ONLY;
    private volatile String questionId;
    private volatile long questionDeadline;
    private int currentPage = 0;
    private int totalPages = 1;
    private AuthToken activeToken = null;
    private volatile boolean running = false;
    private int idSeq = 0;

    TeachingServer(int port, ListenerHub hub) {
        this.requestedPort = port;
        this.hub = hub;
    }

    int port() {
        return serverSocket != null ? serverSocket.getLocalPort() : requestedPort;
    }

    void start() throws IOException {
        ServerSocket ss = new ServerSocket();
        ss.setReuseAddress(true);
        ss.bind(new InetSocketAddress(requestedPort));
        this.serverSocket = ss;
        this.running = true;
        hub.state(ConnectionState.HOSTING);
        acceptThread = new Thread(this::acceptLoop, "net-accept");
        acceptThread.setDaemon(true);
        acceptThread.start();

        List<String> initial = new ArrayList<>();
        initial.add("教师(主持)");
        hub.members(initial);
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket s = serverSocket.accept();
                s.setTcpNoDelay(true);
                pool.submit(() -> register(s));
            } catch (IOException e) {
                if (running) {
                    hub.error("服务端接收连接失败: " + e.getMessage());
                }
                break;
            }
        }
    }

    private void register(Socket s) {
        ClientConn c = new ClientConn(s);
        try {
            c.in = new DataInputStream(new BufferedInputStream(s.getInputStream()));
            c.out = new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
            Message hello = WireProtocol.readMessage(c.in);
            if (hello == null || hello.type != MessageType.HELLO) {
                c.close();
                return;
            }
            c.name = (hello.b == null || hello.b.isBlank()) ? "学生" : hello.b.trim();
            c.role = Role.parse(hello.c);

            List<String> members;
            Message welcome = Message.of(MessageType.WELCOME);
            synchronized (lock) {
                c.id = (hello.a != null && !hello.a.isBlank()) ? hello.a.trim() : nextId();
                while (clients.containsKey(c.id)) {
                    c.id = nextId();
                }
                clients.put(c.id, c);

                welcome.a = c.id;
                welcome.b = c.role.name();
                welcome.mode = mode.name();
                welcome.page = currentPage;
                welcome.num1 = seq;
                welcome.history = new ArrayList<>(history);
                welcome.members = memberListLocked();
                writeLocked(c, welcome);

                Message ml = Message.of(MessageType.MEMBER_LIST);
                ml.members = memberListLocked();
                broadcastLocked(ml);
                members = ml.members;
            }

            hub.identity(c.id, c.role.name());
            hub.members(members);

            c.readerThread = new Thread(() -> readLoop(c), "net-reader-" + c.id);
            c.readerThread.setDaemon(true);
            c.readerThread.start();
        } catch (Exception e) {
            c.close();
            removeClient(c);
        }
    }

    private void readLoop(ClientConn c) {
        try {
            while (running && !c.closed) {
                Message m = WireProtocol.readMessage(c.in);
                if (m == null) {
                    break;
                }
                switch (m.type) {
                    case OP -> handleSubmit(c, m.op);
                    case PING -> {
                        Message pong = Message.of(MessageType.PONG);
                        writeLocked(c, pong);
                    }
                    case LEAVE -> {
                        removeClient(c);
                        return;
                    }
                    default -> {
                        // 学生端不应发送授权/翻页等控制消息，忽略
                    }
                }
            }
        } catch (IOException e) {
            // 连接异常/断开，交由 finally 清理
        } finally {
            removeClient(c);
        }
    }

    /** 处理学生提交的操作：服务端强校验权限，通过后盖章广播，否则回错误。 */
    private void handleSubmit(ClientConn c, Operation op) {
        if (op == null) {
            return;
        }
        if ("QUESTION".equals(op.type()) || "QUESTION_END".equals(op.type())) return;
        if ("ANSWER".equals(op.type())) {
            String text = op.json();
            String rejection = null;
            synchronized (lock) {
                if (questionId == null || !questionId.equals(op.figureId())) {
                    rejection = "题目已更新或已收回，请刷新后重试";
                } else if (questionDeadline > 0 && System.currentTimeMillis() > questionDeadline) {
                    rejection = "答题时间已到，不能再提交";
                } else if (text == null || text.isBlank() || text.length() > 60) {
                    rejection = "答案需为 1 至 60 字";
                }
            }
            if (rejection != null) {
                Message error = Message.of(MessageType.ERROR);
                error.a = rejection;
                writeLocked(c, error);
                return;
            }
            hub.remoteOp(new Operation("ANSWER", op.figureId(), text.strip(), c.id, 0));
            return;
        }
        long now = System.currentTimeMillis();
        boolean ok;
        Mode curMode;
        synchronized (lock) {
            curMode = mode;
            ok = PermissionPolicy.canSubmit(c.role, c.id, mode, activeToken, now);
        }
        if (!ok) {
            Message err = Message.of(MessageType.ERROR);
            err.a = "无批注权限：当前模式=" + curMode + "，未获得点名授权";
            writeLocked(c, err);
            return;
        }
        // 强制以连接真实身份为 author，防伪造
        Operation secured = new Operation(op.type(), op.figureId(), op.json(), c.id, 0);
        publish(secured, c.id);
    }

    /** 教师端本机操作：直接盖章并广播给所有学生（教师画布已本地应用，不回显）。 */
    void submitTeacherOp(Operation op) {
        if (op == null) {
            return;
        }
        if ("QUESTION".equals(op.type())) {
            long now = System.currentTimeMillis();
            long deadline = questionDeadline(op.json());
            if (deadline > 0) {
                deadline = Math.max(now, Math.min(deadline, now + 3_600_000L));
            }
            synchronized (lock) {
                questionId = op.figureId();
                questionDeadline = deadline;
            }
        } else if ("QUESTION_END".equals(op.type())) {
            synchronized (lock) {
                if (questionId != null
                        && (op.figureId() == null || questionId.equals(op.figureId()))) {
                    questionId = null;
                    questionDeadline = 0;
                }
            }
        }
        Operation secured = new Operation(op.type(), op.figureId(), op.json(), "teacher", 0);
        publish(secured, null);
    }

    private static long questionDeadline(String json) {
        try {
            return OpJson.getLong(OpJson.decode(json), "deadline", 0);
        } catch (RuntimeException invalid) {
            return 0;
        }
    }

    /**
     * 统一序号分配 + 记入历史 + 广播。
     *
     * @param excludeId 需要排除的连接 id（学生提交时排除其本人，避免重复应用）；教师操作传 null
     */
    private void publish(Operation op, String excludeId) {
        Operation seqOp;
        synchronized (lock) {
            seqOp = op.withSeq(++seq);
            history.add(seqOp);
            Message bm = Message.of(MessageType.OP);
            bm.op = seqOp;
            for (ClientConn c : new ArrayList<>(clients.values())) {
                if (excludeId != null && c.id.equals(excludeId)) {
                    continue;
                }
                writeLocked(c, bm);
            }
        }
        if (excludeId != null) {
            // 学生提交的操作：同步给教师端画布（教师是服务端宿主，不在 clients 中）
            hub.remoteOp(seqOp);
        }
    }

    void grantAuth(String studentId, long ttlMs) {
        long ttl = Math.max(0, ttlMs);
        Message ag = Message.of(MessageType.AUTH_GRANT);
        Message md = Message.of(MessageType.MODE);
        Mode newMode;
        synchronized (lock) {
            activeToken = new AuthToken(studentId, UUID.randomUUID().toString(),
                    System.currentTimeMillis() + ttl);
            mode = Mode.POINTED;
            newMode = mode;
            ag.a = studentId;
            ag.num1 = ttl;
            ag.b = activeToken.token;
            broadcastLocked(ag);
            md.mode = mode.name();
            broadcastLocked(md);
        }
        hub.authGrant(studentId, ttl);
        hub.mode(newMode.name());
    }

    void revokeAuth(String studentId) {
        Message ar = Message.of(MessageType.AUTH_REVOKE);
        Message md = Message.of(MessageType.MODE);
        Mode newMode;
        synchronized (lock) {
            if (activeToken != null && activeToken.studentId != null
                    && activeToken.studentId.equals(studentId)) {
                activeToken = null;
            }
            if (mode == Mode.POINTED) {
                mode = Mode.TEACHER_ONLY;
            }
            newMode = mode;
            ar.a = studentId;
            broadcastLocked(ar);
            md.mode = mode.name();
            broadcastLocked(md);
        }
        hub.authRevoke(studentId);
        hub.mode(newMode.name());
    }

    void setAllCanDraw(boolean all) {
        Message md = Message.of(MessageType.MODE);
        Mode newMode;
        synchronized (lock) {
            mode = all ? Mode.ALL_CAN_DRAW : Mode.TEACHER_ONLY;
            if (!all) {
                activeToken = null;
            }
            newMode = mode;
            md.mode = mode.name();
            broadcastLocked(md);
        }
        hub.mode(newMode.name());
    }

    void changePage(int page, int total) {
        Message pg = Message.of(MessageType.PAGE);
        synchronized (lock) {
            currentPage = page;
            if (total > 0) {
                totalPages = total;
            }
            pg.page = page;
            pg.num1 = totalPages;
            broadcastLocked(pg);
        }
        hub.page(page);
    }

    void stop() {
        running = false;
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
        }
        synchronized (lock) {
            for (ClientConn c : clients.values()) {
                c.close();
            }
            clients.clear();
        }
        pool.shutdownNow();
        hub.state(ConnectionState.DISCONNECTED);
    }

    private void removeClient(ClientConn c) {
        boolean removed = false;
        List<String> members = null;
        synchronized (lock) {
            if (c.id != null && clients.get(c.id) == c) {
                clients.remove(c.id);
                removed = true;
            }
            c.close();
            if (removed) {
                Message ml = Message.of(MessageType.MEMBER_LIST);
                ml.members = memberListLocked();
                broadcastLocked(ml);
                members = ml.members;
            }
        }
        if (removed && members != null) {
            hub.members(members);
        }
    }

    private List<String> memberListLocked() {
        List<String> r = new ArrayList<>();
        r.add("教师(主持)");
        for (ClientConn c : clients.values()) {
            r.add(c.name + "(" + c.id + "," + (c.role == Role.TEACHER ? "教师" : "学生") + ")");
        }
        return r;
    }

    private void writeLocked(ClientConn c, Message m) {
        synchronized (c) {
            if (c.closed) {
                return;
            }
            try {
                WireProtocol.writeMessage(c.out, m);
            } catch (IOException e) {
                c.close();
            }
        }
    }

    private void broadcastLocked(Message m) {
        for (ClientConn c : clients.values()) {
            writeLocked(c, m);
        }
    }

    private String nextId() {
        return "S" + (++idSeq);
    }

    private static final class ClientConn {
        final Socket socket;
        DataInputStream in;
        DataOutputStream out;
        String id;
        String name = "学生";
        Role role = Role.STUDENT;
        volatile boolean closed = false;
        Thread readerThread;

        ClientConn(Socket s) {
            this.socket = s;
        }

        void close() {
            if (closed) {
                return;
            }
            closed = true;
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }
}
