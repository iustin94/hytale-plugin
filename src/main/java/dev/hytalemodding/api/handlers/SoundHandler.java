package dev.hytalemodding.api.handlers;

import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import dev.hytalemodding.api.HttpApiServer;
import dev.hytalemodding.api.JsonUtil;

import java.io.IOException;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public class SoundHandler implements HttpHandler {

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();

    private record AmbientZone(
            String key, String soundId, String worldId,
            double x, double y, double z,
            double minX, double minZ, double maxX, double maxZ,
            int interval, ScheduledFuture<?> task
    ) {}

    private final ConcurrentHashMap<String, AmbientZone> ambientZones = new ConcurrentHashMap<>();

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();

        if (path.endsWith("/list")) {
            if (!HttpApiServer.requireGet(exchange)) return;
            handleList(exchange);
        } else if (path.endsWith("/categories")) {
            if (!HttpApiServer.requireGet(exchange)) return;
            handleCategories(exchange);
        } else if (path.endsWith("/play")) {
            if (!HttpApiServer.requirePost(exchange)) return;
            handlePlay(exchange);
        } else if (path.endsWith("/zones")) {
            if (!HttpApiServer.requireGet(exchange)) return;
            handleZonesList(exchange);
        } else if (path.endsWith("/ambient")) {
            if (!HttpApiServer.requirePost(exchange)) return;
            handleAmbient(exchange);
        } else if (path.endsWith("/ambient/stop")) {
            if (!HttpApiServer.requirePost(exchange)) return;
            handleAmbientStop(exchange);
        } else {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Unknown sound endpoint"));
        }
    }

    private void handleList(HttpExchange exchange) throws IOException {
        var assetMap = SoundEvent.getAssetMap();
        if (assetMap == null) {
            HttpApiServer.sendJson(exchange, 200, "{}");
            return;
        }

        TreeMap<String, TreeSet<String>> grouped = new TreeMap<>();
        for (var entry : assetMap.getAssetMap().entrySet()) {
            String id = String.valueOf(entry.getKey());
            String group = id.contains("_") ? id.substring(0, id.indexOf('_')) : id;
            grouped.computeIfAbsent(group, k -> new TreeSet<>()).add(id);
        }

        StringBuilder json = new StringBuilder("{");
        boolean firstGroup = true;
        for (var entry : grouped.entrySet()) {
            if (!firstGroup) json.append(',');
            firstGroup = false;
            json.append(JsonUtil.quoted(entry.getKey())).append(":[");
            boolean firstItem = true;
            for (String item : entry.getValue()) {
                if (!firstItem) json.append(',');
                firstItem = false;
                json.append(JsonUtil.quoted(item));
            }
            json.append(']');
        }
        json.append("}");
        HttpApiServer.sendJson(exchange, 200, json.toString());
    }

    private void handleCategories(HttpExchange exchange) throws IOException {
        StringBuilder json = new StringBuilder("[");
        SoundCategory[] categories = SoundCategory.values();
        for (int i = 0; i < categories.length; i++) {
            if (i > 0) json.append(',');
            json.append(JsonUtil.quoted(categories[i].name()));
        }
        json.append("]");
        HttpApiServer.sendJson(exchange, 200, json.toString());
    }

    private void handlePlay(HttpExchange exchange) throws IOException {
        Map<String, String> body = HttpApiServer.parseJsonBody(exchange);
        String soundId = body.get("sound");
        String worldId = body.getOrDefault("world", "default");
        String category = body.getOrDefault("category", "SFX");

        if (soundId == null) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Missing sound"));
            return;
        }

        double x, y, z;
        try {
            x = Double.parseDouble(body.get("x"));
            y = Double.parseDouble(body.get("y"));
            z = Double.parseDouble(body.get("z"));
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Invalid x, y, z"));
            return;
        }

        World world = Universe.get().getWorld(worldId);
        if (world == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("World not found"));
            return;
        }

        var assetMap = SoundEvent.getAssetMap();
        int index = assetMap.getIndex(soundId);
        if (index < 0) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Sound not found: " + soundId));
            return;
        }

        SoundCategory soundCat;
        try {
            soundCat = SoundCategory.valueOf(category);
        } catch (Exception e) {
            soundCat = SoundCategory.SFX;
        }

        SoundCategory finalCat = soundCat;
        CompletableFuture<String> future = new CompletableFuture<>();

        world.execute(() -> {
            try {
                Store<EntityStore> store = world.getEntityStore().getStore();
                SoundUtil.playSoundEvent3d(index, finalCat, x, y, z, store);
                future.complete("{\"success\":true}");
            } catch (Exception e) {
                future.complete(JsonUtil.errorJson("Failed to play sound: " + e.getMessage()));
            }
        });

        try {
            String result = future.get(5, TimeUnit.SECONDS);
            int status = result.contains("\"error\"") ? 500 : 200;
            HttpApiServer.sendJson(exchange, status, result);
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 500, JsonUtil.errorJson("Timeout"));
        }
    }

    private void handleAmbient(HttpExchange exchange) throws IOException {
        Map<String, String> body = HttpApiServer.parseJsonBody(exchange);
        String soundId = body.get("sound");
        String worldId = body.getOrDefault("world", "default");
        int intervalSeconds = 5;
        try {
            intervalSeconds = Integer.parseInt(body.getOrDefault("interval", "5"));
        } catch (Exception ignored) {}

        if (soundId == null) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Missing sound"));
            return;
        }

        double x, y, z;
        try {
            x = Double.parseDouble(body.get("x"));
            y = Double.parseDouble(body.get("y"));
            z = Double.parseDouble(body.get("z"));
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Invalid x, y, z"));
            return;
        }

        // Area bounds (optional — defaults to point)
        double minX = x, minZ = z, maxX = x, maxZ = z;
        try {
            if (body.containsKey("minX")) minX = Double.parseDouble(body.get("minX"));
            if (body.containsKey("minZ")) minZ = Double.parseDouble(body.get("minZ"));
            if (body.containsKey("maxX")) maxX = Double.parseDouble(body.get("maxX"));
            if (body.containsKey("maxZ")) maxZ = Double.parseDouble(body.get("maxZ"));
        } catch (Exception ignored) {}

        World world = Universe.get().getWorld(worldId);
        if (world == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("World not found"));
            return;
        }

        var assetMap = SoundEvent.getAssetMap();
        int index = assetMap.getIndex(soundId);
        if (index < 0) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Sound not found: " + soundId));
            return;
        }

        String key = String.format("%s@%.0f,%.0f,%.0f", soundId, x, y, z);

        // Stop existing zone at same key
        AmbientZone existing = ambientZones.remove(key);
        if (existing != null) existing.task.cancel(false);

        // Schedule repeating sound
        ScheduledFuture<?> task = HytaleServer.SCHEDULED_EXECUTOR.scheduleAtFixedRate(() -> {
            world.execute(() -> {
                try {
                    Store<EntityStore> store = world.getEntityStore().getStore();
                    SoundUtil.playSoundEvent3d(index, SoundCategory.Ambient, x, y, z, store);
                } catch (Exception e) {
                    LOGGER.atWarning().log("[SoundHandler] Ambient loop error: %s", e.getMessage());
                }
            });
        }, 0, intervalSeconds, TimeUnit.SECONDS);

        AmbientZone zone = new AmbientZone(key, soundId, worldId, x, y, z, minX, minZ, maxX, maxZ, intervalSeconds, task);
        ambientZones.put(key, zone);

        LOGGER.atInfo().log("[SoundHandler] Started ambient: %s area (%.0f,%.0f)-(%.0f,%.0f)", soundId, minX, minZ, maxX, maxZ);
        HttpApiServer.sendJson(exchange, 200, "{\"success\":true,\"key\":" + JsonUtil.quoted(key) + "}");
    }

    private void handleAmbientStop(HttpExchange exchange) throws IOException {
        Map<String, String> body = HttpApiServer.parseJsonBody(exchange);
        String key = body.get("key");

        if (key != null) {
            AmbientZone zone = ambientZones.remove(key);
            if (zone != null) {
                zone.task.cancel(false);
                HttpApiServer.sendJson(exchange, 200, "{\"success\":true}");
            } else {
                HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Ambient not found: " + key));
            }
        } else {
            // Stop all
            for (var zone : ambientZones.values()) {
                zone.task.cancel(false);
            }
            int count = ambientZones.size();
            ambientZones.clear();
            HttpApiServer.sendJson(exchange, 200, "{\"success\":true,\"stopped\":" + count + "}");
        }
    }

    private void handleZonesList(HttpExchange exchange) throws IOException {
        Map<String, String> params = HttpApiServer.parseQuery(exchange.getRequestURI().getQuery());
        String worldFilter = params.getOrDefault("world", "");

        StringBuilder json = new StringBuilder("[");
        boolean first = true;
        for (AmbientZone zone : ambientZones.values()) {
            if (!worldFilter.isEmpty() && !zone.worldId.equals(worldFilter)) continue;

            if (!first) json.append(',');
            first = false;

            json.append("{\"key\":").append(JsonUtil.quoted(zone.key))
                .append(",\"sound\":").append(JsonUtil.quoted(zone.soundId))
                .append(",\"world\":").append(JsonUtil.quoted(zone.worldId))
                .append(",\"x\":").append(zone.x)
                .append(",\"y\":").append(zone.y)
                .append(",\"z\":").append(zone.z)
                .append(",\"minX\":").append(zone.minX)
                .append(",\"minZ\":").append(zone.minZ)
                .append(",\"maxX\":").append(zone.maxX)
                .append(",\"maxZ\":").append(zone.maxZ)
                .append(",\"interval\":").append(zone.interval)
                .append('}');
        }
        json.append("]");
        HttpApiServer.sendJson(exchange, 200, json.toString());
    }
}
