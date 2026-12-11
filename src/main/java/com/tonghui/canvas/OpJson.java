package com.tonghui.canvas;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 极简扁平 JSON 编解码器。
 *
 * <p>只处理 {@code {"key":"value", ...}} 这种一层对象，够画布 Operation 使用，
 * 不引入第三方 JSON 库。值统一按字符串保存，数字/布尔由调用方转换。</p>
 */
public final class OpJson {

    private OpJson() {
    }

    public static String encode(Map<String, ?> values) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, ?> e : values.entrySet()) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append('"').append(escape(e.getKey())).append("\":");
            Object v = e.getValue();
            if (v == null) {
                sb.append("null");
            } else if (v instanceof Number || v instanceof Boolean) {
                sb.append(v);
            } else {
                sb.append('"').append(escape(String.valueOf(v))).append('"');
            }
        }
        return sb.append('}').toString();
    }

    public static Map<String, String> decode(String json) {
        Map<String, String> result = new LinkedHashMap<>();
        if (json == null || json.isBlank()) {
            return result;
        }
        int[] pos = {0};
        skipWhitespace(json, pos);
        expect(json, pos, '{');
        skipWhitespace(json, pos);
        if (peek(json, pos) == '}') {
            pos[0]++;
            return result;
        }
        while (true) {
            skipWhitespace(json, pos);
            String key = readString(json, pos);
            skipWhitespace(json, pos);
            expect(json, pos, ':');
            skipWhitespace(json, pos);
            String value = readValue(json, pos);
            result.put(key, value);
            skipWhitespace(json, pos);
            char c = next(json, pos);
            if (c == '}') {
                return result;
            }
            if (c != ',') {
                throw new IllegalArgumentException("JSON 格式错误，位置 " + pos[0]);
            }
        }
    }

    public static String getString(Map<String, String> m, String key, String def) {
        String v = m.get(key);
        return v == null || "null".equals(v) ? def : v;
    }

    public static int getInt(Map<String, String> m, String key, int def) {
        try {
            String v = m.get(key);
            return v == null || "null".equals(v) ? def : Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public static long getLong(Map<String, String> m, String key, long def) {
        try {
            String v = m.get(key);
            return v == null || "null".equals(v) ? def : Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public static double getDouble(Map<String, String> m, String key, double def) {
        try {
            String v = m.get(key);
            return v == null || "null".equals(v) ? def : Double.parseDouble(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static String readValue(String json, int[] pos) {
        char c = peek(json, pos);
        if (c == '"') {
            return readString(json, pos);
        }
        if (c == '{' || c == '[') {
            throw new IllegalArgumentException("只支持扁平 JSON 对象");
        }
        int start = pos[0];
        while (pos[0] < json.length()) {
            c = json.charAt(pos[0]);
            if (c == ',' || c == '}' || Character.isWhitespace(c)) {
                break;
            }
            pos[0]++;
        }
        return json.substring(start, pos[0]);
    }

    private static String readString(String json, int[] pos) {
        expect(json, pos, '"');
        StringBuilder sb = new StringBuilder();
        while (pos[0] < json.length()) {
            char c = json.charAt(pos[0]++);
            if (c == '"') {
                return sb.toString();
            }
            if (c != '\\') {
                sb.append(c);
                continue;
            }
            if (pos[0] >= json.length()) {
                throw new IllegalArgumentException("JSON 字符串未结束");
            }
            char e = json.charAt(pos[0]++);
            switch (e) {
                case '"' -> sb.append('"');
                case '\\' -> sb.append('\\');
                case '/' -> sb.append('/');
                case 'b' -> sb.append('\b');
                case 'f' -> sb.append('\f');
                case 'n' -> sb.append('\n');
                case 'r' -> sb.append('\r');
                case 't' -> sb.append('\t');
                case 'u' -> {
                    if (pos[0] + 4 > json.length()) {
                        throw new IllegalArgumentException("JSON Unicode 转义不完整");
                    }
                    String hex = json.substring(pos[0], pos[0] + 4);
                    pos[0] += 4;
                    sb.append((char) Integer.parseInt(hex, 16));
                }
                default -> throw new IllegalArgumentException("不支持的 JSON 转义: \\" + e);
            }
        }
        throw new IllegalArgumentException("JSON 字符串未结束");
    }

    private static void skipWhitespace(String json, int[] pos) {
        while (pos[0] < json.length() && Character.isWhitespace(json.charAt(pos[0]))) {
            pos[0]++;
        }
    }

    private static char peek(String json, int[] pos) {
        if (pos[0] >= json.length()) {
            throw new IllegalArgumentException("JSON 意外结束");
        }
        return json.charAt(pos[0]);
    }

    private static char next(String json, int[] pos) {
        char c = peek(json, pos);
        pos[0]++;
        return c;
    }

    private static void expect(String json, int[] pos, char expected) {
        char c = next(json, pos);
        if (c != expected) {
            throw new IllegalArgumentException("JSON 期望 '" + expected + "'，实际 '" + c + "'");
        }
    }

    private static String escape(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }
}
