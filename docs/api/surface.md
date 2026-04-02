# Surface Map

> **Note:** This endpoint is now part of the [Worlds](worlds.md#get-apiworldsidsurface) handler.

## `GET /api/worlds/{id}/surface`

Returns surface block data for a rectangular region of a world. Used for rendering top-down maps.

### Path Parameters

| Parameter | Description |
|---|---|
| `id` | World ID (e.g., `"default"`) |

### Query Parameters

| Parameter | Default | Description |
|---|---|---|
| `x` | `0` | Center X coordinate (block position) |
| `z` | `0` | Center Z coordinate (block position) |
| `radius` | `16` | Half-width of the square region (1-256) |

The scanned region spans from `(x - radius, z - radius)` to `(x + radius, z + radius)`.

### Response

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

### Surface Entry Fields

| Field | Type | Description |
|---|---|---|
| `x`, `z` | int | Block world coordinates |
| `y` | int | Surface height (highest solid block) |
| `block` | string | Block type ID at the surface |
| `r`, `g`, `b` | int | Map color (0-255) derived from block tint or particle color |
| `fluidId` | int | *(Present only if fluid detected)* Fluid type at or above surface |

### Color Derivation

Colors are determined in priority order:
1. **Top-face tint** (`tintUp`) -- best for top-down views. White tints (255,255,255) are skipped as neutral.
2. **Particle color** -- fallback when no tint is available.
3. For fluids, a default blue (40, 100, 180) is used regardless of fluid type.

### Notes

- Chunks are loaded asynchronously with a 60-second timeout.
- Blocks in unloaded or missing chunks are skipped.
- Maximum radius is 256 (produces up to 262,144 entries).
- The response is pre-allocated for performance based on the expected block count.
