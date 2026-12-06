package com.tonghui.net;

/**
 * 点名授权令牌：服务端生成、随 AUTH_GRANT 下发，学生提交操作时用于强校验。
 * 客户端持有副本仅用于 UI 辅助（切换可编辑），真正裁决在服务端。
 */
public final class AuthToken {

    public final String studentId;
    public final String token;
    /** 到期时间戳（epoch millis）。 */
    public final long expiresAt;

    public AuthToken(String studentId, String token, long expiresAt) {
        this.studentId = studentId;
        this.token = token;
        this.expiresAt = expiresAt;
    }

    /** 是否为指定学生且未过期。 */
    public boolean isValid(String id, long now) {
        return studentId != null && studentId.equals(id) && now < expiresAt;
    }

    public boolean expired(long now) {
        return now >= expiresAt;
    }

    @Override
    public String toString() {
        return "AuthToken{student=" + studentId + ", token=" + token + ", expiresAt=" + expiresAt + "}";
    }
}
