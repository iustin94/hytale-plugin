package dev.hytalemodding.api.handlers;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3f;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.modules.entity.component.DisplayNameComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatValue;
import com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.NPCPlugin;
import com.hypixel.hytale.server.npc.entities.NPCEntity;
import com.hypixel.hytale.server.npc.role.Role;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import dev.hytalemodding.api.DashboardRegistry;
import dev.hytalemodding.api.DashboardSchemaProvider;
import dev.hytalemodding.api.EntityLookup;
import dev.hytalemodding.api.HttpApiServer;
import dev.hytalemodding.api.JsonUtil;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

public class EntitiesHandler implements HttpHandler {

    private static final java.util.regex.Pattern HYCITIZENS_UUID_PATTERN =
            java.util.regex.Pattern.compile("^HyCitizens_[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}_.*");

    private static final Pattern ANSI_PATTERN = Pattern.compile("\u001B\\[[;\\d]*m");

    private static String resolveDisplayName(DisplayNameComponent nameComp, String typeId) {
        // For HyCitizens NPCs, look up the identity name from the HyCitizens plugin
        if (typeId != null && HYCITIZENS_UUID_PATTERN.matcher(typeId).matches()) {
            DashboardSchemaProvider provider = DashboardRegistry.get("hycitizens");
            if (provider != null) {
                int uuidStart = "HyCitizens_".length();
                String citizenId = typeId.substring(uuidStart, uuidStart + 36);
                Map<String, Object> values = provider.getEntityValues(citizenId);
                Object name = values.get("entityLabel");
                if (name != null && !name.toString().isEmpty()) return name.toString();
            }
        }

        if (nameComp == null || nameComp.getDisplayName() == null) return "";
        String raw = nameComp.getDisplayName().getRawText();
        if (raw != null) return raw;
        String ansi = nameComp.getDisplayName().getAnsiMessage();
        if (ansi == null) return "";
        return ANSI_PATTERN.matcher(ansi).replaceAll("");
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();

        // GET /api/entities -> list
        if (path.equals("/api/entities") || path.equals("/api/entities/")) {
            if (!HttpApiServer.requireGet(exchange)) return;
            Map<String, String> params = HttpApiServer.parseQuery(exchange.getRequestURI().getQuery());
            String worldId = params.getOrDefault("world", "default");
            String typeFilter = params.getOrDefault("type", "");
            handleList(exchange, worldId, typeFilter, params);
            return;
        }

        // /api/entities/types
        if (path.endsWith("/types")) {
            if (!HttpApiServer.requireGet(exchange)) return;
            Map<String, String> params = HttpApiServer.parseQuery(exchange.getRequestURI().getQuery());
            handleTypes(exchange, params.getOrDefault("world", "default"));
            return;
        }

        // /api/entities/spawn
        if (path.endsWith("/spawn")) {
            if (!HttpApiServer.requirePost(exchange)) return;
            handleSpawn(exchange);
            return;
        }

        // /api/entities/{uuid}[/sub]
        String uuid = HttpApiServer.extractPathParam(path, "/api/entities/");
        String subPath = HttpApiServer.extractSubPath(path, "/api/entities/");

        if (uuid == null || uuid.isEmpty()) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Missing entity UUID"));
            return;
        }

        Map<String, String> params = HttpApiServer.parseQuery(exchange.getRequestURI().getQuery());
        String worldId = params.getOrDefault("world", "default");

