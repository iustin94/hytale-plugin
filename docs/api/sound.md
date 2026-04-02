# Sound

## `GET /api/sound/categories`

Returns all available sound categories.

### Response

```json
["SFX", "Ambient", "Music", "UI"]
```

---

## `GET /api/sound/list`

Returns all available sound events, grouped by prefix.

### Response

```json
{
  "Ambient": ["Ambient_Birds", "Ambient_Wind"],
  "UI": ["UI_Click", "UI_Open"]
}
```

---

## `POST /api/sound/play`

Plays a one-shot sound at a 3D position.

### Request Body

```json
{
  "sound": "Ambient_Birds",
  "world": "default",
  "x": 100.0,
  "y": 64.0,
  "z": 200.0,
  "category": "SFX"
}
```

| Field | Type | Required | Description |
|---|---|---|---|
| `sound` | string | Yes | Sound event ID |
| `world` | string | No | World ID (default: `"default"`) |
| `x`, `y`, `z` | number | Yes | 3D position to play the sound at |
| `category` | string | No | Sound category (default: `"SFX"`). Values: `SFX`, `Ambient`, `Music`, etc. |

### Response

```json
{
  "success": true
}
```

---

## `POST /api/sound/ambient`

Starts a looping ambient sound that repeats on a fixed interval. If a zone already exists at the same key, it is replaced.

### Request Body

```json
{
  "sound": "Ambient_Wind",
  "world": "default",
  "x": 100.0,
  "y": 64.0,
  "z": 200.0,
  "interval": 5,
  "minX": 50.0,
  "minZ": 150.0,
  "maxX": 150.0,
  "maxZ": 250.0
}
```

| Field | Type | Required | Description |
|---|---|---|---|
| `sound` | string | Yes | Sound event ID |
| `world` | string | No | World ID (default: `"default"`) |
| `x`, `y`, `z` | number | Yes | Center position |
| `interval` | int | No | Repeat interval in seconds (default: `5`) |
| `minX`, `minZ`, `maxX`, `maxZ` | number | No | Area bounds (default to point at x, z) |

### Response

```json
{
  "success": true,
  "key": "Ambient_Wind@100,64,200"
}
```

The `key` is auto-generated from the sound ID and position, and is used to stop the zone later.

---

## `POST /api/sound/ambient/stop`

Stops one or all ambient sound zones.

### Request Body

**Stop a specific zone:**

```json
{
  "key": "Ambient_Wind@100,64,200"
}
```

**Stop all zones** (omit `key`):

```json
{}
```

### Response

**Specific zone:**

```json
{
  "success": true
}
```

**All zones:**

```json
{
  "success": true,
  "stopped": 3
}
```

---

## `GET /api/sound/zones`

Lists all active ambient sound zones.

### Query Parameters

| Parameter | Default | Description |
|---|---|---|
| `world` | `""` (all) | Filter zones by world ID |

### Response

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
