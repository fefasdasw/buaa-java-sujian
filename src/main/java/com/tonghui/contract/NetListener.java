package com.tonghui.contract;

import java.util.List;

/**
 * 网络事件监听（B → C 回调）。前四个为第 0 步冻结契约，
 * 其后为 v1.1 向后兼容扩展（默认空实现，C 既有实现无需改动即可编译）。
 */
public interface NetListener {

    /** 收到一条远端（或中途加入回放）的画布操作。 */
    void onRemoteOperation(Operation op);

    /** 某学生获得点名批注授权（ttlMs 为有效期毫秒）。 */
    void onAuthGrant(String studentId, long ttlMs);

    /** 在线成员列表（用于刷新学生列表）。 */
    void onMemberList(List<String> members);

    /** 批注权限模式变化，值为 Mode 名称。 */
    void onModeChange(String mode);

    // ---------- v1.1 向后兼容扩展（默认方法） ----------

    /** 点名授权被撤销。 */
    default void onAuthRevoke(String studentId) {
    }

    /** 当前页变化（PPT 翻页 / 跳转广播）。 */
    default void onPageChange(int page) {
    }

    /** 可读错误提示（连接失败、权限拒绝、断线等），C 可直接弹窗。 */
    default void onError(String message) {
    }

    /** 连接状态变化。 */
    default void onConnectionState(ConnectionState state) {
    }

    /** 服务端分配给本端的身份（selfId + role），便于 C 显示"我是谁"。 */
    default void onSelfIdentity(String selfId, String role) {
    }
}
