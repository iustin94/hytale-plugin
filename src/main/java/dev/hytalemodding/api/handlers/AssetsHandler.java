package dev.hytalemodding.api.handlers;

import com.hypixel.hytale.protocol.Color;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.prefab.PrefabStore;
import com.hypixel.hytale.server.npc.NPCPlugin;
import com.hypixel.hytale.server.npc.role.Role;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import dev.hytalemodding.api.HttpApiServer;
import dev.hytalemodding.api.JsonUtil;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

public class AssetsHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!HttpApiServer.requireGet(exchange)) return;

        String path = exchange.getRequestURI().getPath();
        String sub = path.length() > "/api/assets".length()
                ? path.substring("/api/assets/".length())
                : "";

        try {
            // Check for single-asset detail routes: blocks/{id}, items/{id}, npcs/{name}
            if (sub.startsWith("blocks/")) {
                String id = sub.substring("blocks/".length());
                handleBlockDetail(exchange, id);
            } else if (sub.startsWith("items/")) {
                String id = sub.substring("items/".length());
                handleItemDetail(exchange, id);
            } else if (sub.startsWith("npcs/")) {
                String name = sub.substring("npcs/".length());
                handleNpcDetail(exchange, name);
            } else {
                String result = switch (sub) {
                    case "blocks" -> buildBlocks();
                    case "items" -> buildItems();
                    case "prefabs" -> buildPrefabs();
                    case "npcs" -> buildNpcs();
                    case "models" -> buildModels();
                    case "sounds" -> buildSounds();
                    case "search" -> handleSearch(exchange);
                    default -> buildTree();
                };
                HttpApiServer.sendJson(exchange, 200, result);
            }
        } catch (Exception e) {
            HttpApiServer.sendJson(exchange, 500, JsonUtil.errorJson("Failed to load assets: " + e.getMessage()));
        }
    }

    // ─── Full tree ────────────────────────────────────────────────────

    private String buildTree() {
        StringBuilder json = new StringBuilder("{");
        json.append("\"blocks\":").append(buildBlocks());
        json.append(",\"items\":").append(buildItems());
        json.append(",\"prefabs\":").append(buildPrefabs());
        json.append(",\"npcs\":").append(buildNpcs());
        json.append("}");
        return json.toString();
    }

    // ─── Grouped listings ─────────────────────────────────────────────

    private String buildBlocks() {
        var assetMap = BlockType.getAssetMap();
        if (assetMap == null) return "{}";

        TreeMap<String, TreeSet<String>> grouped = new TreeMap<>();
        for (var entry : assetMap.getAssetMap().entrySet()) {
            String id = String.valueOf(entry.getKey());
            String group = groupName(id);
            grouped.computeIfAbsent(group, k -> new TreeSet<>()).add(id);
        }
        return buildGroupedJson(grouped);
    }

    private String buildItems() {
        var assetMap = Item.getAssetMap();
        if (assetMap == null) return "{}";

        TreeMap<String, TreeSet<String>> grouped = new TreeMap<>();
        for (var entry : assetMap.getAssetMap().entrySet()) {
            String id = String.valueOf(entry.getKey());
            if (id.equals("Unknown")) continue;
            String group = groupName(id);
            grouped.computeIfAbsent(group, k -> new TreeSet<>()).add(id);
        }
        return buildGroupedJson(grouped);
    }

    private String buildPrefabs() {
        PrefabStore store = PrefabStore.get();
        if (store == null) return "{}";

        TreeMap<String, TreeSet<String>> grouped = new TreeMap<>();
        scanPrefabDir(store.getServerPrefabsPath(), "server", grouped);

        Path assetPath = store.getAssetPrefabsPath();
        if (assetPath != null && Files.isDirectory(assetPath)) {
            scanPrefabDir(assetPath, "assets", grouped);
        }

        Path worldGenPath = store.getWorldGenPrefabsPath();
        if (worldGenPath != null && Files.isDirectory(worldGenPath)) {
            scanPrefabDir(worldGenPath, "worldgen", grouped);
        }

        return buildGroupedJson(grouped);
    }

    private String buildNpcs() {
        NPCPlugin npcPlugin = NPCPlugin.get();
        if (npcPlugin == null) return "{}";

        List<String> roles = npcPlugin.getRoleTemplateNames(false);
        TreeMap<String, TreeSet<String>> grouped = new TreeMap<>();

        for (String role : roles) {
            if (role.matches("^HyCitizens_[0-9a-f]{8}-.*")) continue;
            String group = groupName(role);
            grouped.computeIfAbsent(group, k -> new TreeSet<>()).add(role);
        }
        return buildGroupedJson(grouped);
    }

    private String buildModels() {
        var assetMap = ModelAsset.getAssetMap();
        if (assetMap == null) return "{}";

        TreeMap<String, TreeSet<String>> grouped = new TreeMap<>();
        for (var entry : assetMap.getAssetMap().entrySet()) {
            String id = String.valueOf(entry.getKey());
            String group = groupName(id);
            grouped.computeIfAbsent(group, k -> new TreeSet<>()).add(id);
        }
        return buildGroupedJson(grouped);
    }

    private String buildSounds() {
        var assetMap = SoundEvent.getAssetMap();
        if (assetMap == null) return "{}";

        TreeMap<String, TreeSet<String>> grouped = new TreeMap<>();
        for (var entry : assetMap.getAssetMap().entrySet()) {
            String id = String.valueOf(entry.getKey());
            String group = id.contains("_") ? id.substring(0, id.indexOf('_')) : id;
            grouped.computeIfAbsent(group, k -> new TreeSet<>()).add(id);
        }
        return buildGroupedJson(grouped);
    }

    // ─── Single asset detail ──────────────────────────────────────────

    private void handleBlockDetail(HttpExchange exchange, String id) throws IOException {
        var assetMap = BlockType.getAssetMap();
        if (assetMap == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Block type not found: " + id));
            return;
        }

        Object asset = assetMap.getAssetMap().get(id);
        if (asset == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Block type not found: " + id));
            return;
        }

        BlockType block = (BlockType) asset;
        StringBuilder json = new StringBuilder("{");
        json.append("\"id\":").append(JsonUtil.quoted(id));

        Color particleColor = block.getParticleColor();
        if (particleColor != null) {
            json.append(",\"particleColor\":{")
                .append("\"r\":").append(particleColor.red & 0xFF)
                .append(",\"g\":").append(particleColor.green & 0xFF)
                .append(",\"b\":").append(particleColor.blue & 0xFF)
                .append(",\"a\":").append(particleColor.alpha & 0xFF)
                .append('}');
        }

        Color[] tintUp = block.getTintUp();
        if (tintUp != null && tintUp.length > 0 && tintUp[0] != null) {
            Color c = tintUp[0];
            json.append(",\"tintUp\":{")
                .append("\"r\":").append(c.red & 0xFF)
                .append(",\"g\":").append(c.green & 0xFF)
                .append(",\"b\":").append(c.blue & 0xFF)
                .append('}');
        }

        json.append('}');
        HttpApiServer.sendJson(exchange, 200, json.toString());
    }

    private void handleItemDetail(HttpExchange exchange, String id) throws IOException {
        var assetMap = Item.getAssetMap();
        if (assetMap == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Item not found: " + id));
            return;
        }

        Object asset = assetMap.getAssetMap().get(id);
        if (asset == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("Item not found: " + id));
            return;
        }

        Item item = (Item) asset;
        StringBuilder json = new StringBuilder("{");
        json.append("\"id\":").append(JsonUtil.quoted(id));
        json.append(",\"maxStack\":").append(item.getMaxStack());
        json.append(",\"hasBlockType\":").append(item.hasBlockType());
        json.append(",\"isConsumable\":").append(item.isConsumable());
        json.append('}');
        HttpApiServer.sendJson(exchange, 200, json.toString());
    }

    private void handleNpcDetail(HttpExchange exchange, String name) throws IOException {
        NPCPlugin npcPlugin = NPCPlugin.get();
        if (npcPlugin == null) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("NPC role not found: " + name));
            return;
        }

        // Check if role exists in template names
        List<String> roles = npcPlugin.getRoleTemplateNames(false);
        if (!roles.contains(name)) {
            HttpApiServer.sendJson(exchange, 404, JsonUtil.errorJson("NPC role not found: " + name));
            return;
        }

        // Get role details by spawning context is not possible without a store,
        // so we return what we can from the template name list and any accessible Role API
        StringBuilder json = new StringBuilder("{");
        json.append("\"name\":").append(JsonUtil.quoted(name));

        // Try to get role details via NPCPlugin if available
        try {
            Role role = npcPlugin.getRoleTemplate(name);
            if (role != null) {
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

                String balanceAsset = role.getBalanceAsset();
                if (balanceAsset != null) json.append(",\"balanceAsset\":").append(JsonUtil.quoted(balanceAsset));

                String[] flockRoles = role.getFlockAllowedRoles();
                if (flockRoles != null && flockRoles.length > 0) {
                    json.append(",\"flockAllowedRoles\":[");
                    for (int i = 0; i < flockRoles.length; i++) {
                        if (i > 0) json.append(',');
                        json.append(JsonUtil.quoted(flockRoles[i]));
                    }
                    json.append(']');
                }
            }
        } catch (Exception ignored) {
            // getRoleTemplate may not exist — fall back to name-only response
        }

        json.append('}');
        HttpApiServer.sendJson(exchange, 200, json.toString());
    }

    // ─── Search ───────────────────────────────────────────────────────

    private String handleSearch(HttpExchange exchange) throws IOException {
        Map<String, String> params = HttpApiServer.parseQuery(exchange.getRequestURI().getQuery());
        String query = params.get("q");
        String category = params.getOrDefault("category", "");
        int limit = 50;
        try {
            limit = Math.min(500, Math.max(1, Integer.parseInt(params.getOrDefault("limit", "50"))));
        } catch (NumberFormatException ignored) {}

        if (query == null || query.isEmpty()) {
            HttpApiServer.sendJson(exchange, 400, JsonUtil.errorJson("Missing query parameter: q"));
            return null; // already sent
        }

        String queryLower = query.toLowerCase();
        StringBuilder json = new StringBuilder("{");
        boolean firstCategory = true;

        // Blocks
        if (category.isEmpty() || category.equals("blocks")) {
            List<String> matches = searchAssetMap(BlockType.getAssetMap(), queryLower, limit);
            if (!firstCategory) json.append(',');
            firstCategory = false;
            json.append("\"blocks\":").append(JsonUtil.jsonStringArray(matches));
        }

        // Items
        if (category.isEmpty() || category.equals("items")) {
            List<String> matches = searchAssetMap(Item.getAssetMap(), queryLower, limit);
            if (!firstCategory) json.append(',');
            firstCategory = false;
            json.append("\"items\":").append(JsonUtil.jsonStringArray(matches));
        }

        // NPCs
        if (category.isEmpty() || category.equals("npcs")) {
            List<String> matches = new ArrayList<>();
            NPCPlugin npcPlugin = NPCPlugin.get();
            if (npcPlugin != null) {
                for (String role : npcPlugin.getRoleTemplateNames(false)) {
                    if (role.toLowerCase().contains(queryLower)) {
                        matches.add(role);
                        if (matches.size() >= limit) break;
                    }
                }
            }
            if (!firstCategory) json.append(',');
            firstCategory = false;
            json.append("\"npcs\":").append(JsonUtil.jsonStringArray(matches));
        }

        // Models
        if (category.isEmpty() || category.equals("models")) {
            List<String> matches = searchAssetMap(ModelAsset.getAssetMap(), queryLower, limit);
            if (!firstCategory) json.append(',');
            firstCategory = false;
            json.append("\"models\":").append(JsonUtil.jsonStringArray(matches));
        }

        // Sounds
        if (category.isEmpty() || category.equals("sounds")) {
            List<String> matches = searchAssetMap(SoundEvent.getAssetMap(), queryLower, limit);
            if (!firstCategory) json.append(',');
            json.append("\"sounds\":").append(JsonUtil.jsonStringArray(matches));
        }

        json.append("}");

        // Return result to be sent by caller, but we already handled error case above
        HttpApiServer.sendJson(exchange, 200, json.toString());
        return null; // signal that response was already sent
    }

    @SuppressWarnings("rawtypes")
    private List<String> searchAssetMap(Object assetMapObj, String queryLower, int limit) {
        List<String> matches = new ArrayList<>();
        if (assetMapObj == null) return matches;

        try {
            var method = assetMapObj.getClass().getMethod("getAssetMap");
            Map map = (Map) method.invoke(assetMapObj);
            if (map == null) return matches;

            for (Object key : map.keySet()) {
                String id = String.valueOf(key);
                if (id.toLowerCase().contains(queryLower)) {
                    matches.add(id);
                    if (matches.size() >= limit) break;
                }
            }
        } catch (Exception ignored) {}
        return matches;
    }

    // ─── Helpers ──────────────────────────────────────────────────────

    private void scanPrefabDir(Path dir, String category, TreeMap<String, TreeSet<String>> grouped) {
        if (dir == null || !Files.isDirectory(dir)) return;
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.filter(p -> p.toString().endsWith(".json"))
                .filter(Files::isRegularFile)
                .forEach(p -> {
                    String id = p.toAbsolutePath().toString().replace('\\', '/');
                    Path relative = dir.relativize(p);
                    String group = category;
                    if (relative.getNameCount() > 1) {
                        group = relative.subpath(0, Math.min(2, relative.getNameCount() - 1))
                                .toString().replace('\\', '/');
                    }
                    grouped.computeIfAbsent(group, k -> new TreeSet<>()).add(id);
                });
        } catch (IOException ignored) {}
    }

    private static String groupName(String id) {
        int idx = id.indexOf('_');
        return idx > 0 ? id.substring(0, idx) : id;
    }

    private static String buildGroupedJson(TreeMap<String, TreeSet<String>> grouped) {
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
        return json.toString();
    }
}
