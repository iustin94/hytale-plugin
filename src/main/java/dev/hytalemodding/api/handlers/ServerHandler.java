package dev.hytalemodding.api.handlers;

import com.hypixel.hytale.server.core.universe.Universe;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import dev.hytalemodding.ExamplePlugin;
import dev.hytalemodding.api.HttpApiServer;
import dev.hytalemodding.api.JsonUtil;

import java.io.IOException;

/**
 * Handles /api/server endpoints for server info and configuration.
 */
public class ServerHandler implements HttpHandler {

    private final ExamplePlugin plugin;

    public ServerHandler(ExamplePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();

        if (path.endsWith("/info")) {
            if (!HttpApiServer.requireGet(exchange)) return;
            handleInfo(exchange);
        } else if (path.endsWith("/config")) {
            if (!HttpApiServer.requireGet(exchange)) return;
            handleConfig(exchange);
        } else {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Unknown server endpoint"));
        }
    }

    private void handleInfo(HttpExchange exchange) throws IOException {
        try {
            var players = Universe.get().getPlayers();
            long playerCount = players.stream()
                    .filter(p -> p.isValid())
                    .count();

            String json = "{\"playerCount\":" + playerCount
                    + ",\"pluginVersion\":\"1.0.0\"}";
            HttpApiServer.sendJson(exchange, 200, json);
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 500, JsonUtil.errorJson("Failed to get server info: " + e.getMessage()));
        }
    }

    private void handleConfig(HttpExchange exchange) throws IOException {
        try {
            String json = "{\"port\":8080}";
            HttpApiServer.sendJson(exchange, 200, json);
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 500, JsonUtil.errorJson("Failed to read config: " + e.getMessage()));
        }
    }
}
