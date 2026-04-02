package dev.hytalemodding.api.handlers;

import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.math.vector.Vector3i;
import com.hypixel.hytale.protocol.Color;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.prefab.PrefabStore;
import com.hypixel.hytale.server.core.prefab.selection.standard.BlockSelection;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.WorldChunk;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.logger.HytaleLogger;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import dev.hytalemodding.api.HttpApiServer;
import dev.hytalemodding.api.JsonUtil;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Handles /api/worlds endpoints including world listing, info, surface maps,
 * block get/set, chunk info, and prefab placement.
 */
public class WorldsHandler implements HttpHandler {

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static final int DEFAULT_RADIUS = 16;
    private static final int MAX_RADIUS = 256;

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();

        // /api/worlds -> list all worlds
        if (path.equals("/api/worlds") || path.equals("/api/worlds/")) {
            if (!HttpApiServer.requireGet(exchange)) return;
            handleListWorlds(exchange);
            return;
        }

        // Extract world ID: /api/worlds/{id}[/sub]
        String worldId = HttpApiServer.extractPathParam(path, "/api/worlds/");
        String subPath = HttpApiServer.extractSubPath(path, "/api/worlds/");

        if (worldId == null || worldId.isEmpty()) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Missing world ID"));
            return;
        }

        // Dispatch by sub-path
        switch (subPath) {
            case "" -> {
                if (!HttpApiServer.requireGet(exchange)) return;
                handleWorldInfo(exchange, worldId);
            }
            case "/surface" -> {
                if (!HttpApiServer.requireGet(exchange)) return;
                handleSurface(exchange, worldId);
            }
            case "/blocks" -> {
                String method = exchange.getRequestMethod().toUpperCase();
                if ("GET".equals(method)) {
                    handleGetBlock(exchange, worldId);
                } else if ("POST".equals(method) || "OPTIONS".equals(method)) {
                    if (!HttpApiServer.requirePost(exchange)) return;
                    handleSetBlock(exchange, worldId);
                } else {
                    HttpApiServer.sendJson(exchange, 405, JsonUtil.errorJson("Method not allowed"));
                }
            }
            case "/chunks" -> {
                if (!HttpApiServer.requireGet(exchange)) return;
                handleChunkInfo(exchange, worldId);
            }
            case "/prefabs" -> {
                if (!HttpApiServer.requirePost(exchange)) return;
                handlePlacePrefab(exchange, worldId);
            }
            default -> HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Unknown worlds endpoint: " + subPath));
        }
    }

    // ─── GET /api/worlds ──────────────────────────────────────────────

    private void handleListWorlds(HttpExchange exchange) throws IOException {
        try {
            StringBuilder json = new StringBuilder("[");
            boolean first = true;

            // Iterate available worlds from universe
            // Universe doesn't expose a direct world list, so we check known worlds
            // For now, we list the default world and any others we can discover
            var universe = Universe.get();
            var players = universe.getPlayers();

            // Collect unique world IDs from connected players
            Set<String> worldIds = new HashSet<>();
            worldIds.add("default");
            for (var player : players) {
                if (player.isValid() && player.getWorldUuid() != null) {
                    worldIds.add(player.getWorldUuid().toString());
                }
            }

            for (String wId : worldIds) {
                World world = universe.getWorld(wId);
                if (world == null) continue;

                if (!first) json.append(',');
                first = false;

                long playerCount = players.stream()
                        .filter(p -> p.isValid() && wId.equals(
                                p.getWorldUuid() != null ? p.getWorldUuid().toString() : ""))
                        .count();

                json.append("{\"id\":").append(JsonUtil.quoted(wId))
                    .append(",\"playerCount\":").append(playerCount)
                    .append('}');
            }

            json.append("]");
            HttpApiServer.sendJson(exchange, 200, json.toString());
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 500, JsonUtil.errorJson("Failed to list worlds: " + e.getMessage()));
        }
    }

    // ─── GET /api/worlds/{id} ─────────────────────────────────────────

    private void handleWorldInfo(HttpExchange exchange, String worldId) throws IOException {
        World world = Universe.get().getWorld(worldId);
        if (world == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("World not found: " + worldId));
            return;
        }

        var players = Universe.get().getPlayers();
        long playerCount = players.stream()
                .filter(p -> p.isValid() && worldId.equals(
                        p.getWorldUuid() != null ? p.getWorldUuid().toString() : ""))
                .count();

        String json = "{\"id\":" + JsonUtil.quoted(worldId)
                + ",\"playerCount\":" + playerCount + "}";
        HttpApiServer.sendJson(exchange, 200, json);
    }

    // ─── GET /api/worlds/{id}/surface ─────────────────────────────────
    // Absorbed from SurfaceMapHandler

    private void handleSurface(HttpExchange exchange, String worldId) throws IOException {
        Map<String, String> params = HttpApiServer.parseQuery(exchange.getRequestURI().getQuery());

        int centerX, centerZ, radius;
        try {
            centerX = Integer.parseInt(params.getOrDefault("x", "0"));
            centerZ = Integer.parseInt(params.getOrDefault("z", "0"));
            radius = Integer.parseInt(params.getOrDefault("radius", String.valueOf(DEFAULT_RADIUS)));
        } catch (NumberFormatException e) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("x, z, radius must be integers"));
            return;
        }

        if (radius < 1 || radius > MAX_RADIUS) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("radius must be between 1 and " + MAX_RADIUS));
            return;
        }

        World world = Universe.get().getWorld(worldId);
        if (world == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("World not found: " + worldId));
            return;
        }

        int minX = centerX - radius;
        int maxX = centerX + radius;
        int minZ = centerZ - radius;
        int maxZ = centerZ + radius;

        int minChunkX = ChunkUtil.chunkCoordinate(minX);
        int maxChunkX = ChunkUtil.chunkCoordinate(maxX - 1);
        int minChunkZ = ChunkUtil.chunkCoordinate(minZ);
        int maxChunkZ = ChunkUtil.chunkCoordinate(maxZ - 1);

        Set<Long> chunkKeys = new HashSet<>();
        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                chunkKeys.add(ChunkUtil.indexChunk(cx, cz));
            }
        }

        Map<Long, CompletableFuture<WorldChunk>> chunkFutures = new HashMap<>();
        for (long key : chunkKeys) {
            chunkFutures.put(key, world.getChunkAsync(key));
        }

        CompletableFuture<String> resultFuture = CompletableFuture
                .allOf(chunkFutures.values().toArray(new CompletableFuture[0]))
                .thenApply(v -> {
                    Map<Long, WorldChunk> chunks = new HashMap<>();
                    for (var entry : chunkFutures.entrySet()) {
                        WorldChunk chunk = entry.getValue().join();
                        if (chunk != null) {
                            chunks.put(entry.getKey(), chunk);
                        }
                    }
                    return buildSurfaceJson(worldId, centerX, centerZ, radius, minX, maxX, minZ, maxZ, chunks);
                });

        try {
            String result = resultFuture.get(60, TimeUnit.SECONDS);
            int status = result.contains("\"error\"") ? 500 : 200;
            HttpApiServer.sendJson(exchange, status, result);
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 500, JsonUtil.errorJson("Timeout loading chunks"));
        }
    }

    private String buildSurfaceJson(String worldId, int centerX, int centerZ, int radius,
                                     int minX, int maxX, int minZ, int maxZ,
                                     Map<Long, WorldChunk> chunks) {
        int estimatedBlocks = (maxX - minX) * (maxZ - minZ);
        StringBuilder json = new StringBuilder(estimatedBlocks * 40);
        json.append("{\"world\":").append(JsonUtil.quoted(worldId))
            .append(",\"centerX\":").append(centerX)
            .append(",\"centerZ\":").append(centerZ)
            .append(",\"radius\":").append(radius)
            .append(",\"surface\":[");

        boolean first = true;
        long lastChunkKey = Long.MIN_VALUE;
        WorldChunk lastChunk = null;

        for (int bx = minX; bx < maxX; bx++) {
            for (int bz = minZ; bz < maxZ; bz++) {
                long chunkKey = ChunkUtil.indexChunkFromBlock(bx, bz);

                if (chunkKey != lastChunkKey) {
                    lastChunkKey = chunkKey;
                    lastChunk = chunks.get(chunkKey);
                }

                if (lastChunk == null) continue;

                int localX = ChunkUtil.localCoordinate(bx);
                int localZ = ChunkUtil.localCoordinate(bz);
                short surfaceY = lastChunk.getHeight(localX, localZ);

                if (surfaceY < ChunkUtil.MIN_Y) continue;

                BlockType blockType = lastChunk.getBlockType(localX, surfaceY, localZ);
                String blockId = (blockType != null) ? blockType.getId() : "unknown";

                if (!first) json.append(',');
                first = false;

                json.append("{\"x\":").append(bx)
                    .append(",\"z\":").append(bz)
                    .append(",\"y\":").append(surfaceY)
                    .append(",\"block\":").append(JsonUtil.quoted(blockId));

                int fluidId = lastChunk.getFluidId(localX, surfaceY, localZ);
                if (fluidId == 0 && surfaceY + 1 < ChunkUtil.HEIGHT) {
                    fluidId = lastChunk.getFluidId(localX, surfaceY + 1, localZ);
                }

                if (fluidId > 0) {
                    json.append(",\"fluidId\":").append(fluidId);
                    json.append(",\"r\":40,\"g\":100,\"b\":180");
                } else if (blockType != null) {
                    Color color = getMapColor(blockType);
                    if (color != null) {
                        json.append(",\"r\":").append(color.red & 0xFF)
                            .append(",\"g\":").append(color.green & 0xFF)
                            .append(",\"b\":").append(color.blue & 0xFF);
                    }
                }

                json.append('}');
            }
        }

        json.append("]}");
        return json.toString();
    }

    private static Color getMapColor(BlockType blockType) {
        Color[] tintUp = blockType.getTintUp();
        if (tintUp != null && tintUp.length > 0 && tintUp[0] != null) {
            Color c = tintUp[0];
            if ((c.red & 0xFF) != 255 || (c.green & 0xFF) != 255 || (c.blue & 0xFF) != 255) {
                return c;
            }
        }
        return blockType.getParticleColor();
    }

    // ─── GET /api/worlds/{id}/blocks ──────────────────────────────────

    private void handleGetBlock(HttpExchange exchange, String worldId) throws IOException {
        Map<String, String> params = HttpApiServer.parseQuery(exchange.getRequestURI().getQuery());

        int x, y, z;
        try {
            x = Integer.parseInt(params.get("x"));
            y = Integer.parseInt(params.get("y"));
            z = Integer.parseInt(params.get("z"));
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Missing or invalid x, y, z coordinates"));
            return;
        }

        World world = Universe.get().getWorld(worldId);
        if (world == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("World not found: " + worldId));
            return;
        }

        long chunkKey = ChunkUtil.indexChunkFromBlock(x, z);
        try {
            WorldChunk chunk = world.getChunkAsync(chunkKey).get(10, TimeUnit.SECONDS);
            if (chunk == null) {
                HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Chunk not loaded"));
                return;
            }

            int localX = ChunkUtil.localCoordinate(x);
            int localZ = ChunkUtil.localCoordinate(z);
            BlockType blockType = chunk.getBlockType(localX, y, localZ);
            int fluidId = chunk.getFluidId(localX, y, localZ);

            String json = "{\"x\":" + x + ",\"y\":" + y + ",\"z\":" + z
                    + ",\"blockType\":" + JsonUtil.quoted(blockType != null ? blockType.getId() : "air")
                    + ",\"fluidId\":" + fluidId + "}";
            HttpApiServer.sendJson(exchange, 200, json);
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 504, JsonUtil.errorJson("Timeout loading chunk"));
        }
    }

    // ─── POST /api/worlds/{id}/blocks ─────────────────────────────────

    private void handleSetBlock(HttpExchange exchange, String worldId) throws IOException {
        Map<String, String> body = HttpApiServer.parseJsonBody(exchange);

        int x, y, z;
        try {
            x = Integer.parseInt(body.get("x"));
            y = Integer.parseInt(body.get("y"));
            z = Integer.parseInt(body.get("z"));
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Missing or invalid x, y, z"));
            return;
        }

        String blockTypeId = body.get("blockType");
        if (blockTypeId == null || blockTypeId.isEmpty()) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Missing blockType"));
            return;
        }

        var assetMap = BlockType.getAssetMap();
        if (assetMap == null || assetMap.getAssetMap().get(blockTypeId) == null) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Unknown block type: " + blockTypeId));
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
                Store<EntityStore> store = world.getEntityStore().getStore();
                BlockType bt = (BlockType) assetMap.getAssetMap().get(blockTypeId);
                // Use world block set API
                world.setBlockType(x, y, z, bt);
                future.complete(JsonUtil.successJson());
            } catch (Exception e) {
                future.complete(JsonUtil.errorJson("Failed to set block: " + e.getMessage()));
            }
        });

        try {
            String result = future.get(10, TimeUnit.SECONDS);
            int status = result.contains("\"error\"") ? 500 : 200;
            HttpApiServer.sendJson(exchange, status, result);
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 504, JsonUtil.errorJson("Timeout setting block"));
        }
    }

    // ─── GET /api/worlds/{id}/chunks ──────────────────────────────────

    private void handleChunkInfo(HttpExchange exchange, String worldId) throws IOException {
        Map<String, String> params = HttpApiServer.parseQuery(exchange.getRequestURI().getQuery());

        int cx, cz;
        try {
            cx = Integer.parseInt(params.get("cx"));
            cz = Integer.parseInt(params.get("cz"));
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Missing or invalid cx, cz"));
            return;
        }

        World world = Universe.get().getWorld(worldId);
        if (world == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("World not found: " + worldId));
            return;
        }

        long chunkKey = ChunkUtil.indexChunk(cx, cz);
        try {
            WorldChunk chunk = world.getChunkAsync(chunkKey).get(10, TimeUnit.SECONDS);
            boolean loaded = chunk != null;

            String json = "{\"cx\":" + cx + ",\"cz\":" + cz
                    + ",\"loaded\":" + loaded + "}";
            HttpApiServer.sendJson(exchange, 200, json);
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 504, JsonUtil.errorJson("Timeout loading chunk info"));
        }
    }

    // ─── POST /api/worlds/{id}/prefabs ────────────────────────────────

    private void handlePlacePrefab(HttpExchange exchange, String worldId) throws IOException {
        Map<String, String> body = HttpApiServer.parseJsonBody(exchange);
        String prefabId = body.get("prefab");

        if (prefabId == null || prefabId.isEmpty()) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Missing prefab"));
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
                PrefabStore prefabStore = PrefabStore.get();
                BlockSelection prefab = null;

                Path filePath = Path.of(prefabId);
                if (!filePath.isAbsolute()) {
                    filePath = prefabStore.getServerPrefabsPath().resolve(prefabId);
                }

                if (!Files.exists(filePath) && !prefabId.endsWith(".json")) {
                    Path withJson = filePath.resolveSibling(filePath.getFileName() + ".json");
                    Path withPrefabJson = filePath.resolveSibling(filePath.getFileName() + ".prefab.json");
                    if (Files.exists(withJson)) filePath = withJson;
                    else if (Files.exists(withPrefabJson)) filePath = withPrefabJson;
                }

                try { prefab = prefabStore.getPrefab(filePath); } catch (Exception ignored) {}

                if (prefab == null) {
                    try { prefab = prefabStore.getServerPrefab(prefabId); } catch (Exception ignored) {}
                }
                if (prefab == null) {
                    try { prefab = prefabStore.getAssetPrefabFromAnyPack(prefabId); } catch (Exception ignored) {}
                }

                if (prefab == null) {
                    future.complete(JsonUtil.errorJson("Prefab not found: " + prefabId));
                    return;
                }

                int px = (int) x, py = (int) y, pz = (int) z;
                prefab.setPosition(px, py, pz);
                Store<EntityStore> store = world.getEntityStore().getStore();
                prefab.placeNoReturn(world, new Vector3i(px, py, pz), store);
                future.complete(JsonUtil.successJson());
            } catch (Exception e) {
                future.complete(JsonUtil.errorJson("Prefab place error: " + e.getMessage()));
            }
        });

        try {
            String result = future.get(10, TimeUnit.SECONDS);
            int status = result.contains("\"error\"") ? 500 : 200;
            HttpApiServer.sendJson(exchange, status, result);
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 504, JsonUtil.errorJson("Timeout placing prefab"));
        }
    }
}
