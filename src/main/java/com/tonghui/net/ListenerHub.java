package com.tonghui.net;

import com.tonghui.contract.NetListener;
import com.tonghui.contract.Operation;
import com.tonghui.contract.ConnectionState;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 监听器分发中心：屏蔽单个监听器异常，保证一处回调抛错不影响网络线程与其他监听器。
 */
final class ListenerHub {

    private final CopyOnWriteArrayList<NetListener> listeners = new CopyOnWriteArrayList<>();

    void add(NetListener l) {
        if (l != null) {
            listeners.add(l);
        }
    }

    void remoteOp(Operation op) {
        for (NetListener l : listeners) {
            safe(() -> l.onRemoteOperation(op));
        }
    }

    void authGrant(String id, long ttl) {
        for (NetListener l : listeners) {
            safe(() -> l.onAuthGrant(id, ttl));
        }
    }

    void authRevoke(String id) {
        for (NetListener l : listeners) {
            safe(() -> l.onAuthRevoke(id));
        }
    }

    void members(List<String> m) {
        for (NetListener l : listeners) {
            safe(() -> l.onMemberList(m));
        }
    }

    void mode(String mode) {
        for (NetListener l : listeners) {
            safe(() -> l.onModeChange(mode));
        }
    }

    void page(int p) {
        for (NetListener l : listeners) {
            safe(() -> l.onPageChange(p));
        }
    }

    void error(String msg) {
        for (NetListener l : listeners) {
            safe(() -> l.onError(msg));
        }
    }

    void state(ConnectionState s) {
        for (NetListener l : listeners) {
            safe(() -> l.onConnectionState(s));
        }
    }

    void identity(String id, String role) {
        for (NetListener l : listeners) {
            safe(() -> l.onSelfIdentity(id, role));
        }
    }

    private void safe(Runnable r) {
        try {
            r.run();
        } catch (Throwable t) {
            System.err.println("[NetListener 异常] " + t);
        }
    }
}
