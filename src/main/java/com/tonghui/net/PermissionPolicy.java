package com.tonghui.net;

import com.tonghui.contract.Mode;
import com.tonghui.contract.Role;

/**
 * 批注权限裁决（纯函数，便于单测）。服务端在每次收到学生操作时调用；
 * 客户端也复用以做只读预判（UI 辅助，最终以服务端为准）。
 */
public final class PermissionPolicy {

    private PermissionPolicy() {
    }

    /**
     * @param role      提交者角色
     * @param studentId 提交者 id
     * @param mode      当前权限模式
     * @param token     当前有效授权令牌（可能为 null）
     * @param now       当前时间戳
     * @return 是否允许提交（批注）
     */
    public static boolean canSubmit(Role role, String studentId, Mode mode, AuthToken token, long now) {
        if (role == Role.TEACHER) {
            return true;
        }
        if (mode == null) {
            return false;
        }
        return switch (mode) {
            case ALL_CAN_DRAW -> true;
            case POINTED -> token != null && token.isValid(studentId, now);
            case TEACHER_ONLY -> false;
        };
    }
}
