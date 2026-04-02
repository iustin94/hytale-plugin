package dev.hytalemodding.api;

import java.util.Collection;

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
}
