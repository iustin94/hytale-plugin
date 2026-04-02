package dev.hytalemodding.api.handlers;

import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3f;
import com.hypixel.hytale.math.vector.Vector3i;
import com.hypixel.hytale.server.core.prefab.PrefabStore;
import com.hypixel.hytale.server.core.prefab.selection.standard.BlockSelection;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.NPCPlugin;

import java.nio.file.Path;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.hypixel.hytale.logger.HytaleLogger;
import dev.hytalemodding.api.HttpApiServer;
import dev.hytalemodding.api.JsonUtil;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class PlaceHandler implements HttpHandler {

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!HttpApiServer.requirePost(exchange)) return;

        Map<String, String> body = HttpApiServer.parseJsonBody(exchange);

        String category = body.get("category");
        String id = body.get("id");
        String worldId = body.getOrDefault("world", "default");

        if (category == null || id == null) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Missing category or id"));
            return;
        }

        double x, y, z;
        try {
            x = Double.parseDouble(body.get("x"));
            y = Double.parseDouble(body.get("y"));
            z = Double.parseDouble(body.get("z"));
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Invalid x, y, z coordinates"));
            return;
        }

        World world = Universe.get().getWorld(worldId);
        if (world == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("World not found: " + worldId));
            return;
        }

        CompletableFuture<String> future = new CompletableFuture<>();

        world.execute(() -> {
            try {
                switch (category) {
                    case "npcs" -> placeNpc(world, id, x, y, z, future);
                    case "prefabs" -> placePrefab(world, id, x, y, z, future);
                    default -> future.complete(JsonUtil.errorJson("Unknown category: " + category));
                }
            } catch (Exception e) {
                future.complete(JsonUtil.errorJson("Placement failed: " + e.getMessage()));
            }
        });

        try {
            String result = future.get(10, TimeUnit.SECONDS);
            int status = result.contains("\"error\"") ? 500 : 200;
            HttpApiServer.sendJson(exchange, status, result);
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 500, JsonUtil.errorJson("Timeout placing asset"));
        }
    }

    private void placeNpc(World world, String npcType, double x, double y, double z, CompletableFuture<String> future) {
        Store<EntityStore> store = world.getEntityStore().getStore();
        var result = NPCPlugin.get().spawnNPC(store, npcType, null, new Vector3d(x, y + 1, z), new Vector3f(0, 0, 0));
        if (result != null) {
            future.complete("{\"success\":true}");
        } else {
            future.complete(JsonUtil.errorJson("Failed to spawn NPC: " + npcType));
        }
    }

    private void placePrefab(World world, String prefabId, double x, double y, double z, CompletableFuture<String> future) {
        try {
            LOGGER.atInfo().log("[PlaceHandler] Placing prefab: %s at %.1f, %.1f, %.1f", prefabId, x, y, z);
            PrefabStore prefabStore = PrefabStore.get();
            BlockSelection prefab = null;

            // Try loading as a direct file path (absolute or relative)
            Path filePath = Path.of(prefabId);
            if (!filePath.isAbsolute()) {
                // Resolve relative to server prefabs directory
                Path serverPrefabs = prefabStore.getServerPrefabsPath();
                filePath = serverPrefabs.resolve(prefabId);
            }
            LOGGER.atInfo().log("[PlaceHandler] Resolved path: %s (exists: %s)", filePath, java.nio.file.Files.exists(filePath));

            // Try with .json extension if not already present
            if (!java.nio.file.Files.exists(filePath) && !prefabId.endsWith(".json")) {
                Path withJson = filePath.resolveSibling(filePath.getFileName() + ".json");
                Path withPrefabJson = filePath.resolveSibling(filePath.getFileName() + ".prefab.json");
                if (java.nio.file.Files.exists(withJson)) filePath = withJson;
                else if (java.nio.file.Files.exists(withPrefabJson)) filePath = withPrefabJson;
            }

            LOGGER.atInfo().log("[PlaceHandler] Final path: %s (exists: %s)", filePath, java.nio.file.Files.exists(filePath));

            try {
                prefab = prefabStore.getPrefab(filePath);
            } catch (Exception e) {
                LOGGER.atWarning().log("[PlaceHandler] getPrefab failed: %s", e.getMessage());
            }

            // Fallback: try name-based lookups
            if (prefab == null) {
                LOGGER.atInfo().log("[PlaceHandler] Trying name-based lookups");
                try { prefab = prefabStore.getServerPrefab(prefabId); } catch (Exception ignored) {}
                if (prefab == null) {
                    try { prefab = prefabStore.getAssetPrefabFromAnyPack(prefabId); } catch (Exception ignored) {}
                }
            }

            if (prefab == null) {
                LOGGER.atWarning().log("[PlaceHandler] Prefab not found: %s", prefabId);
                future.complete(JsonUtil.errorJson("Prefab not found: " + prefabId));
                return;
            }

            int px = (int) x;
            int py = (int) y;
            int pz = (int) z;
            LOGGER.atInfo().log("[PlaceHandler] Placing at %d, %d, %d", px, py, pz);
            prefab.setPosition(px, py, pz);
            Store<EntityStore> store = world.getEntityStore().getStore();
            prefab.placeNoReturn(world, new Vector3i(px, py, pz), store);
            LOGGER.atInfo().log("[PlaceHandler] Prefab placed successfully");
            future.complete("{\"success\":true}");
        } catch (Exception e) {
            LOGGER.atSevere().withCause(e).log("[PlaceHandler] Prefab placement failed");
            future.complete(JsonUtil.errorJson("Prefab place error: " + e.getClass().getSimpleName() + ": " + e.getMessage()));
        }
    }
}
