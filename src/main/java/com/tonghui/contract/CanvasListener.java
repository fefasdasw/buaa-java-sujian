package com.tonghui.contract;

/**
 * 画布本地操作监听：A 的画布在用户产生本地操作时回调，
 * B 的 NetService 通过它获取"本机操作"再上行/广播。
 */
public interface CanvasListener {
    void onLocalOperation(Operation op);
}
