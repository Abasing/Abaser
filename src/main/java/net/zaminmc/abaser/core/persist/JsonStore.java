package net.zaminmc.abaser.core.persist;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal hand-rolled JSON (plan §3.1 persist) — Java 8, zero dependencies,
 * human-editable output. Values: null, Boolean, Integer, Double, String,
 * List<Object>, Map<String,Object> (insertion-ordered).
 */
public final class JsonStore {

    private JsonStore() {
    }

    // ------------------------------------------------------------------ write

    public static String write(Object value) {
        StringBuilder out = new StringBuilder(256);
        writeValue(out, value, 0);
        return out.toString();
    }

    private static void writeValue(StringBuilder out, Object value, int depth) {
        if (value == null) {
            out.append("null");
            return;
        }
        if (value instanceof String) {
            writeString(out, (String) value);
            return;
        }
        if (value instanceof Boolean || value instanceof Integer || value instanceof Long) {
            out.append(value.toString());
            return;
        }
        if (value instanceof Double) {
            double d = (Double) value;
            if (d == Math.floor(d) && !Double.isInfinite(d) && Math.abs(d) < 1e15) {
                out.append((long) d); // whole numbers stay clean
            } else {
                out.append(d);
            }
            return;
        }
        if (value instanceof List) {
            List<?> list = (List<?>) value;
            if (list.isEmpty()) {
                out.append("[]");
                return;
            }
            out.append("[\n");
            for (int i = 0; i < list.size(); i++) {
                indent(out, depth + 1);
                writeValue(out, list.get(i), depth + 1);
                if (i < list.size() - 1) {
                    out.append(',');
                }
                out.append('\n');
            }
            indent(out, depth);
            out.append(']');
            return;
        }
        if (value instanceof Map) {
            Map<?, ?> map = (Map<?, ?>) value;
            if (map.isEmpty()) {
                out.append("{}");
                return;
            }
            out.append("{\n");
            boolean first = true;
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (!first) {
                    out.append(",\n");
                }
                first = false;
                indent(out, depth + 1);
                writeString(out, String.valueOf(e.getKey()));
                out.append(": ");
                writeValue(out, e.getValue(), depth + 1);
            }
            out.append('\n');
            indent(out, depth);
            out.append('}');
            return;
        }
        throw new IllegalArgumentException("Unsupported JSON value type: " + value.getClass());
    }

    private static void indent(StringBuilder out, int depth) {
        for (int i = 0; i < depth * 2; i++) {
            out.append(' ');
        }
    }

    private static void writeString(StringBuilder out, String s) {
        out.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"':
                    out.append("\\\"");
                    break;
                case '\\':
                    out.append("\\\\");
                    break;
                case '\n':
                    out.append("\\n");
                    break;
                case '\r':
                    out.append("\\r");
                    break;
                case '\t':
                    out.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
            }
        }
        out.append('"');
    }

    // ------------------------------------------------------------------ read

    public static Object parse(String json) {
        Parser p = new Parser(json);
        Object v = p.parseValue();
        p.skipWs();
        if (!p.eof()) {
            throw p.error("trailing content");
        }
        return v;
    }

    public static Object parseFile(File file) throws IOException {
        byte[] bytes = Files.readAllBytes(file.toPath());
        return parse(new String(bytes, StandardCharsets.UTF_8));
    }

    private static final class Parser {
        private final String s;
        private int i;

        Parser(String s) {
            this.s = s == null ? "" : s;
        }

        boolean eof() {
            return i >= s.length();
        }

        RuntimeException error(String msg) {
            return new IllegalArgumentException("JSON parse error at " + i + ": " + msg);
        }

        void skipWs() {
            while (i < s.length()) {
                char c = s.charAt(i);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                    i++;
                } else {
                    break;
                }
            }
        }

        Object parseValue() {
            skipWs();
            if (eof()) {
                throw error("unexpected end");
            }
            char c = s.charAt(i);
            switch (c) {
                case '{':
                    return parseObject();
                case '[':
                    return parseArray();
                case '"':
                    return parseString();
                case 't':
                    expect("true");
                    return Boolean.TRUE;
                case 'f':
                    expect("false");
                    return Boolean.FALSE;
                case 'n':
                    expect("null");
                    return null;
                default:
                    return parseNumber();
            }
        }

        private Object parseObject() {
            Map<String, Object> out = new LinkedHashMap<String, Object>();
            i++; // {
            skipWs();
            if (!eof() && s.charAt(i) == '}') {
                i++;
                return out;
            }
            while (true) {
                skipWs();
                if (eof() || s.charAt(i) != '"') {
                    throw error("expected key string");
                }
                String key = parseString();
                skipWs();
                if (eof() || s.charAt(i) != ':') {
                    throw error("expected ':'");
                }
                i++;
                Object value = parseValue();
                out.put(key, value);
                skipWs();
                if (eof()) {
                    throw error("unterminated object");
                }
                if (s.charAt(i) == '}') {
                    i++;
                    return out;
                }
                if (s.charAt(i) != ',') {
                    throw error("expected ',' or '}'");
                }
                i++;
            }
        }

        private Object parseArray() {
            List<Object> out = new ArrayList<Object>();
            i++; // [
            skipWs();
            if (!eof() && s.charAt(i) == ']') {
                i++;
                return out;
            }
            while (true) {
                Object value = parseValue();
                out.add(value);
                skipWs();
                if (eof()) {
                    throw error("unterminated array");
                }
                if (s.charAt(i) == ']') {
                    i++;
                    return out;
                }
                if (s.charAt(i) != ',') {
                    throw error("expected ',' or ']'");
                }
                i++;
            }
        }

        private String parseString() {
            i++; // opening quote
            StringBuilder out = new StringBuilder();
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == '"') {
                    return out.toString();
                }
                if (c == '\\') {
                    if (i >= s.length()) {
                        throw error("unterminated escape");
                    }
                    char e = s.charAt(i++);
                    switch (e) {
                        case '"':
                            out.append('"');
                            break;
                        case '\\':
                            out.append('\\');
                            break;
                        case '/':
                            out.append('/');
                            break;
                        case 'n':
                            out.append('\n');
                            break;
                        case 'r':
                            out.append('\r');
                            break;
                        case 't':
                            out.append('\t');
                            break;
                        case 'b':
                            out.append('\b');
                            break;
                        case 'f':
                            out.append('\f');
                            break;
                        case 'u':
                            if (i + 4 > s.length()) {
                                throw error("bad \\u escape");
                            }
                            out.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                            i += 4;
                            break;
                        default:
                            throw error("bad escape '\\" + e + "'");
                    }
                    continue;
                }
                if (c < 0x20) {
                    throw error("raw control char in string");
                }
                out.append(c);
            }
            throw error("unterminated string");
        }

        private Object parseNumber() {
            int start = i;
            while (i < s.length()) {
                char c = s.charAt(i);
                if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') {
                    i++;
                } else {
                    break;
                }
            }
            if (i == start) {
                throw error("expected value at '" + (eof() ? "<eof>" : s.charAt(i)) + "'");
            }
            String num = s.substring(start, i);
            if (num.indexOf('.') >= 0 || num.indexOf('e') >= 0 || num.indexOf('E') >= 0) {
                return Double.parseDouble(num);
            }
            long l = Long.parseLong(num);
            if (l >= Integer.MIN_VALUE && l <= Integer.MAX_VALUE) {
                return (int) l;
            }
            return l;
        }

        private void expect(String word) {
            if (!s.startsWith(word, i)) {
                throw error("expected '" + word + "'");
            }
            i += word.length();
        }
    }
}
