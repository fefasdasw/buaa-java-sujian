package com.tonghui.canvas;

import com.tonghui.contract.CanvasListener;
import com.tonghui.contract.CanvasService;
import com.tonghui.contract.NetListener;
import com.tonghui.contract.NetService;
import com.tonghui.contract.Operation;

import java.util.List;

/**
 * A ↔ B 的画布操作接线器，C 可以直接复用。
 *
 * <p>只负责两件事：本地画布操作交给 {@link NetService#send(Operation)}，
 * 远端操作交给 {@link CanvasService#applyRemote(Operation)}。成员列表、权限、
 * 翻页等业务事件仍由 C 自己注册的 {@link NetListener} 处理。</p>
 */
public final class CanvasNetBridge implements CanvasListener, NetListener {

    private final CanvasService canvas;
    private final NetService net;
    private boolean closed;

    private CanvasNetBridge(CanvasService canvas, NetService net) {
        this.canvas = canvas;
        this.net = net;
    }

    public static CanvasNetBridge connect(CanvasService canvas, NetService net) {
        if (canvas == null || net == null) {
            throw new IllegalArgumentException("canvas 和 net 不能为空");
        }
        CanvasNetBridge bridge = new CanvasNetBridge(canvas, net);
        canvas.addListener(bridge);
        net.addListener(bridge);
        return bridge;
    }

    @Override
    public void onLocalOperation(Operation op) {
        if (!closed && op != null) {
            net.send(op);
        }
    }

    @Override
    public void onRemoteOperation(Operation op) {
        if (!closed && op != null) {
            canvas.applyRemote(op);
        }
    }

    /** 停止转发；契约没有 removeListener，保留监听器但不再产生副作用。 */
    public void close() {
        closed = true;
    }

    // 以下事件由 C 自己处理，桥接器不消费。
    @Override
    public void onAuthGrant(String studentId, long ttlMs) {
    }

    @Override
    public void onMemberList(List<String> members) {
    }

    @Override
    public void onModeChange(String mode) {
    }
}
