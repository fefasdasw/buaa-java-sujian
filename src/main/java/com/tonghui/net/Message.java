package com.tonghui.net;

import com.tonghui.contract.Operation;

import java.util.List;

/**
 * 网络层内部统一消息载体。按 type 使用其中部分字段，未使用的保持 null。
 * 不用外部 JSON 库：Operation.json 作为不透明字符串在二进制帧里原样传输。
 */
final class Message {

    MessageType type;

    // 通用字符串槽位
    String a;
    String b;
    String c;
    String d;

    // 通用数值槽位
    long num1;
    long num2;
    int page;

    String mode;
    List<String> members;
    Operation op;
    List<Operation> history;

    static Message of(MessageType t) {
        Message m = new Message();
        m.type = t;
        return m;
    }
}
