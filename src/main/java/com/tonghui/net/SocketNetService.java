package com.tonghui.net;

import com.tonghui.contract.ConnectionState;
import com.tonghui.contract.NetListener;
import com.tonghui.contract.NetService;
import com.tonghui.contract.Operation;

/**
 * {@link NetService} 的 Socket 实现（B 部分主交付）。
 * <p>
 * 同一实例按调用方式决定角色：先 host() 则作为教师端服务端；先 join() 则作为学生端客户端。
 * 所有对外回调经 {@link ListenerHub} 分发，线程安全。
 */
public final class SocketNetService implements NetService {

    private final ListenerHub hub = new ListenerHub();
    private final String selfName;
    private final String selfRole;

    private TeachingServer server;
    private TeachingClient client;

    public SocketNetService() {
        this("学生", "STUDENT");
    }

    public SocketNetService(String selfName, String role) {
        this.selfName = (selfName == null || selfName.isBlank()) ? "学生" : selfName;
        this.selfRole = (role == null || role.isBlank()) ? "STUDENT" : role;
    }

    @Override
    public void host(int port) {
        try {
            server = new TeachingServer(port, hub);
            server.start();
        } catch (Exception e) {
            hub.state(ConnectionState.ERROR);
            hub.error("创建课堂失败: " + e.getMessage());
        }
    }

    @Override
    public void join(String host, int port) {
        try {
            client = new TeachingClient(host, port, selfName, selfRole, hub);
            client.connect();
        } catch (Exception e) {
            hub.state(ConnectionState.ERROR);
            hub.error("加入课堂失败: " + e.getMessage());
        }
    }

    @Override
    public void leave() {
        if (client != null) {
            client.close();
        }
        if (server != null) {
            server.stop();
        }
    }

    @Override
    public void send(Operation op) {
        if (server != null) {
            server.submitTeacherOp(op);
        } else if (client != null) {
            client.submitOp(op);
        }
    }

    @Override
    public void sendAuth(String studentId, long ttlMs) {
        if (server != null) {
            server.grantAuth(studentId, ttlMs);
        } else {
            hub.error("仅教师端可执行点名授权");
        }
    }

    @Override
    public void addListener(NetListener l) {
        hub.add(l);
    }

    // ---------- v1.1 扩展 ----------

    @Override
    public void sendRevoke(String studentId) {
        if (server != null) {
            server.revokeAuth(studentId);
        }
    }

    @Override
    public void setAllCanDraw(boolean all) {
        if (server != null) {
            server.setAllCanDraw(all);
        }
    }

    @Override
    public void sendPage(int page, int totalPages) {
        if (server != null) {
            server.changePage(page, totalPages);
        }
    }

    // ---------- 便于 C 端/测试使用 ----------

    /** 教师端 host 成功后真实绑定的端口（host(0) 时为系统分配的随机端口）；未启动返回 -1。 */
    public int hostPort() {
        return server != null ? server.port() : -1;
    }

    /** 当前角色：TEACHER（host 模式）或构造时指定角色。 */
    public String effectiveRole() {
        return server != null ? "TEACHER" : selfRole;
    }

    /** 本地是否可批注（学生端预判；教师端恒 true）。 */
    public boolean canDrawLocal() {
        if (server != null) {
            return true;
        }
        return client != null && client.canDraw();
    }

    /** 测试辅助：跳过本地预判直接上行，用于验证服务端强校验。 */
    void forceSubmitForTest(Operation op) {
        if (client != null) {
            client.forceSubmit(op);
        }
    }
}
