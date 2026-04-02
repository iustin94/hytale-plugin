package dev.hytalemodding.api.handlers;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatValue;
import com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.modules.chat.Message;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import dev.hytalemodding.api.EntityLookup;
import dev.hytalemodding.api.HttpApiServer;
import dev.hytalemodding.api.JsonUtil;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class PlayersHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();

        // GET /api/players -> list
        if (path.equals("/api/players") || path.equals("/api/players/")) {
            if (!HttpApiServer.requireGet(exchange)) return;
            handleList(exchange);
            return;
        }

        // Extract UUID: /api/players/{uuid}[/sub]
        String uuid = HttpApiServer.extractPathParam(path, "/api/players/");
        String subPath = HttpApiServer.extractSubPath(path, "/api/players/");

        if (uuid == null || uuid.isEmpty()) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Missing player UUID"));
            return;
        }

        switch (subPath) {
            case "" -> {
                if (!HttpApiServer.requireGet(exchange)) return;
                handleGetPlayer(exchange, uuid);
            }
            case "/stats" -> {
                String method = exchange.getRequestMethod().toUpperCase();
                if ("GET".equals(method)) {
                    handleGetStats(exchange, uuid);
                } else if ("POST".equals(method) || "OPTIONS".equals(method)) {
                    if (!HttpApiServer.requirePost(exchange)) return;
                    handleSetStats(exchange, uuid);
                } else {
                    HttpApiServer.sendJson(exchange, 405, JsonUtil.errorJson("Method not allowed"));
                }
            }
            case "/teleport" -> {
                if (!HttpApiServer.requirePost(exchange)) return;
                handleTeleport(exchange, uuid);
            }
            case "/message" -> {
                if (!HttpApiServer.requirePost(exchange)) return;
                handleMessage(exchange, uuid);
            }
            case "/kick" -> {
                if (!HttpApiServer.requirePost(exchange)) return;
                handleKick(exchange, uuid);
            }
            default -> HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Unknown player endpoint: " + subPath));
        }
    }

    // ─── GET /api/players ─────────────────────────────────────────────

    private void handleList(HttpExchange exchange) throws IOException {
        Map<String, String> params = HttpApiServer.parseQuery(exchange.getRequestURI().getQuery());
        boolean includeStats = "true".equalsIgnoreCase(params.getOrDefault("includeStats", "false"));
        int[] pagination = HttpApiServer.parsePagination(params);
        int offset = pagination[0];
        int limit = pagination[1];

        List<PlayerRef> players = Universe.get().getPlayers();
        List<PlayerRef> valid = players.stream().filter(PlayerRef::isValid).toList();

        int total = valid.size();
        int end = Math.min(offset + limit, total);

        StringBuilder json = new StringBuilder("[");
        boolean first = true;

        for (int idx = offset; idx < end; idx++) {
            PlayerRef player = valid.get(idx);
            if (!first) json.append(',');
            first = false;
            appendPlayerJson(json, player, includeStats);
        }

        json.append("]");
        HttpApiServer.sendPaginatedJson(exchange, total, offset, limit, json.toString());
    }

    // ─── GET /api/players/{uuid} ──────────────────────────────────────

    private void handleGetPlayer(HttpExchange exchange, String uuid) throws IOException {
        PlayerRef player = EntityLookup.findPlayerByUuid(uuid);
        if (player == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Player not found: " + uuid));
            return;
        }

        StringBuilder json = new StringBuilder();
        appendPlayerJson(json, player, true);
        HttpApiServer.sendJson(exchange, 200, json.toString());
    }

    // ─── GET /api/players/{uuid}/stats ────────────────────────────────

    private void handleGetStats(HttpExchange exchange, String uuid) throws IOException {
        PlayerRef player = EntityLookup.findPlayerByUuid(uuid);
        if (player == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Player not found: " + uuid));
            return;
        }

        String worldId = player.getWorldUuid() != null ? player.getWorldUuid().toString() : "default";
        World world = Universe.get().getWorld(worldId);
        if (world == null) {
            HttpApiServer.sendJson(exchange, 500, JsonUtil.errorJson("Player world not found"));
            return;
        }

        CompletableFuture<String> future = new CompletableFuture<>();
        world.execute(() -> {
            try {
                Ref<EntityStore> ref = EntityLookup.findEntityByUuid(world, uuid);
                if (ref == null || !ref.validate()) {
                    future.complete(JsonUtil.errorJson("Player entity not found in world"));
                    return;
                }
                Store<EntityStore> store = world.getEntityStore().getStore();
                EntityStatMap stats = store.getComponent(ref, EntityStatMap.getComponentType());
                if (stats == null) {
                    future.complete(JsonUtil.errorJson("Player has no stats"));
                    return;
                }
                future.complete(buildStatsJson(stats));
            } catch (Exception e) {
                future.complete(JsonUtil.errorJson("Failed to read stats: " + e.getMessage()));
            }
        });

        try {
            String result = future.get(10, TimeUnit.SECONDS);
            int status = result.contains("\"error\"") ? 500 : 200;
            HttpApiServer.sendJson(exchange, status, result);
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 504, JsonUtil.errorJson("Timeout reading stats"));
        }
    }

    // ─── POST /api/players/{uuid}/stats ───────────────────────────────

    private void handleSetStats(HttpExchange exchange, String uuid) throws IOException {
        PlayerRef player = EntityLookup.findPlayerByUuid(uuid);
        if (player == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Player not found: " + uuid));
            return;
        }

        Map<String, String> body = HttpApiServer.parseJsonBody(exchange);
        String statName = body.get("stat");
        String action = body.getOrDefault("action", "set");

        if (statName == null) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Missing stat field"));
            return;
        }

        int statIndex = resolveStatIndex(statName);
        if (statIndex < 0) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Unknown stat: " + statName));
            return;
        }

        double value = 0;
        if (!"maximize".equals(action) && !"reset".equals(action)) {
            try {
                value = Double.parseDouble(body.get("value"));
            } catch (Exception e) {
                HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Missing or invalid value"));
                return;
            }
        }

        String worldId = player.getWorldUuid() != null ? player.getWorldUuid().toString() : "default";
        World world = Universe.get().getWorld(worldId);
        if (world == null) {
            HttpApiServer.sendJson(exchange, 500, JsonUtil.errorJson("Player world not found"));
            return;
        }

        double finalValue = value;
        CompletableFuture<String> future = new CompletableFuture<>();
        world.execute(() -> {
            try {
                Ref<EntityStore> ref = EntityLookup.findEntityByUuid(world, uuid);
                if (ref == null || !ref.validate()) {
                    future.complete(JsonUtil.errorJson("Player entity not found in world"));
                    return;
                }
                Store<EntityStore> store = world.getEntityStore().getStore();
                EntityStatMap stats = store.getComponent(ref, EntityStatMap.getComponentType());
                if (stats == null) {
                    future.complete(JsonUtil.errorJson("Player has no stats"));
                    return;
                }

                switch (action) {
                    case "set" -> stats.setStatValue(statIndex, (float) finalValue);
                    case "add" -> stats.addStatValue(statIndex, (float) finalValue);
                    case "subtract" -> stats.subtractStatValue(statIndex, (float) finalValue);
                    case "maximize" -> stats.maximizeStatValue(statIndex);
                    case "reset" -> stats.resetStatValue(statIndex);
                    default -> {
                        future.complete(JsonUtil.errorJson("Unknown action: " + action));
                        return;
                    }
                }

                EntityStatValue val = stats.get(statIndex);
                String result = "{\"success\":true,\"stat\":" + JsonUtil.quoted(statName)
                        + ",\"current\":" + (val != null ? val.get() : 0)
                        + ",\"max\":" + (val != null ? val.getMax() : 0) + "}";
                future.complete(result);
            } catch (Exception e) {
                future.complete(JsonUtil.errorJson("Failed to modify stat: " + e.getMessage()));
            }
        });

        try {
            String result = future.get(10, TimeUnit.SECONDS);
            int status = result.contains("\"error\"") ? 500 : 200;
            HttpApiServer.sendJson(exchange, status, result);
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 504, JsonUtil.errorJson("Timeout modifying stat"));
        }
    }

    // ─── POST /api/players/{uuid}/teleport ────────────────────────────

    private void handleTeleport(HttpExchange exchange, String uuid) throws IOException {
        PlayerRef player = EntityLookup.findPlayerByUuid(uuid);
        if (player == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Player not found: " + uuid));
            return;
        }

        Map<String, String> body = HttpApiServer.parseJsonBody(exchange);
        double x, y, z;
        try {
            x = Double.parseDouble(body.get("x"));
            y = Double.parseDouble(body.get("y"));
            z = Double.parseDouble(body.get("z"));
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Invalid x, y, z coordinates"));
            return;
        }

        String worldId = body.getOrDefault("world",
                player.getWorldUuid() != null ? player.getWorldUuid().toString() : "default");
        World world = Universe.get().getWorld(worldId);
        if (world == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("World not found: " + worldId));
            return;
        }

        CompletableFuture<String> future = new CompletableFuture<>();
        world.execute(() -> {
            try {
                Ref<EntityStore> ref = EntityLookup.findEntityByUuid(world, uuid);
                if (ref == null || !ref.validate()) {
                    future.complete(JsonUtil.errorJson("Player entity not found in world"));
                    return;
                }
                Store<EntityStore> store = world.getEntityStore().getStore();
                var transform = store.getComponent(ref, com.hypixel.hytale.server.core.modules.entity.component.TransformComponent.getComponentType());
                if (transform != null) {
                    transform.setPosition(new Vector3d(x, y, z));
                }
                future.complete(JsonUtil.successJson());
            } catch (Exception e) {
                future.complete(JsonUtil.errorJson("Teleport failed: " + e.getMessage()));
            }
        });

        try {
            String result = future.get(10, TimeUnit.SECONDS);
            int status = result.contains("\"error\"") ? 500 : 200;
            HttpApiServer.sendJson(exchange, status, result);
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 504, JsonUtil.errorJson("Timeout teleporting player"));
        }
    }

    // ─── POST /api/players/{uuid}/message ─────────────────────────────

    private void handleMessage(HttpExchange exchange, String uuid) throws IOException {
        PlayerRef player = EntityLookup.findPlayerByUuid(uuid);
        if (player == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Player not found: " + uuid));
            return;
        }

        Map<String, String> body = HttpApiServer.parseJsonBody(exchange);
        String message = body.get("message");
        if (message == null || message.isEmpty()) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Missing message"));
            return;
        }

        try {
            player.getPlayer().sendMessage(Message.raw(message));
            HttpApiServer.sendJson(exchange, 200, JsonUtil.successJson());
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 500, JsonUtil.errorJson("Failed to send message: " + e.getMessage()));
        }
    }

    // ─── POST /api/players/{uuid}/kick ────────────────────────────────

    private void handleKick(HttpExchange exchange, String uuid) throws IOException {
        PlayerRef player = EntityLookup.findPlayerByUuid(uuid);
        if (player == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Player not found: " + uuid));
            return;
        }

        try {
            player.disconnect();
            HttpApiServer.sendJson(exchange, 200, JsonUtil.successJson());
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 500, JsonUtil.errorJson("Failed to kick player: " + e.getMessage()));
        }
    }

    // ─── Helpers ──────────────────────────────────────────────────────

    private void appendPlayerJson(StringBuilder json, PlayerRef player, boolean includeStats) {
        Transform transform = player.getTransform();
        Vector3d pos = (transform != null) ? transform.getPosition() : null;

        json.append("{\"uuid\":").append(JsonUtil.quoted(player.getUuid().toString()))
            .append(",\"name\":").append(JsonUtil.quoted(player.getUsername()));

        if (pos != null) {
            json.append(",\"x\":").append(pos.getX())
                .append(",\"y\":").append(pos.getY())
                .append(",\"z\":").append(pos.getZ());
        }

        json.append(",\"world\":").append(JsonUtil.quoted(
                player.getWorldUuid() != null ? player.getWorldUuid().toString() : "unknown"));

        if (includeStats) {
            // Stats require world thread access — for list, we skip unless explicitly requested
            // For single player detail, we include a note
            json.append(",\"stats\":null");
        }

        json.append('}');
    }

    static String buildStatsJson(EntityStatMap stats) {
        StringBuilder json = new StringBuilder("{");
        appendStat(json, "health", stats, DefaultEntityStatTypes.getHealth(), true);
        appendStat(json, "stamina", stats, DefaultEntityStatTypes.getStamina(), false);
        appendStat(json, "mana", stats, DefaultEntityStatTypes.getMana(), false);
        appendStat(json, "oxygen", stats, DefaultEntityStatTypes.getOxygen(), false);
        json.append("}");
        return json.toString();
    }

    static void appendStat(StringBuilder json, String name, EntityStatMap stats, int index, boolean first) {
        EntityStatValue val = stats.get(index);
        if (!first) json.append(',');
        json.append(JsonUtil.quoted(name)).append(':');
        if (val != null) {
            json.append("{\"current\":").append(val.get())
                .append(",\"max\":").append(val.getMax())
                .append('}');
        } else {
            json.append("null");
        }
    }

    static int resolveStatIndex(String name) {
        return switch (name.toLowerCase()) {
            case "health" -> DefaultEntityStatTypes.getHealth();
            case "stamina" -> DefaultEntityStatTypes.getStamina();
            case "mana" -> DefaultEntityStatTypes.getMana();
            case "oxygen" -> DefaultEntityStatTypes.getOxygen();
            default -> -1;
        };
    }
}
