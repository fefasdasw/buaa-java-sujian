package com.tonghui.contract;

/** 连接状态，供 C 端在界面显示"已连接 / 已断开 / 连接失败"等提示。 */
public enum ConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    HOSTING,
    ERROR
}
