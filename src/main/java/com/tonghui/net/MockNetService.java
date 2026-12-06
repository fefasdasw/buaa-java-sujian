package com.tonghui.net;

import com.tonghui.contract.ConnectionState;
import com.tonghui.contract.Mode;
import com.tonghui.contract.NetListener;
import com.tonghui.contract.NetService;
import com.tonghui.contract.Operation;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 内存版 {@link NetService}（B → C 的 MockNetService，PPT 中"已就绪"项）。
 * <p>
 * C 端在 A/B 真实实现就绪前，可用它搭界面骨架：不依赖真实网络，所有事件在进程内回放，
 * 并提供 simulate* 方法手动注入"远端"事件。与 {@link SocketNetService} 实现同一契约，
 * C 完成后可一键替换为真实实现。
 */
public final class MockNetService implements NetService {

    private final List<NetListener> listeners = new CopyOnWriteArrayList<>();
    private final AtomicLong seq = new AtomicLong(0);
    private volatile String mode = Mode.TEACHER_ONLY.name();
    private volatile int page = 0;

    @Override
    public void host(int port) {
        fireState(ConnectionState.HOSTING);
    }

    @Override
    public void join(String host, int port) {
        fireState(ConnectionState.CONNECTED);
    }

    @Override
    public void leave() {
        fireState(ConnectionState.DISCONNECTED);
    }

    @Override
    public void addListener(NetListener l) {
        if (l != null) {
            listeners.add(l);
        }
    }

    @Override
    public void send(Operation op) {
        Operation s = op.withSeq(seq.incrementAndGet());
        for (NetListener l : listeners) {
            l.onRemoteOperation(s);
        }
    }

    @Override
    public void sendAuth(String studentId, long ttlMs) {
        mode = Mode.POINTED.name();
        for (NetListener l : listeners) {
            l.onAuthGrant(studentId, ttlMs);
        }
        for (NetListener l : listeners) {
            l.onModeChange(mode);
        }
    }

    @Override
    public void sendRevoke(String studentId) {
        mode = Mode.TEACHER_ONLY.name();
        for (NetListener l : listeners) {
            l.onAuthRevoke(studentId);
        }
        for (NetListener l : listeners) {
            l.onModeChange(mode);
        }
    }

    @Override
    public void setAllCanDraw(boolean all) {
        mode = (all ? Mode.ALL_CAN_DRAW : Mode.TEACHER_ONLY).name();
        for (NetListener l : listeners) {
            l.onModeChange(mode);
        }
    }

    @Override
    public void sendPage(int page, int totalPages) {
        this.page = page;
        for (NetListener l : listeners) {
            l.onPageChange(page);
        }
    }

    // ---------- 供 C 端模拟远端事件 ----------

    /** 模拟收到一条远端操作。 */
    public void simulateRemoteOperation(Operation op) {
        Operation s = op.withSeq(seq.incrementAndGet());
        for (NetListener l : listeners) {
            l.onRemoteOperation(s);
        }
    }

    /** 模拟在线成员列表刷新。 */
    public void simulateMemberList(List<String> members) {
        for (NetListener l : listeners) {
            l.onMemberList(new ArrayList<>(members));
        }
    }

    /** 模拟错误提示。 */
    public void simulateError(String msg) {
        for (NetListener l : listeners) {
            l.onError(msg);
        }
    }

    /** 模拟断线。 */
    public void simulateDisconnect() {
        fireState(ConnectionState.DISCONNECTED);
    }

    private void fireState(ConnectionState s) {
        for (NetListener l : listeners) {
            l.onConnectionState(s);
        }
    }
}
