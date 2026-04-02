package dev.hytalemodding.api.handlers;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import dev.hytalemodding.ExamplePlugin;
import dev.hytalemodding.api.HttpApiServer;
import dev.hytalemodding.api.JsonUtil;

import java.io.IOException;
import java.util.Map;

/**
 * Handles /api/commands endpoints for listing and executing server commands.
 */
public class CommandHandler implements HttpHandler {

    private final ExamplePlugin plugin;

    public CommandHandler(ExamplePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();

        if (path.endsWith("/list")) {
            if (!HttpApiServer.requireGet(exchange)) return;
            handleList(exchange);
        } else if (path.endsWith("/execute")) {
            if (!HttpApiServer.requirePost(exchange)) return;
            handleExecute(exchange);
        } else {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Unknown command endpoint"));
        }
    }

    private void handleList(HttpExchange exchange) throws IOException {
        // Command registry access is limited — return known registered commands
        // This can be expanded as the Hytale API exposes more command introspection
        StringBuilder json = new StringBuilder("[");
        json.append("{\"name\":\"example\",\"description\":\"An example command\"}");
        json.append("]");
        HttpApiServer.sendJson(exchange, 200, json.toString());
    }

    private void handleExecute(HttpExchange exchange) throws IOException {
        Map<String, String> body = HttpApiServer.parseJsonBody(exchange);
        String command = body.get("command");

        if (command == null || command.isEmpty()) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Missing command"));
            return;
        }

        // Command execution via the plugin's command system
        // Note: The Hytale API may require a CommandSource/context for execution.
        // This is a placeholder — actual implementation depends on command API availability.
        HttpApiServer.sendJson(exchange, 501, JsonUtil.errorJson("Command execution not yet implemented — requires CommandSource context"));
    }
}
