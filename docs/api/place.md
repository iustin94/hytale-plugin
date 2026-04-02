# Place

## `POST /api/place`

Spawns an NPC or places a prefab at a given position in the world.

### Request Body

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

| Field | Type | Required | Description |
|---|---|---|---|
| `category` | string | Yes | `"npcs"` or `"prefabs"` |
| `id` | string | Yes | The NPC role name or prefab file path |
| `world` | string | No | World ID (default: `"default"`) |
| `x`, `y`, `z` | number | Yes | Target position coordinates |

### Categories

#### `npcs`

Spawns an NPC using `NPCPlugin.spawnNPC()`. The `id` should be a role template name (as returned by `/api/assets/npcs`). The NPC is placed 1 block above the given Y coordinate.

#### `prefabs`

Places a prefab structure at the given position. The `id` can be:
- An absolute file path (as returned by `/api/assets/prefabs`)
- A relative path resolved against the server prefabs directory
- A prefab name (looked up via `getServerPrefab` or `getAssetPrefabFromAnyPack`)

If the path doesn't end in `.json`, the handler tries appending `.json` and `.prefab.json`.

### Response

**Success:**

```json
{
  "success": true
}
```

**Error:**

```json
{
  "error": "Prefab not found: SomePrefab"
}
```

### Notes

- Uses a 10-second timeout for world execution.
- CORS preflight (`OPTIONS`) is handled automatically.
