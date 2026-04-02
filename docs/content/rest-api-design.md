# REST API Design

Complete endpoint specification for the Hytale Admin Dashboard plugin API. All endpoints are generic and query game objects dynamically from the running server — no hardcoded per-type endpoints.

**Base URL:** `http://<server-host>:8080/api`

---

## Table of Contents

1. [Conventions](#conventions)
2. [Server](#server-endpoints)
3. [Players](#player-endpoints)
4. [Entities](#entity-endpoints)
5. [Worlds](#world-endpoints)
6. [Assets](#asset-endpoints)
7. [Sound](#sound-endpoints)
8. [Place](#place-endpoints)
9. [Commands](#command-endpoints)
10. [Infrastructure Changes](#infrastructure-changes)
11. [Implementation Priority](#implementation-priority)

---

## Conventions

### Existing (keep as-is)

| Convention | Detail |
|---|---|
| JSON responses | Manual `StringBuilder` via `JsonUtil` |
| Error format | `{"error": "message"}` |
| CORS | `Access-Control-Allow-Origin: *` on all responses |
| World parameter | `?world=default` on world-scoped endpoints |
| GET validation | `HttpApiServer.requireGet(exchange)` |
| POST validation | `HttpApiServer.requirePost(exchange)` with OPTIONS preflight |
| Async world ops | `world.execute()` + `CompletableFuture` with timeout |

### New conventions to introduce

| Convention | Detail |
|---|---|
| Pagination | `?offset=0&limit=50` (default limit=50, max=500) |
| DELETE/PUT support | Add `requireDelete()`, `requirePut()` to `HttpApiServer` |
| Path parameters | `/api/entities/{uuid}` — extracted via helper method |
| Paginated response | `{"total": 150, "offset": 0, "limit": 50, "data": [...]}` |
| Mutating response | `{"success": true, "data": {...}}` or `{"error": "message"}` |

### HTTP Status Codes

| Status | Meaning |
|---|---|
| 200 | Success |
| 400 | Bad request (missing params, invalid JSON) |
| 404 | Not found (entity, world, asset) |
| 405 | Method not allowed |
| 500 | Internal server error |
| 504 | Timeout (async world operations) |

---

## Server Endpoints

**Handler:** `ServerHandler.java` (new)
**Registration:** `/api/server`

### `GET /api/health`

Health check. Already exists (inline in `ExamplePlugin`).

**Response:**
```json
{"status": "ok"}
```

---

### `GET /api/server/info`

Server overview information.

**Response:**
```json
{
  "playerCount": 5,
  "worlds": ["default", "creative"],
  "threadPoolSize": 8,
  "pluginVersion": "1.0.0"
}
```

**Hytale API:** `Universe.get()`, `HytaleServer`

---

### `GET /api/server/config`

Read current plugin configuration.

**Response:**
```json
{
  "port": 8080,
  "threadPoolSize": 8
}
```

**Hytale API:** `ApiConfig`

---

### `POST /api/server/config`

Update plugin configuration.

**Request Body:**
```json
{
  "port": 9090,
  "threadPoolSize": 12
}
```

**Response:**
```json
{"success": true}
```

**Note:** Port changes require restart. Thread pool changes can be applied live.

**Hytale API:** `ApiConfig`

---

## Player Endpoints

**Handler:** `PlayersHandler.java` (expanded)
**Registration:** `/api/players`

### `GET /api/players`

List connected players. Already exists — enhanced with pagination and optional stats.

**Query Parameters:**

| Parameter | Default | Description |
|---|---|---|
| `world` | `"default"` | Filter by world |
| `offset` | `0` | Pagination offset |
| `limit` | `50` | Max results (max 500) |
| `includeStats` | `false` | Include stat values in response |

**Response:**
```json
{
  "total": 12,
  "offset": 0,
  "limit": 50,
  "data": [
    {
      "uuid": "550e8400-e29b-41d4-a716-446655440000",
      "name": "PlayerName",
      "x": 100.5,
      "y": 64.0,
      "z": 200.3,
      "world": "world-uuid"
    }
  ]
}
```

With `includeStats=true`, each player object also includes:
```json
{
  "stats": {
    "health": {"current": 20.0, "max": 20.0},
    "stamina": {"current": 100.0, "max": 100.0},
    "mana": null,
    "oxygen": {"current": 10.0, "max": 10.0}
  }
}
```

**Hytale API:** `Universe.get().getPlayers()`, `PlayerRef`, `EntityStatMap`

---

### `GET /api/players/{uuid}`

Get single player detail.

**Response:**
```json
{
  "uuid": "550e8400-e29b-41d4-a716-446655440000",
  "name": "PlayerName",
  "x": 100.5,
  "y": 64.0,
  "z": 200.3,
  "world": "world-uuid",
  "stats": {
    "health": {"current": 20.0, "max": 20.0},
    "stamina": {"current": 100.0, "max": 100.0},
    "mana": null,
    "oxygen": {"current": 10.0, "max": 10.0},
    "signatureEnergy": null,
    "ammo": null
  }
}
```

**Errors:**
- `404` — Player not found or not online

**Hytale API:** `Universe.get().getPlayers()`, `PlayerRef`, `EntityStatMap`

---

### `GET /api/players/{uuid}/stats`

Get player stat values.

**Response:**
```json
{
  "health": {"current": 20.0, "max": 20.0},
  "stamina": {"current": 100.0, "max": 100.0},
  "mana": null,
  "oxygen": {"current": 10.0, "max": 10.0},
  "signatureEnergy": null,
  "ammo": null
}
```

**Hytale API:** `EntityStatMap`, `DefaultEntityStatTypes`

---

### `POST /api/players/{uuid}/stats`

Modify a player stat.

**Request Body:**
```json
{
  "stat": "health",
  "action": "set",
  "value": 20.0
}
```

| Field | Type | Description |
|---|---|---|
| `stat` | string | Stat name: `health`, `stamina`, `mana`, `oxygen`, `signatureEnergy`, `ammo` |
| `action` | string | `set`, `add`, `subtract`, `maximize`, `reset` |
| `value` | number | Value for `set`/`add`/`subtract` actions |

**Response:**
```json
{
  "success": true,
  "stat": "health",
  "current": 20.0,
  "max": 20.0
}
```

**Hytale API:** `EntityStatMap`

---

### `GET /api/players/{uuid}/inventory`

Get player inventory contents.

**Query Parameters:**

| Parameter | Default | Description |
|---|---|---|
| `container` | *(all)* | Filter by container: `hotbar`, `storage`, `armor`, `backpack`, `utility` |

**Response:**
```json
{
  "hotbar": [
    {"slot": 0, "itemId": "Sword_Iron", "quantity": 1, "durability": 50.0, "maxDurability": 100.0},
    {"slot": 1, "itemId": null, "quantity": 0}
  ],
  "storage": [...],
  "armor": [...],
  "backpack": [...],
  "utility": [...]
}
```

**Hytale API:** `Inventory` component, `ItemStack`

---

### `POST /api/players/{uuid}/inventory`

Modify a player inventory slot.

**Request Body:**
```json
{
  "container": "hotbar",
  "slot": 0,
  "action": "set",
  "itemId": "Sword_Iron",
  "quantity": 1
}
```

| Field | Type | Description |
|---|---|---|
| `container` | string | `hotbar`, `storage`, `armor`, `backpack`, `utility` |
| `slot` | int | Slot index |
| `action` | string | `set`, `add`, `remove`, `clear` |
| `itemId` | string | Item asset ID (for `set`/`add`) |
| `quantity` | int | Stack count (for `set`/`add`) |

**Response:**
```json
{"success": true}
```

**Hytale API:** `Inventory` component, `ItemStack`

---

### `POST /api/players/{uuid}/teleport`

Teleport player to position.

**Request Body:**
```json
{
  "x": 100.0,
  "y": 64.0,
  "z": 200.0,
  "world": "default"
}
```

| Field | Type | Required | Description |
|---|---|---|---|
| `x` | double | yes | X coordinate |
| `y` | double | yes | Y coordinate |
| `z` | double | yes | Z coordinate |
| `world` | string | no | Target world (default: current world) |

**Response:**
```json
{"success": true}
```

**Hytale API:** `TransformComponent`, `Universe`

---

### `POST /api/players/{uuid}/message`

Send a chat message to a player.

**Request Body:**
```json
{
  "message": "Hello player!"
}
```

**Response:**
```json
{"success": true}
```

**Hytale API:** `Player.sendMessage()`, `Message.raw()`

---

### `POST /api/players/{uuid}/kick`

Disconnect a player from the server.

**Request Body:**
```json
{
  "reason": "Kicked by admin"
}
```

**Response:**
```json
{"success": true}
```

**Hytale API:** `PlayerRef`

---

## Entity Endpoints

**Handler:** `EntitiesHandler.java` (expanded)
**Registration:** `/api/entities`

### `GET /api/entities`

List entities in a world. Already exists — enhanced with pagination, spatial filtering.

**Query Parameters:**

| Parameter | Default | Description |
|---|---|---|
| `world` | `"default"` | World to query |
| `type` | *(all)* | Filter by entity type ID |
| `name` | *(all)* | Filter by display name (partial match) |
| `offset` | `0` | Pagination offset |
| `limit` | `50` | Max results (max 500) |
| `cx` | *(none)* | Center X for spatial filter |
| `cz` | *(none)* | Center Z for spatial filter |
| `radius` | *(none)* | Radius for spatial filter (requires cx, cz) |

**Response:**
```json
{
  "total": 150,
  "offset": 0,
  "limit": 50,
  "data": [
    {
      "type": "Chicken",
      "uuid": "entity-uuid",
      "name": "Bob",
      "x": 100.5,
      "y": 64.0,
      "z": 200.3,
      "role": "Chicken_Brown",
      "maxHealth": 8,
      "stats": {
        "health": {"current": 8.0, "max": 8.0},
        "stamina": null,
        "mana": null,
        "oxygen": null
      }
    }
  ]
}
```

**Notes:**
- The `type` parameter filters by NPC type ID as returned by `/api/entities/types`
- The special type `"HyCitizens"` aggregates all citizen-type NPCs (matched by UUID pattern)
- When `cx`, `cz`, and `radius` are all provided, only entities within that circle are returned

**Hytale API:** `Universe`, `NPCEntity`, `TransformComponent`, `EntityStatMap`, `UUIDComponent`

---

### `GET /api/entities/types`

List available entity type IDs in a world. Already exists.

**Query Parameters:**

| Parameter | Default | Description |
|---|---|---|
| `world` | `"default"` | World to query |

**Response:**
```json
["Chicken", "Cow", "HyCitizens", "Goblin_Ogre", "Zombie"]
```

**Hytale API:** `NPCEntity`, `Universe`

---

### `GET /api/entities/{uuid}`

Get full detail for a single entity.

**Query Parameters:**

| Parameter | Default | Description |
|---|---|---|
| `world` | `"default"` | World to search |

**Response:**
```json
{
  "type": "Goblin_Ogre",
  "uuid": "entity-uuid",
  "name": "Goblin",
  "x": 100.5,
  "y": 64.0,
  "z": 200.3,
  "role": "Goblin_Ogre",
  "spawnRoleIndex": 1,
  "spawnConfiguration": 0,
  "spawnTime": "2026-04-01T12:00:00Z",
  "isDespawning": false,
  "maxHealth": 124,
  "appearance": "Goblin",
  "nameTranslationKey": "server.npcRoles.Goblin_Ogre.name",
  "invulnerable": false,
  "breathesInAir": true,
  "breathesInWater": false,
  "inertia": 0.9,
  "knockbackScale": 0.5,
  "canLeadFlock": false,
  "flockInfluenceRange": 10.0,
  "stats": {
    "health": {"current": 124.0, "max": 124.0},
    "stamina": null,
    "mana": null,
    "oxygen": null
  }
}
```

**Errors:**
- `404` — Entity not found

**Hytale API:** `UUIDComponent`, `NPCEntity`, `Role`, `TransformComponent`, `EntityStatMap`

---

### `POST /api/entities/spawn`

Spawn an NPC entity at a position.

**Request Body:**
```json
{
  "type": "Chicken_Brown",
  "world": "default",
  "x": 100.0,
  "y": 64.0,
  "z": 200.0
}
```

| Field | Type | Required | Description |
|---|---|---|---|
| `type` | string | yes | NPC role template name (from `/api/assets/npcs`) |
| `world` | string | no | World ID (default: `"default"`) |
| `x` | double | yes | X coordinate |
| `y` | double | yes | Y coordinate |
| `z` | double | yes | Z coordinate |

**Response:**
```json
{
  "success": true,
  "uuid": "spawned-entity-uuid"
}
```

**Errors:**
- `400` — Missing required fields or unknown NPC type
- `500` — Spawn failed
- `504` — Timeout

**Hytale API:** `NPCPlugin.get().spawnNPC()`, `Universe`

---

### `DELETE /api/entities/{uuid}`

Remove/despawn an entity.

**Query Parameters:**

| Parameter | Default | Description |
|---|---|---|
| `world` | `"default"` | World to search |

**Response:**
```json
{"success": true}
```

**Errors:**
- `404` — Entity not found

**Hytale API:** `UUIDComponent`, `CommandBuffer.removeEntity()`

---

### `GET /api/entities/{uuid}/stats`

Get entity stat values. Same format as player stats.

**Query Parameters:**

| Parameter | Default | Description |
|---|---|---|
| `world` | `"default"` | World to search |

**Response:**
```json
{
  "health": {"current": 124.0, "max": 124.0},
  "stamina": null,
  "mana": null,
  "oxygen": null,
  "signatureEnergy": null,
  "ammo": null
}
```

**Hytale API:** `EntityStatMap`, `DefaultEntityStatTypes`

---

### `POST /api/entities/{uuid}/stats`

Modify entity stat. Same format as player stats.

**Request Body:**
```json
{
  "stat": "health",
  "action": "set",
  "value": 50.0
}
```

**Response:**
```json
{
  "success": true,
  "stat": "health",
  "current": 50.0,
  "max": 124.0
}
```

---

### `GET /api/entities/{uuid}/inventory`

Get entity inventory. Same format as player inventory.

**Query Parameters:**

| Parameter | Default | Description |
|---|---|---|
| `world` | `"default"` | World to search |

**Response:** Same structure as `GET /api/players/{uuid}/inventory`

---

### `POST /api/entities/{uuid}/inventory`

Modify entity inventory. Same format as player inventory.

**Request Body:** Same structure as `POST /api/players/{uuid}/inventory`

---

### `GET /api/entities/{uuid}/role`

Get the role configuration of an NPC entity.

**Query Parameters:**

| Parameter | Default | Description |
|---|---|---|
| `world` | `"default"` | World to search |

**Response:**
```json
{
  "roleName": "Goblin_Ogre",
  "maxHealth": 124,
  "appearance": "Goblin",
  "invulnerable": false,
  "breathesInAir": true,
  "breathesInWater": false,
  "knockbackScale": 0.5,
  "defaultPlayerAttitude": "Hostile",
  "defaultNPCAttitude": "Friendly",
  "inventorySize": 6,
  "hotbarSize": 3,
  "offHandSlots": 0,
  "flockCanLead": false,
  "flockInfluenceRange": 10.0
}
```

**Hytale API:** `NPCEntity`, `Role`

---

### `POST /api/entities/{uuid}/teleport`

Teleport entity to position.

**Request Body:**
```json
{
  "x": 100.0,
  "y": 64.0,
  "z": 200.0,
  "world": "default"
}
```

**Response:**
```json
{"success": true}
```

**Hytale API:** `TransformComponent`

---

## World Endpoints

**Handler:** `WorldsHandler.java` (new — absorbs `SurfaceMapHandler`)
**Registration:** `/api/worlds`

### `GET /api/worlds`

List all worlds on the server.

**Response:**
```json
[
  {"id": "default", "playerCount": 5},
  {"id": "creative", "playerCount": 2}
]
```

**Hytale API:** `Universe.get()`

---

### `GET /api/worlds/{id}`

Get info about a specific world.

**Response:**
```json
{
  "id": "default",
  "playerCount": 5,
  "entityCount": 342
}
```

**Errors:**
- `404` — World not found

**Hytale API:** `Universe`, `World`

---

### `GET /api/worlds/{id}/surface`

Get surface block data for top-down map rendering. Already exists.

**Query Parameters:**

| Parameter | Default | Description |
|---|---|---|
| `x` | *(required)* | Center X coordinate |
| `z` | *(required)* | Center Z coordinate |
| `radius` | *(required)* | Radius in blocks (max 256) |

**Response:**
```json
{
  "world": "default",
  "centerX": 0,
  "centerZ": 0,
  "radius": 16,
  "surface": [
    {
      "x": -16,
      "z": -16,
      "y": 72,
      "block": "Soil_Grass",
      "r": 80,
      "g": 140,
      "b": 60
    },
    {
      "x": -16,
      "z": -15,
      "y": 64,
      "block": "Water_Still",
      "fluidId": 1,
      "r": 40,
      "g": 100,
      "b": 180
    }
  ]
}
```

**Notes:**
- Max radius is 256 blocks
- Async chunk loading with 60-second timeout
- Color comes from block tint or particle color

**Hytale API:** `World.getChunkAsync()`, `WorldChunk`, `BlockType`, `ChunkUtil`

---

### `GET /api/worlds/{id}/blocks`

Get block type at a specific position.

**Query Parameters:**

| Parameter | Default | Description |
|---|---|---|
| `x` | *(required)* | X coordinate |
| `y` | *(required)* | Y coordinate |
| `z` | *(required)* | Z coordinate |

**Response:**
```json
{
  "x": 100,
  "y": 64,
  "z": 200,
  "blockType": "Soil_Grass",
  "fluidId": 0
}
```

**Errors:**
- `400` — Missing coordinates
- `504` — Chunk load timeout

**Hytale API:** `World.getChunkAsync()`, `WorldChunk.getBlockType()`, `WorldChunk.getFluidId()`

---

### `POST /api/worlds/{id}/blocks`

Set a block at a specific position.

**Request Body:**
```json
{
  "x": 100,
  "y": 64,
  "z": 200,
  "blockType": "Rock_Granite"
}
```

**Response:**
```json
{"success": true}
```

**Errors:**
- `400` — Missing fields or unknown block type
- `504` — Timeout

**Hytale API:** `World`, `BlockType.getAssetMap()`

---

### `GET /api/worlds/{id}/chunks`

Get chunk info at chunk coordinates.

**Query Parameters:**

| Parameter | Default | Description |
|---|---|---|
| `cx` | *(required)* | Chunk X coordinate |
| `cz` | *(required)* | Chunk Z coordinate |

**Response:**
```json
{
  "cx": 3,
  "cz": 5,
  "loaded": true,
  "entityCount": 12
}
```

**Hytale API:** `World.getChunkAsync()`, `WorldChunk`, `ChunkUtil`

---

### `POST /api/worlds/{id}/prefabs`

Place a prefab at a position in a specific world.

**Request Body:**
```json
{
  "prefab": "buildings/house_small",
  "x": 100.0,
  "y": 64.0,
  "z": 200.0
}
```

**Response:**
```json
{"success": true}
```

**Errors:**
- `400` — Missing fields or prefab not found
- `504` — Timeout

**Notes:**
- Searches server, asset, and worldgen prefab directories
- Auto-appends `.json` or `.prefab.json` extension if needed

**Hytale API:** `PrefabStore`, `BlockSelection.placeNoReturn()`

---

## Asset Endpoints

**Handler:** `AssetsHandler.java` (expanded)
**Registration:** `/api/assets`

All asset endpoints are **read-only** (GET). Assets are queried dynamically from the server's runtime asset registries.

### `GET /api/assets`

Full asset tree. Already exists.

**Response:**
```json
{
  "blocks": {"Soil": ["Soil_Dirt", "Soil_Grass"], "Rock": ["Rock_Granite"]},
  "items": {"Sword": ["Sword_Iron", "Sword_Steel"], "Food": ["Food_Apple"]},
  "prefabs": {"server": [...], "assets": [...], "worldgen": [...]},
  "npcs": {"Goblin": ["Goblin_Ogre", "Goblin_Scrapper"], "Chicken": ["Chicken_Brown"]}
}
```

**Hytale API:** `BlockType.getAssetMap()`, `Item.getAssetMap()`, `NPCPlugin`, `PrefabStore`

---

### `GET /api/assets/blocks`

Block types grouped by prefix. Already exists.

**Response:**
```json
{
  "Soil": ["Soil_Dirt", "Soil_Grass", "Soil_Sand"],
  "Rock": ["Rock_Granite", "Rock_Limestone"]
}
```

**Hytale API:** `BlockType.getAssetMap()`

---

### `GET /api/assets/blocks/{id}`

Detail for a single block type.

**Response:**
```json
{
  "id": "Soil_Grass",
  "particleColor": {"r": 80, "g": 140, "b": 60, "a": 255},
  "tintUp": {"r": 100, "g": 180, "b": 60}
}
```

**Errors:**
- `404` — Block type not found

**Hytale API:** `BlockType.getAssetMap()`, `BlockType`

---

### `GET /api/assets/items`

Item types grouped by prefix. Already exists.

**Response:**
```json
{
  "Sword": ["Sword_Iron", "Sword_Steel"],
  "Food": ["Food_Apple", "Food_Beef_Raw"]
}
```

**Hytale API:** `Item.getAssetMap()`

---

### `GET /api/assets/items/{id}`

Detail for a single item type.

**Response:**
```json
{
  "id": "Sword_Iron",
  "maxStack": 1,
  "hasBlockType": false,
  "isConsumable": false
}
```

**Errors:**
- `404` — Item not found

**Hytale API:** `Item.getAssetMap()`, `Item`

---

### `GET /api/assets/prefabs`

Prefab file listing. Already exists.

**Response:**
```json
{
  "server": ["/path/to/prefab1.json"],
  "buildings": ["/path/to/house.prefab.json"],
  "worldgen": ["/path/to/tree.json"]
}
```

**Hytale API:** `PrefabStore`

---

### `GET /api/assets/npcs`

NPC role template names grouped by prefix. Already exists.

**Response:**
```json
{
  "Goblin": ["Goblin_Ogre", "Goblin_Scrapper", "Goblin_Thief"],
  "Chicken": ["Chicken_Brown", "Chicken_White"]
}
```

**Hytale API:** `NPCPlugin.get().getRoleTemplateNames()`

---

### `GET /api/assets/npcs/{name}`

Detail for a single NPC role template.

**Response:**
```json
{
  "name": "Goblin_Ogre",
  "maxHealth": 124,
  "appearance": "Goblin",
  "invulnerable": false,
  "knockbackScale": 0.5,
  "defaultPlayerAttitude": "Hostile",
  "defaultNPCAttitude": "Friendly",
  "inventorySize": 6,
  "hotbarSize": 3,
  "offHandSlots": 0,
  "breathesInAir": true,
  "breathesInWater": false,
  "flockCanLead": false,
  "flockInfluenceRange": 10.0,
  "dropList": "Goblin_Ogre_Drops"
}
```

**Errors:**
- `404` — NPC role not found

**Hytale API:** `NPCPlugin`, `Role`

---

### `GET /api/assets/models`

Model asset listing, grouped by prefix.

**Response:**
```json
{
  "Goblin": ["Goblin_Ogre", "Goblin_Scrapper"],
  "Minecart": ["Minecart"]
}
```

**Hytale API:** `ModelAsset.getAssetMap()`

---

### `GET /api/assets/sounds`

Sound event listing, grouped by prefix. Mirrors `/api/sound/list`.

**Response:**
```json
{
  "SFX_Sword": ["SFX_Sword_Swing", "SFX_Sword_Impact"],
  "Ambient": ["Ambient_Wind", "Ambient_Rain"]
}
```

**Hytale API:** `SoundEvent.getAssetMap()`

---

### `GET /api/assets/search`

Search across all asset types by keyword.

**Query Parameters:**

| Parameter | Default | Description |
|---|---|---|
| `q` | *(required)* | Search query string |
| `category` | *(all)* | Filter by: `blocks`, `items`, `prefabs`, `npcs`, `models`, `sounds` |
| `limit` | `50` | Max results |

**Response:**
```json
{
  "blocks": ["Soil_Grass", "Soil_Grass_Dry"],
  "items": ["Food_Grass_Seeds"],
  "npcs": []
}
```

**Notes:**
- Case-insensitive substring match on asset IDs
- When `category` is specified, only that category is searched

**Hytale API:** All asset maps

---

## Sound Endpoints

**Handler:** `SoundHandler.java` (minor additions)
**Registration:** `/api/sound`

### `GET /api/sound/list`

List available sound events grouped by prefix. Already exists.

**Response:**
```json
{
  "SFX_Sword": ["SFX_Sword_Swing", "SFX_Sword_Impact"],
  "Ambient": ["Ambient_Wind", "Ambient_Rain"]
}
```

**Hytale API:** `SoundEvent.getAssetMap()`

---

### `POST /api/sound/play`

Play a one-shot 3D sound. Already exists.

**Request Body:**
```json
{
  "sound": "SFX_Sword_Swing",
  "world": "default",
  "x": 100.0,
  "y": 64.0,
  "z": 200.0
}
```

**Response:**
```json
{"success": true}
```

**Hytale API:** `SoundUtil.playSoundEvent3d()`, `SoundEvent`

---

### `POST /api/sound/ambient`

Start a looping ambient sound zone. Already exists.

**Request Body:**
```json
{
  "sound": "Ambient_Wind",
  "world": "default",
  "x": 100.0,
  "y": 64.0,
  "z": 200.0,
  "minX": 50.0,
  "minZ": 150.0,
  "maxX": 150.0,
  "maxZ": 250.0,
  "interval": 5
}
```

| Field | Type | Required | Default | Description |
|---|---|---|---|---|
| `sound` | string | yes | — | Sound event ID |
| `world` | string | no | `"default"` | World ID |
| `x`, `y`, `z` | float | yes | — | Center position |
| `minX`, `minZ` | float | no | `x - 50` | Area min bounds |
| `maxX`, `maxZ` | float | no | `x + 50` | Area max bounds |
| `interval` | int | no | `5` | Repeat interval in seconds |

**Response:**
```json
{
  "success": true,
  "key": "Ambient_Wind@100,64,200"
}
```

---

### `POST /api/sound/ambient/stop`

Stop ambient sound zone(s). Already exists.

**Request Body:**
```json
{
  "key": "Ambient_Wind@100,64,200"
}
```

- If `key` is provided, stops that specific zone
- If no `key`, stops all ambient zones

**Response:**
```json
{"success": true}
```

---

### `GET /api/sound/zones`

List active ambient sound zones. Already exists.

**Query Parameters:**

| Parameter | Default | Description |
|---|---|---|
| `world` | *(all)* | Filter by world |

**Response:**
```json
[
  {
    "key": "Ambient_Wind@100,64,200",
    "sound": "Ambient_Wind",
    "world": "default",
    "x": 100.0,
    "y": 64.0,
    "z": 200.0,
    "minX": 50.0,
    "minZ": 150.0,
    "maxX": 150.0,
    "maxZ": 250.0,
    "interval": 5
  }
]
```

---

### `GET /api/sound/categories`

List available sound categories. New endpoint.

**Response:**
```json
["sfx", "ambient", "music", "ui"]
```

**Hytale API:** `SoundCategory` enum

---

## Place Endpoints

**Handler:** `PlaceHandler.java` (unchanged — kept for backward compatibility)
**Registration:** `/api/place`

### `POST /api/place`

Spawn NPC or place prefab. Already exists.

**Request Body:**
```json
{
  "category": "npcs",
  "id": "Chicken_Brown",
  "world": "default",
  "x": 100.0,
  "y": 64.0,
  "z": 200.0
}
```

| Field | Type | Required | Default | Description |
|---|---|---|---|---|
| `category` | string | yes | — | `"npcs"` or `"prefabs"` |
| `id` | string | yes | — | Asset ID or file path |
| `world` | string | no | `"default"` | World ID |
| `x`, `y`, `z` | double | yes | — | Position |

**Response:**
```json
{"success": true}
```

**Notes:**
- NPCs are spawned 1 block above specified Y coordinate
- Prefabs auto-append `.json` or `.prefab.json` extension
- 10-second timeout for world execution
- For new code, prefer `POST /api/entities/spawn` (NPCs) or `POST /api/worlds/{id}/prefabs` (prefabs)

**Hytale API:** `NPCPlugin.spawnNPC()`, `PrefabStore`, `BlockSelection`

---

## Command Endpoints

**Handler:** `CommandHandler.java` (new)
**Registration:** `/api/commands`

### `GET /api/commands/list`

List registered server commands.

**Response:**
```json
[
  {"name": "example", "description": "Example command"},
  {"name": "teleport", "description": "Teleport a player"}
]
```

**Hytale API:** Command registry

---

### `POST /api/commands/execute`

Execute a server command.

**Request Body:**
```json
{
  "command": "example",
  "args": ["arg1", "arg2"]
}
```

| Field | Type | Required | Description |
|---|---|---|---|
| `command` | string | yes | Command name |
| `args` | string[] | no | Command arguments |

**Response:**
```json
{
  "success": true,
  "output": "Command executed successfully"
}
```

**Errors:**
- `400` — Unknown command or invalid arguments
- `500` — Command execution failed

**Hytale API:** `AbstractCommand`, `CommandContext`

---

## Infrastructure Changes

Changes needed to `HttpApiServer`, `JsonUtil`, and supporting classes before implementing new endpoints.

### HttpApiServer.java

New helper methods:

```java
// HTTP method helpers
public static boolean requirePut(HttpExchange exchange)    // Same pattern as requirePost()
public static boolean requireDelete(HttpExchange exchange)  // Same pattern as requirePost()
public static boolean requireMethod(HttpExchange exchange, String... methods)  // Generic version

// Path parameter extraction
public static String extractPathParam(HttpExchange exchange, String prefix)
// e.g., extractPathParam(exchange, "/api/entities/") → returns UUID string

// Pagination helper
public static void sendPaginatedJson(HttpExchange exchange, int total, int offset, int limit, String dataJson)
// Wraps data in {"total": N, "offset": N, "limit": N, "data": [...]}
```

### JsonUtil.java

New JSON building helpers:

```java
public static String jsonArray(List<String> items)           // Build JSON array
public static String jsonObject(Map<String, String> fields)  // Build JSON object
public static String paginationWrapper(int total, int offset, int limit, String data)
```

### EntityLookup.java (new utility)

Shared entity lookup across handlers:

```java
public class EntityLookup {
    // Find entity by UUID in a world's entity store
    public static Ref<EntityStore> findEntityByUuid(World world, String uuid)

    // Find player by UUID across all connected players
    public static PlayerRef findPlayerByUuid(String uuid)
}
```

### ApiConfig.java

Add configurable thread pool size:

```java
private int threadPoolSize = 8;  // was hardcoded to 4
```

### ExamplePlugin.java

Register new handlers:

```java
// Existing (keep)
this.apiServer.registerHandler("/api/assets", new AssetsHandler());
this.apiServer.registerHandler("/api/sound", new SoundHandler());
this.apiServer.registerHandler("/api/place", new PlaceHandler());
this.apiServer.registerHandler("/api/players", new PlayersHandler());
this.apiServer.registerHandler("/api/entities", new EntitiesHandler());

// Absorb SurfaceMapHandler into WorldsHandler
this.apiServer.registerHandler("/api/worlds", new WorldsHandler());

// New handlers
this.apiServer.registerHandler("/api/commands", new CommandHandler(this));
this.apiServer.registerHandler("/api/server", new ServerHandler(this));
```

**Note:** `com.sun.net.httpserver` uses prefix matching. `/api/worlds` catches `/api/worlds`, `/api/worlds/{id}`, `/api/worlds/{id}/surface`, etc. Each handler dispatches internally based on the full path.

---

## Implementation Priority

### Phase 2a — High Priority

1. `HttpApiServer` infrastructure (new method helpers, path param extraction)
2. `JsonUtil` enhancements (fluent builder, array support, pagination wrapper)
3. `EntityLookup` utility
4. `WorldsHandler` (absorbs `SurfaceMapHandler`, adds world listing, block access)
5. Enhanced `PlayersHandler` (single player, stats, teleport, message)
6. Enhanced `EntitiesHandler` (single entity, spawn, delete, teleport, stats)

### Phase 2b — Medium Priority

7. `ServerHandler` (info, config)
8. `CommandHandler` (list, execute)
9. Enhanced `AssetsHandler` (single asset detail, search)
10. Pagination across all list endpoints

### Phase 2c — Lower Priority

11. Inventory endpoints (player + entity) — requires deeper inventory API research
12. Role query endpoints
13. Block set endpoints (`POST /api/worlds/{id}/blocks`)
14. Sound categories endpoint
15. Prefab placement via worlds endpoint
