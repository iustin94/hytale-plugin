# Assets

All asset endpoints are **read-only** (GET). Assets are queried dynamically from the server's runtime asset registries.

## `GET /api/assets`

Returns the full asset tree with blocks, items, prefabs, and NPCs grouped by prefix.

### Response

```json
{
  "blocks": { "Soil": ["Soil_Dirt", "Soil_Grass"], "Rock": ["Rock_Granite"] },
  "items": { "Sword": ["Sword_Iron"], "Food": ["Food_Apple"] },
  "prefabs": { "server": [...], "buildings": [...] },
  "npcs": { "Goblin": ["Goblin_Ogre"], "Chicken": ["Chicken_Brown"] }
}
```

---

## `GET /api/assets/blocks`

Block types grouped by prefix (text before first underscore).

### Response

```json
{
  "Soil": ["Soil_Dirt", "Soil_Grass", "Soil_Sand"],
  "Rock": ["Rock_Granite", "Rock_Limestone"]
}
```

---

## `GET /api/assets/blocks/{id}`

Detail for a single block type.

### Response

```json
{
  "id": "Soil_Grass",
  "particleColor": { "r": 80, "g": 140, "b": 60, "a": 255 },
  "tintUp": { "r": 100, "g": 180, "b": 60 }
}
```

### Errors

- `404` — Block type not found.

---

## `GET /api/assets/items`

Item types grouped by prefix. The `"Unknown"` item is excluded.

### Response

```json
{
  "Sword": ["Sword_Iron", "Sword_Steel"],
  "Food": ["Food_Apple", "Food_Beef_Raw"]
}
```

---

## `GET /api/assets/items/{id}`

Detail for a single item type.

### Response

```json
{
  "id": "Sword_Iron",
  "maxStack": 1,
  "hasBlockType": false,
  "isConsumable": false
}
```

### Errors

- `404` — Item not found.

---

## `GET /api/assets/prefabs`

Prefab file listing grouped by directory. Scans server, asset, and worldgen prefab directories.

### Response

```json
{
  "server": ["/path/to/prefab.json"],
  "buildings/houses": ["/path/to/house.json"],
  "worldgen": ["/path/to/tree.json"]
}
```

### Notes

- IDs are absolute file paths for use with the place endpoint.

---

## `GET /api/assets/npcs`

NPC role template names grouped by prefix. Per-instance HyCitizen roles (matching `HyCitizens_<uuid>_...`) are excluded.

### Response

```json
{
  "Goblin": ["Goblin_Ogre", "Goblin_Scrapper", "Goblin_Thief"],
  "Chicken": ["Chicken_Brown", "Chicken_White"]
}
```

---

## `GET /api/assets/npcs/{name}`

Detail for a single NPC role template.

### Response

```json
{
  "name": "Goblin_Ogre",
  "maxHealth": 124,
  "appearance": "Goblin",
  "invulnerable": false,
  "breathesInAir": true,
  "breathesInWater": false,
  "knockbackScale": 0.5,
  "inertia": 0.9,
  "canLeadFlock": false,
  "flockInfluenceRange": 10.0,
  "pickupDropOnDeath": true,
  "deathAnimationTime": 1.5,
  "despawnAnimationTime": 0.5,
  "nameTranslationKey": "server.npcRoles.Goblin_Ogre.name",
  "dropListId": "Goblin_Ogre_Drops",
  "balanceAsset": "npc_ogre_balance",
  "flockAllowedRoles": ["Goblin_Scrapper"]
}
```

### Errors

- `404` — NPC role not found.

---

## `GET /api/assets/models`

Model assets grouped by prefix.

### Response

```json
{
  "Goblin": ["Goblin_Ogre", "Goblin_Scrapper"],
  "Minecart": ["Minecart"]
}
```

---

## `GET /api/assets/sounds`

Sound events grouped by prefix. Same data as `/api/sound/list`.

### Response

```json
{
  "SFX_Sword": ["SFX_Sword_Swing", "SFX_Sword_Impact"],
  "Ambient": ["Ambient_Wind", "Ambient_Rain"]
}
```

---

## `GET /api/assets/search`

Search across all asset types by keyword.

### Query Parameters

| Parameter | Default | Description |
|---|---|---|
| `q` | *(required)* | Search query string |
| `category` | *(all)* | Filter: `blocks`, `items`, `prefabs`, `npcs`, `models`, `sounds` |
| `limit` | `50` | Max results per category (max 500) |

### Response

```json
{
  "blocks": ["Soil_Grass", "Soil_Grass_Dry"],
  "items": ["Food_Grass_Seeds"],
  "npcs": [],
  "models": [],
  "sounds": []
}
```

### Notes

- Case-insensitive substring match on asset IDs.
- When `category` is specified, only that category is searched and returned.

### Errors

- `400` — Missing `q` parameter.
