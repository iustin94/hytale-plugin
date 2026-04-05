package dev.hytalemodding.api.handlers;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import dev.hytalemodding.api.DashboardRegistry;
import dev.hytalemodding.api.DashboardSchemaProvider;
import dev.hytalemodding.api.HttpApiServer;
import dev.hytalemodding.api.JsonUtil;

import java.io.IOException;
import java.util.List;
import java.util.Map;

public class PluginsHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();

        // GET /api/plugins -> list all providers
        if (path.equals("/api/plugins") || path.equals("/api/plugins/")) {
            if (!HttpApiServer.requireGet(exchange)) return;
            handleListPlugins(exchange);
            return;
        }

        // Extract plugin ID: /api/plugins/{pluginId}/...
        String pluginId = HttpApiServer.extractPathParam(path, "/api/plugins/");
        if (pluginId == null || pluginId.isEmpty()) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Plugin not specified"));
            return;
        }

        String subPath = HttpApiServer.extractSubPath(path, "/api/plugins/");

        DashboardSchemaProvider provider = DashboardRegistry.get(pluginId);
        if (provider == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Plugin not found: " + pluginId));
            return;
        }

        // GET /api/plugins/{id}/schema
        if ("/schema".equals(subPath)) {
            if (!HttpApiServer.requireGet(exchange)) return;
            handleSchema(exchange, provider);
            return;
        }

        // POST /api/plugins/{id}/actions/{actionId} — entity-less actions
        if (subPath.startsWith("/actions/")) {
            if (!HttpApiServer.requireMethod(exchange, "POST")) return;
            String actionId = subPath.substring("/actions/".length());
            if (actionId.isEmpty()) {
                HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Action ID required"));
                return;
            }
            handleExecuteAction(exchange, provider, actionId, null);
            return;
        }

        // /api/plugins/{id}/entities or /api/plugins/{id}/entities/{entityId}
        if (subPath.startsWith("/entities")) {
            String entityPath = subPath.substring("/entities".length());

            // GET /api/plugins/{id}/entities
            if (entityPath.isEmpty() || entityPath.equals("/")) {
                if (!HttpApiServer.requireGet(exchange)) return;
                handleListEntities(exchange, provider);
                return;
            }

            // /api/plugins/{id}/entities/{entityId}...
            String entityId = entityPath.startsWith("/") ? entityPath.substring(1) : entityPath;
            String entitySubPath = "";
            int slash = entityId.indexOf('/');
            if (slash >= 0) {
                entitySubPath = entityId.substring(slash);
                entityId = entityId.substring(0, slash);
            }

            if (entityId.isEmpty()) {
                HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Entity ID required"));
                return;
            }

            // POST /api/plugins/{id}/entities/{eid}/actions/{actionId} — entity-bound actions
            if (entitySubPath.startsWith("/actions/")) {
                if (!HttpApiServer.requireMethod(exchange, "POST")) return;
                String actionId = entitySubPath.substring("/actions/".length());
                if (actionId.isEmpty()) {
                    HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Action ID required"));
                    return;
                }
                handleExecuteAction(exchange, provider, actionId, entityId);
                return;
            }

            String method = exchange.getRequestMethod().toUpperCase();

            if ("GET".equals(method)) {
                handleGetEntity(exchange, provider, entityId);
            } else if ("POST".equals(method)) {
                handleUpdateEntity(exchange, provider, entityId);
            } else if ("OPTIONS".equals(method)) {
                HttpApiServer.requireMethod(exchange, "GET", "POST");
            } else {
                HttpApiServer.sendJson(exchange, 405, JsonUtil.errorJson("Method not allowed"));
            }
            return;
        }

        HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Unknown path: " + subPath));
    }

    private void handleListPlugins(HttpExchange exchange) throws IOException {
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (DashboardSchemaProvider provider : DashboardRegistry.getAll()) {
            if (!first) sb.append(',');
            first = false;
            sb.append("{");
            sb.append("\"pluginId\":").append(JsonUtil.quoted(provider.getPluginId())).append(',');
            sb.append("\"pluginName\":").append(JsonUtil.quoted(provider.getPluginName())).append(',');
            sb.append("\"version\":").append(JsonUtil.quoted(provider.getVersion())).append(',');
            sb.append("\"entityType\":").append(JsonUtil.quoted(provider.getEntityType())).append(',');
            sb.append("\"entityLabel\":").append(JsonUtil.quoted(provider.getEntityLabel())).append(',');
            sb.append("\"available\":true");
            sb.append("}");
        }
        sb.append("]");
        HttpApiServer.sendJson(exchange, 200, sb.toString());
    }

    private void handleSchema(HttpExchange exchange, DashboardSchemaProvider provider) throws IOException {
        Map<String, Object> schema = provider.buildSchema();
        HttpApiServer.sendJson(exchange, 200, JsonUtil.toJson(schema));
    }

    private void handleListEntities(HttpExchange exchange, DashboardSchemaProvider provider) throws IOException {
        Map<String, String> params = HttpApiServer.parseQuery(exchange.getRequestURI().getQuery());
        int[] pagination = HttpApiServer.parsePagination(params);
        int offset = pagination[0];
        int limit = pagination[1];

        List<Map<String, Object>> all = provider.listEntities();
        int total = all.size();
        int end = Math.min(offset + limit, total);
        List<Map<String, Object>> page = (offset < total) ? all.subList(offset, end) : List.of();

        StringBuilder sb = new StringBuilder("{");
        sb.append("\"total\":").append(total).append(',');
        sb.append("\"offset\":").append(offset).append(',');
        sb.append("\"limit\":").append(limit).append(',');
        sb.append("\"data\":").append(JsonUtil.toJson(page));
        sb.append('}');
        HttpApiServer.sendJson(exchange, 200, sb.toString());
    }

    private void handleGetEntity(HttpExchange exchange, DashboardSchemaProvider provider, String entityId) throws IOException {
        Map<String, Object> values = provider.getEntityValues(entityId);
        if (values.isEmpty()) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Entity not found: " + entityId));
            return;
        }
        HttpApiServer.sendJson(exchange, 200, JsonUtil.toJson(values));
    }

    private void handleUpdateEntity(HttpExchange exchange, DashboardSchemaProvider provider, String entityId) throws IOException {
        Map<String, String> body = HttpApiServer.parseJsonBodyValues(exchange);
        if (body.isEmpty()) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("No values provided. Expected: {\"values\":{\"field\":\"value\"}}"));
            return;
        }

        List<String> errors = provider.updateEntity(entityId, body);
        if (errors.isEmpty()) {
            HttpApiServer.sendJson(exchange, 200, JsonUtil.successJson());
        } else {
            StringBuilder sb = new StringBuilder("{\"success\":false,\"errors\":");
            sb.append(JsonUtil.toJson(errors));
            sb.append('}');
            HttpApiServer.sendJson(exchange, 400, sb.toString());
        }
    }

    private void handleExecuteAction(HttpExchange exchange, DashboardSchemaProvider provider,
                                      String actionId, String entityId) throws IOException {
        Map<String, String> parameters = HttpApiServer.parseJsonBodyValues(exchange);
        Map<String, Object> result = provider.executeAction(actionId, entityId, parameters);
        int status = Boolean.TRUE.equals(result.get("success")) ? 200 : 400;
        HttpApiServer.sendJson(exchange, status, JsonUtil.toJson(result));
    }
}
