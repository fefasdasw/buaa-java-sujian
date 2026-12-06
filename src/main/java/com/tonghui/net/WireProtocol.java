package com.tonghui.net;

import com.tonghui.contract.Operation;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 二进制帧编解码：DataOutputStream 上逐字段读写。
 * <p>
 * 采用"类型 + 定长字段序列"的紧凑二进制格式，不依赖任何外部 JSON 库：
 * 字符串用 int 长度 + UTF-8 字节；Operation.json 作为不透明字符串原样携带。
 * 单条字符串上限 64MB（足够容纳大图/复杂图形载荷）。
 */
final class WireProtocol {

    private static final int MAX_STRING = 64 * 1024 * 1024;

    private WireProtocol() {
    }

    static void writeMessage(DataOutputStream out, Message m) throws IOException {
        out.writeByte(m.type.ordinal());
        switch (m.type) {
            case HELLO -> {
                writeStr(out, m.a);
                writeStr(out, m.b);
                writeStr(out, m.c);
            }
            case WELCOME -> {
                writeStr(out, m.a);
                writeStr(out, m.b);
                writeStr(out, m.mode);
                out.writeInt(m.page);
                out.writeLong(m.num1);
                writeOps(out, m.history);
                writeStrs(out, m.members);
            }
            case MEMBER_LIST -> writeStrs(out, m.members);
            case OP -> writeOp(out, m.op);
            case AUTH_GRANT -> {
                writeStr(out, m.a);
                out.writeLong(m.num1);
                writeStr(out, m.b);
            }
            case AUTH_REVOKE -> writeStr(out, m.a);
            case MODE -> writeStr(out, m.mode);
            case PAGE -> {
                out.writeInt(m.page);
                out.writeInt((int) m.num1);
            }
            case ERROR -> writeStr(out, m.a);
            case PING, PONG -> {
                // 无载荷
            }
            case LEAVE, BYE -> writeStr(out, m.a);
        }
        out.flush();
    }

    static Message readMessage(DataInputStream in) throws IOException {
        int ord;
        try {
            ord = in.readUnsignedByte();
        } catch (EOFException e) {
            return null;
        }
        MessageType[] vals = MessageType.values();
        if (ord >= vals.length) {
            throw new IOException("非法消息类型: " + ord);
        }
        Message m = Message.of(vals[ord]);
        switch (m.type) {
            case HELLO -> {
                m.a = readStr(in);
                m.b = readStr(in);
                m.c = readStr(in);
            }
            case WELCOME -> {
                m.a = readStr(in);
                m.b = readStr(in);
                m.mode = readStr(in);
                m.page = in.readInt();
                m.num1 = in.readLong();
                m.history = readOps(in);
                m.members = readStrs(in);
            }
            case MEMBER_LIST -> m.members = readStrs(in);
            case OP -> m.op = readOp(in);
            case AUTH_GRANT -> {
                m.a = readStr(in);
                m.num1 = in.readLong();
                m.b = readStr(in);
            }
            case AUTH_REVOKE -> m.a = readStr(in);
            case MODE -> m.mode = readStr(in);
            case PAGE -> {
                m.page = in.readInt();
                m.num1 = in.readInt();
            }
            case ERROR -> m.a = readStr(in);
            case PING, PONG -> {
                // 无载荷
            }
            case LEAVE, BYE -> m.a = readStr(in);
        }
        return m;
    }

    private static void writeStr(DataOutputStream out, String s) throws IOException {
        if (s == null) {
            out.writeInt(-1);
            return;
        }
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        out.writeInt(b.length);
        out.write(b);
    }

    private static String readStr(DataInputStream in) throws IOException {
        int n = in.readInt();
        if (n < 0) {
            return null;
        }
        if (n > MAX_STRING) {
            throw new IOException("字符串过大: " + n);
        }
        byte[] b = new byte[n];
        in.readFully(b);
        return new String(b, StandardCharsets.UTF_8);
    }

    private static void writeOp(DataOutputStream out, Operation op) throws IOException {
        writeStr(out, op.type());
        writeStr(out, op.figureId());
        writeStr(out, op.json());
        writeStr(out, op.author());
        out.writeLong(op.seq());
    }

    private static Operation readOp(DataInputStream in) throws IOException {
        String type = readStr(in);
        String figureId = readStr(in);
        String json = readStr(in);
        String author = readStr(in);
        long seq = in.readLong();
        return new Operation(type, figureId, json, author, seq);
    }

    private static void writeOps(DataOutputStream out, List<Operation> ops) throws IOException {
        if (ops == null) {
            out.writeInt(-1);
            return;
        }
        out.writeInt(ops.size());
        for (Operation o : ops) {
            writeOp(out, o);
        }
    }

    private static List<Operation> readOps(DataInputStream in) throws IOException {
        int n = in.readInt();
        List<Operation> r = new ArrayList<>();
        if (n < 0) {
            return r;
        }
        for (int i = 0; i < n; i++) {
            r.add(readOp(in));
        }
        return r;
    }

    private static void writeStrs(DataOutputStream out, List<String> list) throws IOException {
        if (list == null) {
            out.writeInt(-1);
            return;
        }
        out.writeInt(list.size());
        for (String s : list) {
            writeStr(out, s);
        }
    }

    private static List<String> readStrs(DataInputStream in) throws IOException {
        int n = in.readInt();
        List<String> r = new ArrayList<>();
        if (n < 0) {
            return r;
        }
        for (int i = 0; i < n; i++) {
            r.add(readStr(in));
        }
        return r;
    }
}
