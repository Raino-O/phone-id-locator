package com.locator.app;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 极简 JSON 解析器：支持嵌套对象/数组，值为 String/Map/List/Boolean/Number。 */
public final class MiniJson {
    private MiniJson() {}

    public static Map<String, Object> parseObject(String s) {
        int[] i = {0};
        skipWs(s, i);
        Object v = parseValue(s, i);
        if (!(v instanceof Map)) throw new IllegalArgumentException("not an object");
        return (Map<String, Object>) v;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, String> parseFlat(String s) {
        Map<String, Object> raw = parseObject(s);
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : raw.entrySet()) out.put(e.getKey(), String.valueOf(e.getValue()));
        return out;
    }

    private static Object parseValue(String s, int[] i) {
        skipWs(s, i);
        char c = s.charAt(i[0]);
        if (c == '"') return parseString(s, i);
        if (c == '{') return parseObj(s, i);
        if (c == '[') return parseArr(s, i);
        int start = i[0];
        while (i[0] < s.length() && "{}[]\",:".indexOf(s.charAt(i[0])) < 0) i[0]++;
        String raw = s.substring(start, i[0]).trim();
        if ("true".equals(raw)) return Boolean.TRUE;
        if ("false".equals(raw)) return Boolean.FALSE;
        if ("null".equals(raw)) return null;
        try { if (raw.indexOf('.') < 0) return Long.parseLong(raw); else return Double.parseDouble(raw); } catch (Exception e) { return raw; }
    }

    private static Map<String, Object> parseObj(String s, int[] i) {
        Map<String, Object> m = new LinkedHashMap<>();
        i[0]++;
        skipWs(s, i);
        if (i[0] < s.length() && s.charAt(i[0]) == '}') { i[0]++; return m; }
        while (true) {
            skipWs(s, i);
            String k = parseString(s, i);
            skipWs(s, i);
            if (s.charAt(i[0]) != ':') throw new IllegalArgumentException("expected ':'");
            i[0]++;
            m.put(k, parseValue(s, i));
            skipWs(s, i);
            char c = s.charAt(i[0]);
            if (c == ',') { i[0]++; continue; }
            if (c == '}') { i[0]++; break; }
            throw new IllegalArgumentException("expected ',' or '}'");
        }
        return m;
    }

    private static List<Object> parseArr(String s, int[] i) {
        List<Object> list = new ArrayList<>();
        i[0]++;
        skipWs(s, i);
        if (i[0] < s.length() && s.charAt(i[0]) == ']') { i[0]++; return list; }
        while (true) {
            list.add(parseValue(s, i));
            skipWs(s, i);
            char c = s.charAt(i[0]);
            if (c == ',') { i[0]++; continue; }
            if (c == ']') { i[0]++; break; }
            throw new IllegalArgumentException("expected ',' or ']'");
        }
        return list;
    }

    private static String parseString(String s, int[] i) {
        if (s.charAt(i[0]) != '"') throw new IllegalArgumentException("expected string");
        i[0]++;
        StringBuilder sb = new StringBuilder();
        while (i[0] < s.length()) {
            char c = s.charAt(i[0]++);
            if (c == '"') return sb.toString();
            if (c != '\\') { sb.append(c); continue; }
            char e = s.charAt(i[0]++);
            switch (e) {
                case '"': sb.append('"'); break;
                case '\\': sb.append('\\'); break;
                case '/': sb.append('/'); break;
                case 'b': sb.append('\b'); break;
                case 'f': sb.append('\f'); break;
                case 'n': sb.append('\n'); break;
                case 'r': sb.append('\r'); break;
                case 't': sb.append('\t'); break;
                case 'u':
                    String hex = s.substring(i[0], i[0] + 4);
                    i[0] += 4;
                    sb.append((char) Integer.parseInt(hex, 16));
                    break;
                default: sb.append(e);
            }
        }
        throw new IllegalArgumentException("unterminated string");
    }

    private static void skipWs(String s, int[] i) {
        while (i[0] < s.length() && Character.isWhitespace(s.charAt(i[0]))) i[0]++;
    }

    public static String buildObject(String... kv) {
        StringBuilder sb = new StringBuilder("{");
        for (int k = 0; k < kv.length; k += 2) {
            if (k > 0) sb.append(',');
            sb.append('"').append(escape(kv[k])).append("\":\"").append(escape(kv[k + 1])).append('"');
        }
        return sb.append('}').toString();
    }

    public static String escape(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default: sb.append(c);
            }
        }
        return sb.toString();
    }
}
