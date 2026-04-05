package dev.hytalemodding.api;

import com.hypixel.hytale.logger.HytaleLogger;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;

public class HttpApiServer {

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private final HttpServer server;
    private final int port;

    public HttpApiServer(int port, int threadPoolSize) throws IOException {
        this.port = port;
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.server.setExecutor(Executors.newFixedThreadPool(threadPoolSize));

        this.server.createContext("/api/health", exchange -> {
            if (!requireGet(exchange)) return;
            sendJson(exchange, 200, "{\"status\":\"ok\"}");
        });
    }

    public HttpApiServer(int port) throws IOException {
        this(port, 8);
    }

    public void registerHandler(String path, HttpHandler handler) {
        this.server.createContext(path, handler);
    }

    public void start() {
        this.server.start();
        LOGGER.atInfo().log("HTTP API server started on port %d", this.port);
    }

    public void stop() {
        this.server.stop(2);
        LOGGER.atInfo().log("HTTP API server stopped");
    }

    public static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    public static boolean requireGet(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, JsonUtil.errorJson("Method not allowed"));
            return false;
        }
        return true;
    }

    public static boolean requirePost(HttpExchange exchange) throws IOException {
        return requireMethod(exchange, "POST");
    }

    public static boolean requireDelete(HttpExchange exchange) throws IOException {
        return requireMethod(exchange, "DELETE");
    }

    /**
     * Validates the request method. Handles OPTIONS preflight for non-GET methods.
     * Returns true if the method matches, false if the response was already sent.
     */
    public static boolean requireMethod(HttpExchange exchange, String... allowedMethods) throws IOException {
        String method = exchange.getRequestMethod().toUpperCase();

        if ("OPTIONS".equals(method)) {
            String methods = String.join(", ", allowedMethods) + ", OPTIONS";
            exchange.getResponseHeaders().set("Access-Control-Allow-Methods", methods);
            exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
            exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
            exchange.sendResponseHeaders(204, -1);
            return false;
        }

        for (String allowed : allowedMethods) {
            if (allowed.equalsIgnoreCase(method)) return true;
        }

        sendJson(exchange, 405, JsonUtil.errorJson("Method not allowed"));
        return false;
    }

    /**
     * Extracts a path parameter after a prefix.
     * e.g., extractPathParam("/api/entities/abc-123/stats", "/api/entities/") returns "abc-123"
     * Returns the segment between the prefix and the next '/' (or end of path).
     */
    public static String extractPathParam(String path, String prefix) {
        if (!path.startsWith(prefix)) return null;
        String rest = path.substring(prefix.length());
        int slash = rest.indexOf('/');
        return slash >= 0 ? rest.substring(0, slash) : rest;
    }

    /**
     * Returns the sub-path after the path parameter.
     * e.g., extractSubPath("/api/entities/abc-123/stats", "/api/entities/") returns "/stats"
     * Returns empty string if no sub-path.
     */
    public static String extractSubPath(String path, String prefix) {
        if (!path.startsWith(prefix)) return "";
        String rest = path.substring(prefix.length());
        int slash = rest.indexOf('/');
        return slash >= 0 ? rest.substring(slash) : "";
    }

    /**
     * Sends a paginated JSON response with total, offset, limit, and data array.
     */
    public static void sendPaginatedJson(HttpExchange exchange, int total, int offset, int limit, String dataJson) throws IOException {
        String json = "{\"total\":" + total
                + ",\"offset\":" + offset
                + ",\"limit\":" + limit
                + ",\"data\":" + dataJson + "}";
        sendJson(exchange, 200, json);
    }

    /**
     * Parses offset and limit from query parameters with defaults and bounds.
     * Returns int[]{offset, limit}.
     */
    public static int[] parsePagination(Map<String, String> params) {
        int offset = 0;
        int limit = 50;
        try {
            offset = Math.max(0, Integer.parseInt(params.getOrDefault("offset", "0")));
        } catch (NumberFormatException ignored) {}
        try {
            limit = Math.min(50000, Math.max(1, Integer.parseInt(params.getOrDefault("limit", "50"))));
        } catch (NumberFormatException ignored) {}
        return new int[]{offset, limit};
    }

    public static Map<String, String> parseJsonBody(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> map = new HashMap<>();
        // Minimal JSON flat object parser: {"key":"value","key2":123}
        body = body.trim();
        if (body.startsWith("{")) body = body.substring(1);
        if (body.endsWith("}")) body = body.substring(0, body.length() - 1);
        // Split on commas not inside quotes
        int i = 0;
        while (i < body.length()) {
            // Find key
            int q1 = body.indexOf('"', i);
            if (q1 == -1) break;
            int q2 = body.indexOf('"', q1 + 1);
            if (q2 == -1) break;
            String key = body.substring(q1 + 1, q2);
            int colon = body.indexOf(':', q2 + 1);
            if (colon == -1) break;
            // Find value
            int vs = colon + 1;
            while (vs < body.length() && body.charAt(vs) == ' ') vs++;
            String value;
            if (vs < body.length() && body.charAt(vs) == '"') {
                int ve = body.indexOf('"', vs + 1);
                value = body.substring(vs + 1, ve);
                i = ve + 1;
            } else {
                int ve = vs;
                while (ve < body.length() && body.charAt(ve) != ',' && body.charAt(ve) != '}') ve++;
                value = body.substring(vs, ve).trim();
                i = ve;
            }
            map.put(key, value);
            // Skip comma
            while (i < body.length() && (body.charAt(i) == ',' || body.charAt(i) == ' ')) i++;
        }
        return map;
    }

    /**
     * Parses a JSON body with a nested "values" object: {"values":{"key":"value","key2":"value2"}}.
     * Returns the inner values as a flat string map.
     * Falls back to treating the entire body as a flat map if no "values" key is found.
     */
    public static Map<String, String> parseJsonBodyValues(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8).trim();
        Map<String, String> result = new HashMap<>();

        // Find the "values" or "parameters" key and extract its object
        int valuesIdx = body.indexOf("\"values\"");
        if (valuesIdx == -1) valuesIdx = body.indexOf("\"parameters\"");
        if (valuesIdx == -1) {
            // No wrapper — try parsing as flat map
            return parseJsonBodyFromString(body);
        }

        int colon = body.indexOf(':', valuesIdx + 8);
        if (colon == -1) return result;

        int braceStart = body.indexOf('{', colon);
        if (braceStart == -1) return result;

        // Find matching closing brace
        int depth = 0;
        int braceEnd = -1;
        for (int i = braceStart; i < body.length(); i++) {
            char c = body.charAt(i);
            if (c == '{') depth++;
            else if (c == '}') {
                depth--;
                if (depth == 0) {
                    braceEnd = i;
                    break;
                }
            }
        }

        if (braceEnd == -1) return result;

        String innerJson = body.substring(braceStart, braceEnd + 1);
        return parseJsonBodyFromString(innerJson);
    }

    private static Map<String, String> parseJsonBodyFromString(String body) {
        Map<String, String> map = new HashMap<>();
        body = body.trim();
        if (body.startsWith("{")) body = body.substring(1);
        if (body.endsWith("}")) body = body.substring(0, body.length() - 1);
        int i = 0;
        while (i < body.length()) {
            int q1 = body.indexOf('"', i);
            if (q1 == -1) break;
            int q2 = body.indexOf('"', q1 + 1);
            if (q2 == -1) break;
            String key = body.substring(q1 + 1, q2);
            int colon = body.indexOf(':', q2 + 1);
            if (colon == -1) break;
            int vs = colon + 1;
            while (vs < body.length() && body.charAt(vs) == ' ') vs++;
            String value;
            if (vs < body.length() && body.charAt(vs) == '"') {
                int ve = body.indexOf('"', vs + 1);
                value = body.substring(vs + 1, ve);
                i = ve + 1;
            } else {
                int ve = vs;
                while (ve < body.length() && body.charAt(ve) != ',' && body.charAt(ve) != '}') ve++;
                value = body.substring(vs, ve).trim();
                i = ve;
            }
            map.put(key, value);
            while (i < body.length() && (body.charAt(i) == ',' || body.charAt(i) == ' ')) i++;
        }
        return map;
    }

    public static Map<String, String> parseQuery(String query) {
        Map<String, String> map = new HashMap<>();
        if (query == null || query.isEmpty()) return map;
        for (String param : query.split("&")) {
            String[] kv = param.split("=", 2);
            if (kv.length == 2) {
                map.put(kv[0], kv[1]);
            }
        }
        return map;
    }
}
