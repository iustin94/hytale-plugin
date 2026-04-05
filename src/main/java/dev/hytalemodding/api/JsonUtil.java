package dev.hytalemodding.api;

import java.util.Collection;
import java.util.List;
import java.util.Map;

public final class JsonUtil {

    private JsonUtil() {}

    public static String escape(String s) {
        if (s == null) return "null";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    public static String quoted(String s) {
        return "\"" + escape(s) + "\"";
    }

    public static String errorJson(String message) {
        return "{\"error\":" + quoted(message) + "}";
    }

    public static String successJson() {
        return "{\"success\":true}";
    }

    public static String jsonStringArray(Collection<String> items) {
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (String item : items) {
            if (!first) sb.append(',');
            first = false;
            sb.append(quoted(item));
        }
        sb.append("]");
        return sb.toString();
    }

    /**
     * Recursively serializes an object to a JSON string.
     * Supports: Map, List/Collection, String, Number, Boolean, null,
     * and arrays of String/Object.
     */
    @SuppressWarnings("unchecked")
    public static String toJson(Object obj) {
        if (obj == null) return "null";

        if (obj instanceof String s) return quoted(s);

        if (obj instanceof Boolean b) return b.toString();

        if (obj instanceof Number n) return n.toString();

        if (obj instanceof Map<?, ?> map) {
            StringBuilder sb = new StringBuilder("{");
            boolean first = true;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!first) sb.append(',');
                first = false;
                sb.append(quoted(entry.getKey().toString()));
                sb.append(':');
                sb.append(toJson(entry.getValue()));
            }
            sb.append('}');
            return sb.toString();
        }

        if (obj instanceof List<?> list) {
            StringBuilder sb = new StringBuilder("[");
            boolean first = true;
            for (Object item : list) {
                if (!first) sb.append(',');
                first = false;
                sb.append(toJson(item));
            }
            sb.append(']');
            return sb.toString();
        }

        if (obj instanceof Collection<?> coll) {
            StringBuilder sb = new StringBuilder("[");
            boolean first = true;
            for (Object item : coll) {
                if (!first) sb.append(',');
                first = false;
                sb.append(toJson(item));
            }
            sb.append(']');
            return sb.toString();
        }

        if (obj instanceof String[] arr) {
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < arr.length; i++) {
                if (i > 0) sb.append(',');
                sb.append(quoted(arr[i]));
            }
            sb.append(']');
            return sb.toString();
        }

        if (obj instanceof Object[] arr) {
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < arr.length; i++) {
                if (i > 0) sb.append(',');
                sb.append(toJson(arr[i]));
            }
            sb.append(']');
            return sb.toString();
        }

        return quoted(obj.toString());
    }
}
