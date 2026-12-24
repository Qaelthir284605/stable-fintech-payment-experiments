package com.infrai.fintech.client;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

public final class Json {
    private Json() {}

    public static Map<String, Object> object(String source) {
        Object value = new Parser(source).parseValue();
        if (!(value instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException("JSON object required");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) map;
        return result;
    }

    public static String string(Object value) {
        if (value == null) return "null";
        if (value instanceof String text) return "\"" + escape(text) + "\"";
        if (value instanceof Number || value instanceof Boolean) return value.toString();
        if (value instanceof Map<?, ?> map) {
            StringBuilder out = new StringBuilder("{");
            boolean first = true;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!first) out.append(',');
                first = false;
                out.append(string(entry.getKey().toString())).append(':').append(string(entry.getValue()));
            }
            return out.append('}').toString();
        }
        throw new IllegalArgumentException("Unsupported JSON value");
    }

    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r");
    }

    private static final class Parser {
        private final String source;
        private int index;

        private Parser(String source) { this.source = source; }

        private Object parseValue() {
            space();
            if (index >= source.length()) throw new IllegalArgumentException("Incomplete JSON");
            char token = source.charAt(index);
            if (token == '{') return parseObject();
            if (token == '"') return parseString();
            if (source.startsWith("true", index)) { index += 4; return true; }
            if (source.startsWith("false", index)) { index += 5; return false; }
            if (source.startsWith("null", index)) { index += 4; return null; }
            return parseNumber();
        }

        private Map<String, Object> parseObject() {
            Map<String, Object> result = new LinkedHashMap<>();
            index++;
            space();
            if (take('}')) return result;
            do {
                space();
                String key = parseString();
                space();
                require(':');
                result.put(key, parseValue());
                space();
            } while (take(','));
            require('}');
            return result;
        }

        private String parseString() {
            require('"');
            StringBuilder result = new StringBuilder();
            while (index < source.length()) {
                char current = source.charAt(index++);
                if (current == '"') return result.toString();
                if (current == '\\') {
                    if (index >= source.length()) throw new IllegalArgumentException("Incomplete escape");
                    char escaped = source.charAt(index++);
                    if (escaped == 'u') {
                        if (index + 4 > source.length()) throw new IllegalArgumentException("Incomplete unicode escape");
                        result.append((char) Integer.parseInt(source.substring(index, index + 4), 16));
                        index += 4;
                    } else {
                        result.append(switch (escaped) {
                            case '"', '\\', '/' -> escaped;
                            case 'b' -> '\b';
                            case 'f' -> '\f';
                            case 'n' -> '\n';
                            case 'r' -> '\r';
                            case 't' -> '\t';
                            default -> throw new IllegalArgumentException("Unsupported escape");
                        });
                    }
                } else {
                    result.append(current);
                }
            }
            throw new IllegalArgumentException("Unclosed string");
        }

        private BigDecimal parseNumber() {
            int start = index;
            while (index < source.length() && "-+.0123456789eE".indexOf(source.charAt(index)) >= 0) index++;
            return new BigDecimal(source.substring(start, index));
        }

        private void space() {
            while (index < source.length() && Character.isWhitespace(source.charAt(index))) index++;
        }

        private boolean take(char expected) {
            if (index < source.length() && source.charAt(index) == expected) { index++; return true; }
            return false;
        }

        private void require(char expected) {
            if (!take(expected)) throw new IllegalArgumentException("Expected " + expected);
        }
    }
}
