package dev.hytalemodding.api.handlers;

import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.protocol.Color;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.WorldChunk;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import dev.hytalemodding.api.HttpApiServer;
import dev.hytalemodding.api.JsonUtil;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class SurfaceMapHandler implements HttpHandler {

    private static final int DEFAULT_RADIUS = 16;
    private static final int MAX_RADIUS = 256;

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!HttpApiServer.requireGet(exchange)) return;

        String path = exchange.getRequestURI().getPath();
        String afterWorlds = path.substring("/api/worlds/".length());
        int surfaceIdx = afterWorlds.indexOf("/surface");
        if (surfaceIdx == -1) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Expected /api/worlds/{id}/surface"));
            return;
        }
        String worldId = afterWorlds.substring(0, surfaceIdx);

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

        // Compute unique chunk keys directly from chunk coordinates (not per-block)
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

        // Load all chunks async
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
        // Pre-size the StringBuilder to reduce reallocation for large responses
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

                // Check for fluid (water/lava) at or above surface
                int fluidId = lastChunk.getFluidId(localX, surfaceY, localZ);
                if (fluidId == 0 && surfaceY + 1 < ChunkUtil.HEIGHT) {
                    fluidId = lastChunk.getFluidId(localX, surfaceY + 1, localZ);
                }

                if (fluidId > 0) {
                    // Log fluid ID so we can identify which is water
                    json.append(",\"fluidId\":").append(fluidId);
                    // Default all fluids to blue for now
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
        // 1. Top-face tint — best for top-down map view
        Color[] tintUp = blockType.getTintUp();
        if (tintUp != null && tintUp.length > 0 && tintUp[0] != null) {
            Color c = tintUp[0];
            // Skip if it's white (255,255,255) — that's a neutral tint, not a real color
            if ((c.red & 0xFF) != 255 || (c.green & 0xFF) != 255 || (c.blue & 0xFF) != 255) {
                return c;
            }
        }

        // 2. Particle color as fallback
        return blockType.getParticleColor();
    }
}
