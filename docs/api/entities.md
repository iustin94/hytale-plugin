# Entities

## `GET /api/entities/types`

Returns a sorted list of all available entity type IDs in the server.

### Query Parameters

| Parameter | Default | Description |
|---|---|---|
| `world` | `"default"` | World ID (reserved for future filtering) |

### Response

```json
["Chicken", "Cow", "HyCitizens", "Zombie"]
```

### Notes

- Individual HyCitizen instances (whose typeId matches `HyCitizens_<uuid>_...`) are consolidated into a single `"HyCitizens"` entry.
- The list is sorted alphabetically.

---

## `GET /api/entities`

Returns NPC entities in a world, with pagination, type filtering, and spatial filtering.

### Query Parameters

| Parameter | Default | Description |
|---|---|---|
| `world` | `"default"` | World ID to query |
| `type` | `""` (all) | Filter by entity type. Use `"HyCitizens"` for all citizens |
| `offset` | `0` | Pagination offset |
| `limit` | `50` | Max results (max 500) |
| `cx` | — | Center X for spatial filter |
| `cz` | — | Center Z for spatial filter |
| `radius` | — | Radius for spatial filter (requires `cx` and `cz`) |

### Response

```json
{
  "total": 150,
  "offset": 0,
  "limit": 50,
  "data": [
    {
      "type": "Chicken",
      "name": "",
      "uuid": "entity-uuid",
      "x": 100.5,
      "y": 64.0,
      "z": 200.3,
      "role": "Chicken_Brown",
      "spawnRoleIndex": 0,
      "spawnConfiguration": 0,
      "spawnTime": "2026-04-01T12:00:00Z",
      "isDespawning": false,
      "maxHealth": 8,
      "stats": {
        "health": { "current": 8.0, "max": 8.0 },
        "stamina": null,
        "mana": null,
        "oxygen": null
      }
    }
  ]
}
```

### Filtering Examples

```
GET /api/entities?type=HyCitizens          # All citizens
GET /api/entities?type=Chicken             # Only chickens
GET /api/entities?cx=100&cz=200&radius=50  # Within 50 blocks of (100, 200)
GET /api/entities?offset=50&limit=25       # Page 3
```

### Notes

- The `HyCitizens` type filter matches all entities whose typeId starts with `"HyCitizens_"`.
- Spatial filter uses XZ distance (ignores Y).
- 10-second timeout for world execution.

---

## `GET /api/entities/{uuid}`

Returns full detail for a single entity by UUID.

### Query Parameters

| Parameter | Default | Description |
|---|---|---|
| `world` | `"default"` | World to search |

### Response

Full entity object with all role properties and stats (same fields as list response).

### Errors

- `404` — Entity not found or not an NPC.

---

## `DELETE /api/entities/{uuid}`

Remove/despawn an entity from the world.

### Query Parameters

| Parameter | Default | Description |
|---|---|---|
| `world` | `"default"` | World to search |

### Response

```json
{ "success": true }
```

### Errors

- `404` — Entity not found.

---

## `POST /api/entities/spawn`

Spawn an NPC entity at a position.

### Request Body

```json
{
  "type": "Chicken_Brown",
  "world": "default",
  "x": 100.0,
  "y": 64.0,
  "z": 200.0
}
```

| Field | Type | Required | Default | Description |
|---|---|---|---|---|
| `type` | string | yes | — | NPC role template name (from `/api/assets/npcs`) |
| `world` | string | no | `"default"` | World ID |
| `x`, `y`, `z` | double | yes | — | Spawn position |

### Response

```json
{ "success": true }
```

### Notes

- NPCs are spawned 1 block above the specified Y coordinate.
- 10-second timeout.

### Errors

- `400` — Missing type or coordinates.
- `404` — World not found.
- `500` — Spawn failed.

---

## `GET /api/entities/{uuid}/stats`

Returns stat values for an entity.

### Query Parameters

| Parameter | Default | Description |
|---|---|---|
| `world` | `"default"` | World to search |

### Response

```json
{
  "health": { "current": 8.0, "max": 8.0 },
  "stamina": null,
  "mana": null,
  "oxygen": null
}
```

---

## `POST /api/entities/{uuid}/stats`

Modify an entity's stat value. Same request/response format as [player stats](#post-apiplayersuuidstats).

### Request Body

```json
{
  "stat": "health",
  "action": "set",
  "value": 50.0
}
```

---

## `GET /api/entities/{uuid}/role`

Returns the role configuration of an NPC entity.

### Query Parameters

| Parameter | Default | Description |
|---|---|---|
| `world` | `"default"` | World to search |

### Response

```json
{
  "roleName": "Goblin_Ogre",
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
  "flockAllowedRoles": ["Goblin_Scrapper"]
}
```

### Errors

- `404` — Entity not found or not an NPC.

---

## `POST /api/entities/{uuid}/teleport`

Teleport an entity to a position.

### Query Parameters

| Parameter | Default | Description |
|---|---|---|
| `world` | `"default"` | World to search |

### Request Body

```json
{
  "x": 100.0,
  "y": 64.0,
  "z": 200.0
}
```

### Response

```json
{ "success": true }
```

### Errors

- `400` — Invalid coordinates.
- `404` — Entity not found.

---

## Entity Fields Reference

### Core Identity

| Field | Type | Description |
|---|---|---|
| `type` | string | Full NPC type ID |
| `name` | string | Display name |
| `uuid` | string | Entity UUID |
| `citizenId` | string | *(HyCitizens only)* Citizen identity UUID |

### Position

| Field | Type | Description |
|---|---|---|
| `x`, `y`, `z` | number | World position |

### Role & Spawn

| Field | Type | Description |
|---|---|---|
| `role` | string | Current role name |
| `spawnRoleIndex` | int | Role index at spawn |
| `spawnConfiguration` | int | Spawn configuration index |
| `spawnTime` | string | ISO-8601 spawn timestamp |
| `isDespawning` | boolean | Currently despawning |

### Role Properties

| Field | Type | Description |
|---|---|---|
| `maxHealth` | int | Maximum health from role |
| `appearance` | string | Model/appearance asset name |
| `nameTranslationKey` | string | Localization key |
| `invulnerable` | boolean | Cannot take damage |
| `breathesInAir` | boolean | Breathes in air |
| `breathesInWater` | boolean | Breathes in water |
| `inertia` | number | Movement inertia |
| `knockbackScale` | number | Knockback multiplier |
| `pickupDropOnDeath` | boolean | Drops can be picked up |
| `deathAnimationTime` | number | Death animation duration |
| `despawnAnimationTime` | number | Despawn animation duration |
| `canLeadFlock` | boolean | Can be flock leader |
| `flockInfluenceRange` | number | Flock influence range |
| `dropListId` | string | Drop list ID |
| `balanceAsset` | string | Balance config asset |
| `deathInteraction` | string | Interaction on death |
| `interactionVars` | object | Interaction variables |
| `flockAllowedRoles` | array | Roles allowed in flock |

### Stats

| Field | Type | Description |
|---|---|---|
| `stats.health` | object/null | `{ "current": number, "max": number }` |
| `stats.stamina` | object/null | `{ "current": number, "max": number }` |
| `stats.mana` | object/null | `{ "current": number, "max": number }` |
| `stats.oxygen` | object/null | `{ "current": number, "max": number }` |
