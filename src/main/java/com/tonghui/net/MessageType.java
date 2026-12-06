package com.tonghui.net;

/**
 * 协议消息类型。帧格式：1 字节 type.ordinal() + 按类型固定的字段序列（length-prefixed UTF-8）。
 */
enum MessageType {
    /** 客户端 → 服务端：加入课堂握手（id?, name, role）。 */
    HELLO,
    /** 服务端 → 客户端：欢迎 + 快照（assignedId, role, mode, page, lastSeq, history[], members[]）。 */
    WELCOME,
    /** 服务端 → 全体：在线成员列表。 */
    MEMBER_LIST,
    /** 双方向：画布操作（客户端上行提交 / 服务端下行广播）。 */
    OP,
    /** 服务端 → 全体：点名授权（studentId, ttlMs, token）。 */
    AUTH_GRANT,
    /** 服务端 → 全体：撤销授权（studentId）。 */
    AUTH_REVOKE,
    /** 服务端 → 全体：权限模式变化。 */
    MODE,
    /** 服务端 → 全体：翻页（page, totalPages）。 */
    PAGE,
    /** 服务端 → 客户端：可读错误提示。 */
    ERROR,
    /** 心跳。 */
    PING,
    PONG,
    /** 客户端 → 服务端：主动离开。 */
    LEAVE,
    BYE
}
