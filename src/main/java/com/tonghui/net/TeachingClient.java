package com.tonghui.net;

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
import java.net.Socket;

/**
 * 学生端（课堂客户端）。
 * 职责：连接教师端、握手校验、接收广播并回放、维护本地权限状态（只读/可批注）、
 * 上行本机操作（本地预判 + 服务端强校验双保险）、断线检测与提示。
 */
final class TeachingClient {

    private final String host;
    private final int port;
    private final String name;
    private final String role;
    private final ListenerHub hub;

    private Socket socket;
    private DataInputStream in;
    private DataOutputStream out;
    private final Object writeLock = new Object();
    private Thread reader;
    private volatile boolean running = false;
    private volatile boolean closed = false;

    private String selfId = "";
    private String selfRole;
    private volatile Mode mode = Mode.TEACHER_ONLY;
    private volatile AuthToken token = null;
    private volatile int page = 0;
    private volatile long lastSeq = 0;

    TeachingClient(String host, int port, String name, String role, ListenerHub hub) {
        this.host = host;
        this.port = port;
        this.name = name;
        this.role = role;
        this.selfRole = role;
        this.hub = hub;
    }

    void connect() throws IOException {
        hub.state(ConnectionState.CONNECTING);
        socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), 5000);
        socket.setTcpNoDelay(true);
        in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        running = true;

        Message hello = Message.of(MessageType.HELLO);
        hello.a = "";
        hello.b = name;
        hello.c = role;
        synchronized (writeLock) {
            WireProtocol.writeMessage(out, hello);
        }

        // 同步阻塞等待 WELCOME，握手失败即抛错
        socket.setSoTimeout(10000);
        Message w = WireProtocol.readMessage(in);
        socket.setSoTimeout(0);
        if (w == null || w.type != MessageType.WELCOME) {
            throw new IOException("未收到课堂欢迎消息(WELCOME)");
        }
        applyWelcome(w);
        hub.state(ConnectionState.CONNECTED);

        reader = new Thread(this::readLoop, "net-reader-client");
        reader.setDaemon(true);
        reader.start();
    }

    private void applyWelcome(Message w) {
        selfId = w.a != null ? w.a : "";
        selfRole = w.b != null ? w.b : role;
        mode = Mode.parse(w.mode);
        page = w.page;
        lastSeq = w.num1;
        hub.identity(selfId, selfRole);
        if (w.history != null) {
            for (Operation op : w.history) {
                hub.remoteOp(op);
                lastSeq = Math.max(lastSeq, op.seq());
            }
        }
        if (w.members != null) {
            hub.members(w.members);
        }
        hub.mode(mode.name());
        hub.page(page);
    }

    private void readLoop() {
        try {
            while (running && !closed) {
                Message m = WireProtocol.readMessage(in);
                if (m == null) {
                    break;
                }
                dispatch(m);
            }
        } catch (IOException e) {
            // 连接异常/断开
        } finally {
            if (!closed) {
                closed = true;
                hub.state(ConnectionState.DISCONNECTED);
                hub.error("与课堂的连接已断开");
            }
        }
    }

    private void dispatch(Message m) {
        switch (m.type) {
            case OP -> {
                if (m.op != null) {
                    lastSeq = Math.max(lastSeq, m.op.seq());
                    hub.remoteOp(m.op);
                }
            }
            case MEMBER_LIST -> {
                if (m.members != null) {
                    hub.members(m.members);
                }
            }
            case AUTH_GRANT -> {
                token = new AuthToken(m.a, m.b, System.currentTimeMillis() + m.num1);
                mode = Mode.POINTED;
                hub.authGrant(m.a, m.num1);
            }
            case AUTH_REVOKE -> {
                if (token != null && token.studentId != null && token.studentId.equals(m.a)) {
                    token = null;
                }
                hub.authRevoke(m.a);
            }
            case MODE -> {
                mode = Mode.parse(m.mode);
                hub.mode(m.mode);
            }
            case PAGE -> {
                page = m.page;
                hub.page(m.page);
            }
            case ERROR -> hub.error(m.a);
            case PING -> sendRaw(Message.of(MessageType.PONG));
            default -> {
                // PONG/BYE 等忽略
            }
        }
    }

    /** 本地预判：当前是否可批注（UI 辅助，最终以服务端裁决为准）。 */
    boolean canDraw() {
        Role r = Role.parse(selfRole);
        return PermissionPolicy.canSubmit(r, selfId, mode, token, System.currentTimeMillis());
    }

    /** 上行本机操作（先本地预判，无权限则直接提示并丢弃）。 */
    void submitOp(Operation op) {
        if (!"ANSWER".equals(op.type()) && !canDraw()) {
            hub.error("当前无批注权限，已阻止本次操作");
            return;
        }
        sendOpInternal(op);
    }

    /** 测试/恶意客户端模拟：跳过本地预判直接上行，用于验证服务端强校验。 */
    void forceSubmit(Operation op) {
        sendOpInternal(op);
    }

    private void sendOpInternal(Operation op) {
        Operation secured = new Operation(op.type(), op.figureId(), op.json(), selfId, 0);
        Message m = Message.of(MessageType.OP);
        m.op = secured;
        sendRaw(m);
    }

    private void sendRaw(Message m) {
        synchronized (writeLock) {
            if (closed || out == null) {
                return;
            }
            try {
                WireProtocol.writeMessage(out, m);
            } catch (IOException e) {
                hub.error("发送失败: " + e.getMessage());
            }
        }
    }

    void close() {
        if (closed) {
            return;
        }
        closed = true;
        running = false;
        try {
            if (out != null) {
                Message bye = Message.of(MessageType.LEAVE);
                bye.a = selfId;
                synchronized (writeLock) {
                    WireProtocol.writeMessage(out, bye);
                }
            }
        } catch (IOException ignored) {
        }
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
        hub.state(ConnectionState.DISCONNECTED);
    }
}
