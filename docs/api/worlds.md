# Worlds

## `GET /api/worlds`

Returns a list of all worlds on the server.

### Response

```json
[
  { "id": "default", "playerCount": 5 },
  { "id": "creative", "playerCount": 2 }
]
```

---

## `GET /api/worlds/{id}`

Returns info about a specific world.

### Response

```json
{
  "id": "default",
  "playerCount": 5
}
```

### Errors

- `404` — World not found.

---

## `GET /api/worlds/{id}/surface`

Returns surface block data for top-down map rendering. Scans a rectangular region and returns the topmost block at each XZ position.

### Query Parameters

| Parameter | Default | Description |
|---|---|---|
| `x` | `0` | Center X coordinate |
| `z` | `0` | Center Z coordinate |
| `radius` | `16` | Radius in blocks (max 256) |

### Response

```json
{
  "world": "default",
  "centerX": 0,
  "centerZ": 0,
  "radius": 16,
  "surface": [
    {
      "x": -16, "z": -16, "y": 72,
      "block": "Soil_Grass",
      "r": 80, "g": 140, "b": 60
    },
    {
      "x": -16, "z": -15, "y": 64,
      "block": "Water_Still",
      "fluidId": 1,
      "r": 40, "g": 100, "b": 180
    }
  ]
}
```

### Fields

| Field | Type | Description |
|---|---|---|
| `x`, `z` | int | Block coordinates |
| `y` | int | Surface height |
| `block` | string | Block type ID |
| `r`, `g`, `b` | int | RGB color (from tint or particle color) |
| `fluidId` | int | Fluid ID if present (omitted if 0) |

### Notes

- Max radius is 256 blocks.
- Uses async chunk loading with 60-second timeout.
- Color comes from block top-face tint or particle color as fallback.

---

## `GET /api/worlds/{id}/blocks`

Returns the block type at a specific position.

### Query Parameters

| Parameter | Required | Description |
|---|---|---|
| `x` | yes | X coordinate |
| `y` | yes | Y coordinate |
| `z` | yes | Z coordinate |

### Response

```json
{
  "x": 100, "y": 64, "z": 200,
  "blockType": "Soil_Grass",
  "fluidId": 0
}
```

### Errors

- `400` — Missing or invalid coordinates.
- `404` — Chunk not loaded.
- `504` — Chunk load timeout.

---

## `POST /api/worlds/{id}/blocks`

Set a block at a specific position.

### Request Body

```json
{
  "x": 100,
  "y": 64,
  "z": 200,
  "blockType": "Rock_Granite"
}
```

### Response

```json
{ "success": true }
```

### Errors

- `400` — Missing fields or unknown block type.
- `504` — Timeout.

---

## `GET /api/worlds/{id}/chunks`

Returns info about a chunk at the given chunk coordinates.

### Query Parameters

| Parameter | Required | Description |
|---|---|---|
| `cx` | yes | Chunk X coordinate |
| `cz` | yes | Chunk Z coordinate |

### Response

```json
{
  "cx": 3, "cz": 5,
  "loaded": true
}
```

---

## `POST /api/worlds/{id}/prefabs`

Place a prefab at a position in the world.

### Request Body

```json
{
  "prefab": "buildings/house_small",
  "x": 100.0,
  "y": 64.0,
  "z": 200.0
}
```

### Response

```json
{ "success": true }
```

### Notes

- Searches server, asset, and worldgen prefab directories.
- Auto-appends `.json` or `.prefab.json` extension if needed.
- 10-second timeout for world execution.

### Errors

- `400` — Missing prefab or coordinates.
- `404` — World not found.
- `500` — Prefab not found or placement error.
