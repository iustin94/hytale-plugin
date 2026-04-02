# Players

## `GET /api/players`

Returns a paginated list of all currently connected players.

### Query Parameters

| Parameter | Default | Description |
|---|---|---|
| `offset` | `0` | Pagination offset |
| `limit` | `50` | Max results (max 500) |
| `includeStats` | `false` | Include stat values in response |

### Response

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
      "world": "world-uuid-string"
    }
  ]
}
```

### Fields

| Field | Type | Description |
|---|---|---|
| `uuid` | string | Player's unique identifier |
| `name` | string | Player's username |
| `x`, `y`, `z` | number | Player's position (omitted if transform is unavailable) |
| `world` | string | UUID of the world the player is in |

### Notes

- Only valid (connected) players are included.
- Position fields are omitted entirely if the player's transform is not available.

---

## `GET /api/players/{uuid}`

Returns full detail for a single connected player.

### Response

```json
{
  "uuid": "550e8400-e29b-41d4-a716-446655440000",
  "name": "PlayerName",
  "x": 100.5,
  "y": 64.0,
  "z": 200.3,
  "world": "world-uuid-string",
  "stats": null
}
```

### Errors

- `404` — Player not found or not online.

---

## `GET /api/players/{uuid}/stats`

Returns stat values for a player. Requires world thread access.

### Response

```json
{
  "health": { "current": 20.0, "max": 20.0 },
  "stamina": { "current": 100.0, "max": 100.0 },
  "mana": null,
  "oxygen": { "current": 10.0, "max": 10.0 }
}
```

Null values indicate the player does not have that stat type.

### Errors

- `404` — Player not found.
- `504` — Timeout reading stats.

---

## `POST /api/players/{uuid}/stats`

Modify a player's stat value.

### Request Body

```json
{
  "stat": "health",
  "action": "set",
  "value": 20.0
}
```

| Field | Type | Description |
|---|---|---|
| `stat` | string | Stat name: `health`, `stamina`, `mana`, `oxygen` |
| `action` | string | `set`, `add`, `subtract`, `maximize`, `reset` |
| `value` | number | Value for `set`/`add`/`subtract` actions |

### Response

```json
{
  "success": true,
  "stat": "health",
  "current": 20.0,
  "max": 20.0
}
```

### Errors

- `400` — Missing stat, unknown stat, or invalid value.
- `404` — Player not found.

---

## `POST /api/players/{uuid}/teleport`

Teleport a player to a position.

### Request Body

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
| `x`, `y`, `z` | double | yes | Target coordinates |
| `world` | string | no | Target world (default: player's current world) |

### Response

```json
{ "success": true }
```

---

## `POST /api/players/{uuid}/message`

Send a chat message to a specific player.

### Request Body

```json
{
  "message": "Hello player!"
}
```

### Response

```json
{ "success": true }
```

### Errors

- `400` — Missing message.
- `404` — Player not found.

---

## `POST /api/players/{uuid}/kick`

Disconnect a player from the server.

### Request Body

```json
{
  "reason": "Kicked by admin"
}
```

### Response

```json
{ "success": true }
```

### Errors

- `404` — Player not found.