        switch (subPath) {
            case "" -> {
                String method = exchange.getRequestMethod().toUpperCase();
                if ("GET".equals(method)) {
                    handleGetEntity(exchange, worldId, uuid);
                } else if ("DELETE".equals(method) || "OPTIONS".equals(method)) {
                    if (!HttpApiServer.requireDelete(exchange)) return;
                    handleDeleteEntity(exchange, worldId, uuid);
                } else {
                    HttpApiServer.sendJson(exchange, 405, JsonUtil.errorJson("Method not allowed"));
                }
            }
            case "/stats" -> {
                String method = exchange.getRequestMethod().toUpperCase();
                if ("GET".equals(method)) {
                    handleGetStats(exchange, worldId, uuid);
                } else if ("POST".equals(method) || "OPTIONS".equals(method)) {
                    if (!HttpApiServer.requirePost(exchange)) return;
                    handleSetStats(exchange, worldId, uuid);
                } else {
                    HttpApiServer.sendJson(exchange, 405, JsonUtil.errorJson("Method not allowed"));
                }
            }
            case "/role" -> {
                if (!HttpApiServer.requireGet(exchange)) return;
                handleGetRole(exchange, worldId, uuid);
            }
            case "/teleport" -> {
                if (!HttpApiServer.requirePost(exchange)) return;
                handleTeleport(exchange, worldId, uuid);
            }
            default -> HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Unknown entity endpoint: " + subPath));
        }
    }

    // ─── GET /api/entities/types ──────────────────────────────────────

    private void handleTypes(HttpExchange exchange, String worldId) throws IOException {
        try {
            List<String> roleNames = NPCPlugin.get().getRoleTemplateNames(false);
            TreeSet<String> sorted = new TreeSet<>();
            boolean hasHyCitizens = false;

            for (String name : roleNames) {
                if (HYCITIZENS_UUID_PATTERN.matcher(name).matches()) {
                    hasHyCitizens = true;
                } else {
                    sorted.add(name);
                }
            }

            if (hasHyCitizens) {
                sorted.add("HyCitizens");
            }

            HttpApiServer.sendJson(exchange, 200, JsonUtil.jsonStringArray(sorted));
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 500, JsonUtil.errorJson("Failed to read entity types: " + e.getMessage()));
        }
    }

    // ─── GET /api/entities ────────────────────────────────────────────

    private void handleList(HttpExchange exchange, String worldId, String typeFilter, Map<String, String> params) throws IOException {
        World world = Universe.get().getWorld(worldId);
        if (world == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("World not found: " + worldId));
            return;
        }

        int[] pagination = HttpApiServer.parsePagination(params);
        int offset = pagination[0];
        int limit = pagination[1];

        // Spatial filter
        Double cx = null, cz = null, radius = null;
        try {
            if (params.containsKey("cx")) cx = Double.parseDouble(params.get("cx"));
            if (params.containsKey("cz")) cz = Double.parseDouble(params.get("cz"));
            if (params.containsKey("radius")) radius = Double.parseDouble(params.get("radius"));
        } catch (NumberFormatException ignored) {}

        Double finalCx = cx, finalCz = cz, finalRadius = radius;

        CompletableFuture<String> future = new CompletableFuture<>();

        world.execute(() -> {
            try {
                Store<EntityStore> store = world.getEntityStore().getStore();
                StringBuilder allEntities = new StringBuilder();
                int[] count = {0};
                int[] total = {0};
                boolean[] first = {true};

                allEntities.append("[");

                store.forEachChunk(NPCEntity.getComponentType(), (chunk, commandBuffer) -> {
                    for (int i = 0; i < chunk.size(); i++) {
                        NPCEntity npc = chunk.getComponent(i, NPCEntity.getComponentType());
                        TransformComponent transform = chunk.getComponent(i, TransformComponent.getComponentType());

                        if (npc == null || transform == null) continue;

                        String typeId = npc.getNPCTypeId();

                        // Type filter
                        if (!typeFilter.isEmpty()) {
                            if (typeId == null) continue;
                            if (typeFilter.equals("HyCitizens")) {
                                if (!typeId.startsWith("HyCitizens_")) continue;
                            } else if (!typeId.equals(typeFilter)) {
                                continue;
                            }
                        }

                        Vector3d pos = transform.getPosition();
                        if (pos == null) continue;

                        // Spatial filter
                        if (finalCx != null && finalCz != null && finalRadius != null) {
                            double dx = pos.getX() - finalCx;
                            double dz = pos.getZ() - finalCz;
                            if (dx * dx + dz * dz > finalRadius * finalRadius) continue;
                        }

                        total[0]++;

                        // Pagination
                        if (total[0] <= offset) return;
                        if (count[0] >= limit) return;
                        count[0]++;

                        if (!first[0]) allEntities.append(',');
                        first[0] = false;

                        appendEntityJson(allEntities, chunk, i, npc, transform);
                    }
                });

                allEntities.append("]");

                String result = "{\"total\":" + total[0]
                        + ",\"offset\":" + offset
                        + ",\"limit\":" + limit
                        + ",\"data\":" + allEntities + "}";
                future.complete(result);
            } catch (Exception e) {
                future.complete(JsonUtil.errorJson("Failed to read entities: " + e.getMessage()));
            }
        });

        try {
            String result = future.get(10, TimeUnit.SECONDS);
            int status = result.startsWith("{\"total\"") ? 200 : 500;
            HttpApiServer.sendJson(exchange, status, result);
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 504, JsonUtil.errorJson("Timeout reading entities"));
        }
    }

    // ─── GET /api/entities/{uuid} ─────────────────────────────────────

    private void handleGetEntity(HttpExchange exchange, String worldId, String uuid) throws IOException {
        World world = Universe.get().getWorld(worldId);
        if (world == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("World not found: " + worldId));
            return;
        }

        CompletableFuture<String> future = new CompletableFuture<>();
        world.execute(() -> {
            try {
                Ref<EntityStore> ref = EntityLookup.findEntityByUuid(world, uuid);
                if (ref == null || !ref.isValid()) {
                    future.complete(JsonUtil.errorJson("Entity not found: " + uuid));
                    return;
                }

                Store<EntityStore> store = world.getEntityStore().getStore();
                NPCEntity npc = store.getComponent(ref, NPCEntity.getComponentType());
                TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());

                if (npc == null || transform == null) {
                    future.complete(JsonUtil.errorJson("Entity not found or not an NPC: " + uuid));
                    return;
                }

                StringBuilder json = new StringBuilder();
                // Build full entity JSON using store component access
                Vector3d pos = transform.getPosition();
                String typeId = npc.getNPCTypeId();

                UUIDComponent uuidComp = store.getComponent(ref, UUIDComponent.getComponentType());
                String entityUuid = (uuidComp != null && uuidComp.getUuid() != null) ? uuidComp.getUuid().toString() : "";

                DisplayNameComponent nameComp = store.getComponent(ref, DisplayNameComponent.getComponentType());
                String name = resolveDisplayName(nameComp, typeId);

                json.append("{\"type\":").append(JsonUtil.quoted(typeId != null ? typeId : "unknown"))
                    .append(",\"uuid\":").append(JsonUtil.quoted(entityUuid))
                    .append(",\"name\":").append(JsonUtil.quoted(name));

                if (pos != null) {
                    json.append(",\"x\":").append(pos.getX())
                        .append(",\"y\":").append(pos.getY())
                        .append(",\"z\":").append(pos.getZ());
                }

                appendNpcDetails(json, npc);

                EntityStatMap stats = store.getComponent(ref, EntityStatMap.getComponentType());
                if (stats != null) {
                    json.append(",\"stats\":").append(PlayersHandler.buildStatsJson(stats));
                }

                json.append('}');
                future.complete(json.toString());
            } catch (Exception e) {
                future.complete(JsonUtil.errorJson("Failed to read entity: " + e.getMessage()));
            }
        });

        try {
            String result = future.get(10, TimeUnit.SECONDS);
            int status = result.startsWith("{\"type\"") ? 200 : (result.contains("not found") ? 404 : 500);
            HttpApiServer.sendJson(exchange, status, result);
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 504, JsonUtil.errorJson("Timeout reading entity"));
        }
    }

    // ─── DELETE /api/entities/{uuid} ──────────────────────────────────

    private void handleDeleteEntity(HttpExchange exchange, String worldId, String uuid) throws IOException {
        World world = Universe.get().getWorld(worldId);
        if (world == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("World not found: " + worldId));
            return;
        }

        CompletableFuture<String> future = new CompletableFuture<>();
        world.execute(() -> {
            try {
                Ref<EntityStore> ref = EntityLookup.findEntityByUuid(world, uuid);
                if (ref == null || !ref.isValid()) {
                    future.complete(JsonUtil.errorJson("Entity not found: " + uuid));
                    return;
                }
                Store<EntityStore> store = world.getEntityStore().getStore();
                store.removeEntity(ref, com.hypixel.hytale.component.RemoveReason.REMOVE);
                future.complete(JsonUtil.successJson());
            } catch (Exception e) {
                future.complete(JsonUtil.errorJson("Failed to remove entity: " + e.getMessage()));
            }
        });

        try {
            String result = future.get(10, TimeUnit.SECONDS);
            int status = result.contains("\"error\"") ? (result.contains("not found") ? 404 : 500) : 200;
            HttpApiServer.sendJson(exchange, status, result);
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 504, JsonUtil.errorJson("Timeout removing entity"));
        }
    }

    // ─── POST /api/entities/spawn ─────────────────────────────────────

    private void handleSpawn(HttpExchange exchange) throws IOException {
        Map<String, String> body = HttpApiServer.parseJsonBody(exchange);
        String type = body.get("type");
        String worldId = body.getOrDefault("world", "default");

        if (type == null || type.isEmpty()) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Missing type"));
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
                Store<EntityStore> store = world.getEntityStore().getStore();
                var result = NPCPlugin.get().spawnNPC(store, type, null, new Vector3d(x, y + 1, z), new Vector3f(0, 0, 0));
                if (result != null) {
                    future.complete("{\"success\":true}");
                } else {
                    future.complete(JsonUtil.errorJson("Failed to spawn NPC: " + type));
                }
            } catch (Exception e) {
                future.complete(JsonUtil.errorJson("Spawn failed: " + e.getMessage()));
            }
        });

        try {
            String result = future.get(10, TimeUnit.SECONDS);
            int status = result.contains("\"error\"") ? 500 : 200;
            HttpApiServer.sendJson(exchange, status, result);
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 504, JsonUtil.errorJson("Timeout spawning entity"));
        }
    }

    // ─── GET /api/entities/{uuid}/stats ───────────────────────────────

    private void handleGetStats(HttpExchange exchange, String worldId, String uuid) throws IOException {
        World world = Universe.get().getWorld(worldId);
        if (world == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("World not found: " + worldId));
            return;
        }

        CompletableFuture<String> future = new CompletableFuture<>();
        world.execute(() -> {
            try {
                Ref<EntityStore> ref = EntityLookup.findEntityByUuid(world, uuid);
                if (ref == null || !ref.isValid()) {
                    future.complete(JsonUtil.errorJson("Entity not found: " + uuid));
                    return;
                }
                Store<EntityStore> store = world.getEntityStore().getStore();
                EntityStatMap stats = store.getComponent(ref, EntityStatMap.getComponentType());
                if (stats == null) {
                    future.complete(JsonUtil.errorJson("Entity has no stats"));
                    return;
                }
                future.complete(PlayersHandler.buildStatsJson(stats));
            } catch (Exception e) {
                future.complete(JsonUtil.errorJson("Failed to read stats: " + e.getMessage()));
            }
        });

        try {
            String result = future.get(10, TimeUnit.SECONDS);
            int status = result.contains("\"error\"") ? (result.contains("not found") ? 404 : 500) : 200;
            HttpApiServer.sendJson(exchange, status, result);
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 504, JsonUtil.errorJson("Timeout reading stats"));
        }
    }

    // ─── POST /api/entities/{uuid}/stats ──────────────────────────────

    private void handleSetStats(HttpExchange exchange, String worldId, String uuid) throws IOException {
        Map<String, String> body = HttpApiServer.parseJsonBody(exchange);
        String statName = body.get("stat");
        String action = body.getOrDefault("action", "set");

        if (statName == null) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Missing stat field"));
            return;
        }

        int statIndex = PlayersHandler.resolveStatIndex(statName);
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

        World world = Universe.get().getWorld(worldId);
        if (world == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("World not found: " + worldId));
            return;
        }

        double finalValue = value;
        CompletableFuture<String> future = new CompletableFuture<>();
        world.execute(() -> {
            try {
                Ref<EntityStore> ref = EntityLookup.findEntityByUuid(world, uuid);
                if (ref == null || !ref.isValid()) {
                    future.complete(JsonUtil.errorJson("Entity not found: " + uuid));
                    return;
                }
                Store<EntityStore> store = world.getEntityStore().getStore();
                EntityStatMap stats = store.getComponent(ref, EntityStatMap.getComponentType());
                if (stats == null) {
                    future.complete(JsonUtil.errorJson("Entity has no stats"));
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
            int status = result.contains("\"error\"") ? (result.contains("not found") ? 404 : 500) : 200;
            HttpApiServer.sendJson(exchange, status, result);
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 504, JsonUtil.errorJson("Timeout modifying stat"));
        }
    }

    // ─── GET /api/entities/{uuid}/role ─────────────────────────────────

    private void handleGetRole(HttpExchange exchange, String worldId, String uuid) throws IOException {
        World world = Universe.get().getWorld(worldId);
        if (world == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("World not found: " + worldId));
            return;
        }

        CompletableFuture<String> future = new CompletableFuture<>();
        world.execute(() -> {
            try {
                Ref<EntityStore> ref = EntityLookup.findEntityByUuid(world, uuid);
                if (ref == null || !ref.isValid()) {
                    future.complete(JsonUtil.errorJson("Entity not found: " + uuid));
                    return;
                }
                Store<EntityStore> store = world.getEntityStore().getStore();
                NPCEntity npc = store.getComponent(ref, NPCEntity.getComponentType());
                if (npc == null) {
                    future.complete(JsonUtil.errorJson("Entity is not an NPC"));
                    return;
                }

                Role role = npc.getRole();
                if (role == null) {
                    future.complete(JsonUtil.errorJson("NPC has no role"));
                    return;
                }

                StringBuilder json = new StringBuilder("{");
                json.append("\"roleName\":").append(JsonUtil.quoted(npc.getRoleName() != null ? npc.getRoleName() : "unknown"));
                json.append(",\"maxHealth\":").append(role.getInitialMaxHealth());

                String appearance = role.getAppearanceName();
                if (appearance != null) json.append(",\"appearance\":").append(JsonUtil.quoted(appearance));

                json.append(",\"invulnerable\":").append(role.isInvulnerable());
                json.append(",\"breathesInAir\":").append(role.isBreathesInAir());
                json.append(",\"breathesInWater\":").append(role.isBreathesInWater());
                json.append(",\"knockbackScale\":").append(role.getKnockbackScale());
                json.append(",\"inertia\":").append(role.getInertia());
                json.append(",\"canLeadFlock\":").append(role.isCanLeadFlock());
                json.append(",\"flockInfluenceRange\":").append(role.getFlockInfluenceRange());
                json.append(",\"pickupDropOnDeath\":").append(role.isPickupDropOnDeath());
                json.append(",\"deathAnimationTime\":").append(role.getDeathAnimationTime());
                json.append(",\"despawnAnimationTime\":").append(role.getDespawnAnimationTime());

                String nameKey = role.getNameTranslationKey();
                if (nameKey != null) json.append(",\"nameTranslationKey\":").append(JsonUtil.quoted(nameKey));

                String dropList = role.getDropListId();
                if (dropList != null) json.append(",\"dropListId\":").append(JsonUtil.quoted(dropList));

                String[] flockRoles = role.getFlockAllowedRoles();
                if (flockRoles != null && flockRoles.length > 0) {
                    json.append(",\"flockAllowedRoles\":[");
                    for (int fi = 0; fi < flockRoles.length; fi++) {
                        if (fi > 0) json.append(',');
                        json.append(JsonUtil.quoted(flockRoles[fi]));
                    }
                    json.append(']');
                }

                json.append('}');
                future.complete(json.toString());
            } catch (Exception e) {
                future.complete(JsonUtil.errorJson("Failed to read role: " + e.getMessage()));
            }
        });

        try {
            String result = future.get(10, TimeUnit.SECONDS);
            int status = result.contains("\"error\"") ? (result.contains("not found") ? 404 : 500) : 200;
            HttpApiServer.sendJson(exchange, status, result);
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 504, JsonUtil.errorJson("Timeout reading role"));
        }
    }

    // ─── POST /api/entities/{uuid}/teleport ───────────────────────────

    private void handleTeleport(HttpExchange exchange, String worldId, String uuid) throws IOException {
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

        World world = Universe.get().getWorld(worldId);
        if (world == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("World not found: " + worldId));
            return;
        }

        CompletableFuture<String> future = new CompletableFuture<>();
        world.execute(() -> {
            try {
                Ref<EntityStore> ref = EntityLookup.findEntityByUuid(world, uuid);
                if (ref == null || !ref.isValid()) {
                    future.complete(JsonUtil.errorJson("Entity not found: " + uuid));
                    return;
                }
                Store<EntityStore> store = world.getEntityStore().getStore();
                TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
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
            int status = result.contains("\"error\"") ? (result.contains("not found") ? 404 : 500) : 200;
            HttpApiServer.sendJson(exchange, status, result);
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 504, JsonUtil.errorJson("Timeout teleporting entity"));
        }
    }

    // ─── Shared JSON Builders ─────────────────────────────────────────

    @SuppressWarnings("rawtypes")
    private void appendEntityJson(StringBuilder json, com.hypixel.hytale.component.ArchetypeChunk chunk, int i,
                                   NPCEntity npc, TransformComponent transform) {
        Vector3d pos = transform.getPosition();
        String typeId = npc.getNPCTypeId();

        UUIDComponent uuidComp = (UUIDComponent) chunk.getComponent(i, UUIDComponent.getComponentType());
        String uuid = (uuidComp != null && uuidComp.getUuid() != null) ? uuidComp.getUuid().toString() : "";

        DisplayNameComponent nameComp = (DisplayNameComponent) chunk.getComponent(i, DisplayNameComponent.getComponentType());
        String name = resolveDisplayName(nameComp, typeId);

        json.append("{\"type\":").append(JsonUtil.quoted(typeId != null ? typeId : "unknown"))
            .append(",\"name\":").append(JsonUtil.quoted(name))
            .append(",\"uuid\":").append(JsonUtil.quoted(uuid))
            .append(",\"x\":").append(pos.getX())
            .append(",\"y\":").append(pos.getY())
            .append(",\"z\":").append(pos.getZ());

        // citizenId for HyCitizens
        if (typeId != null && HYCITIZENS_UUID_PATTERN.matcher(typeId).matches()) {
            int uuidStart = "HyCitizens_".length();
            String citizenId = typeId.substring(uuidStart, uuidStart + 36);
            json.append(",\"citizenId\":").append(JsonUtil.quoted(citizenId));
        }

        appendNpcDetails(json, npc);

        // Stats
        EntityStatMap stats = (EntityStatMap) chunk.getComponent(i, EntityStatMap.getComponentType());
        if (stats != null) {
            json.append(",\"stats\":{");
            PlayersHandler.appendStat(json, "health", stats, DefaultEntityStatTypes.getHealth(), true);
            PlayersHandler.appendStat(json, "stamina", stats, DefaultEntityStatTypes.getStamina(), false);
            PlayersHandler.appendStat(json, "mana", stats, DefaultEntityStatTypes.getMana(), false);
            PlayersHandler.appendStat(json, "oxygen", stats, DefaultEntityStatTypes.getOxygen(), false);
            json.append('}');
        }

        json.append('}');
    }

    private void appendNpcDetails(StringBuilder json, NPCEntity npc) {
        String roleName = npc.getRoleName();
        if (roleName != null) json.append(",\"role\":").append(JsonUtil.quoted(roleName));

        json.append(",\"spawnRoleIndex\":").append(npc.getSpawnRoleIndex());
        json.append(",\"spawnConfiguration\":").append(npc.getSpawnConfiguration());

        java.time.Instant spawnInstant = npc.getSpawnInstant();
        if (spawnInstant != null) json.append(",\"spawnTime\":").append(JsonUtil.quoted(spawnInstant.toString()));

        json.append(",\"isDespawning\":").append(npc.isDespawning());

        Role role = npc.getRole();
        if (role != null) {
            json.append(",\"maxHealth\":").append(role.getInitialMaxHealth());

            String appearance = role.getAppearanceName();
            if (appearance != null) json.append(",\"appearance\":").append(JsonUtil.quoted(appearance));

            String nameKey = role.getNameTranslationKey();
            if (nameKey != null) json.append(",\"nameTranslationKey\":").append(JsonUtil.quoted(nameKey));

            json.append(",\"invulnerable\":").append(role.isInvulnerable());
            json.append(",\"breathesInAir\":").append(role.isBreathesInAir());
            json.append(",\"breathesInWater\":").append(role.isBreathesInWater());
            json.append(",\"inertia\":").append(role.getInertia());
            json.append(",\"knockbackScale\":").append(role.getKnockbackScale());
            json.append(",\"pickupDropOnDeath\":").append(role.isPickupDropOnDeath());
            json.append(",\"deathAnimationTime\":").append(role.getDeathAnimationTime());
            json.append(",\"despawnAnimationTime\":").append(role.getDespawnAnimationTime());
            json.append(",\"canLeadFlock\":").append(role.isCanLeadFlock());
            json.append(",\"flockInfluenceRange\":").append(role.getFlockInfluenceRange());

            String dropListId = role.getDropListId();
            if (dropListId != null) json.append(",\"dropListId\":").append(JsonUtil.quoted(dropListId));

            String balanceAsset = role.getBalanceAsset();
            if (balanceAsset != null) json.append(",\"balanceAsset\":").append(JsonUtil.quoted(balanceAsset));

            String deathInteraction = role.getDeathInteraction();
            if (deathInteraction != null) json.append(",\"deathInteraction\":").append(JsonUtil.quoted(deathInteraction));

            Map<String, String> interactionVars = role.getInteractionVars();
            if (interactionVars != null && !interactionVars.isEmpty()) {
                json.append(",\"interactionVars\":{");
                boolean firstVar = true;
                for (Map.Entry<String, String> entry : interactionVars.entrySet()) {
                    if (!firstVar) json.append(',');
                    firstVar = false;
                    json.append(JsonUtil.quoted(entry.getKey())).append(':').append(JsonUtil.quoted(entry.getValue()));
                }
                json.append('}');
            }

            String[] flockRoles = role.getFlockAllowedRoles();
            if (flockRoles != null && flockRoles.length > 0) {
                json.append(",\"flockAllowedRoles\":[");
                for (int fi = 0; fi < flockRoles.length; fi++) {
                    if (fi > 0) json.append(',');
                    json.append(JsonUtil.quoted(flockRoles[fi]));
                }
                json.append(']');
            }
        }
    }
}
