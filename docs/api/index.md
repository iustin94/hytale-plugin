# HTTP API Reference

The plugin exposes a REST API via an embedded HTTP server (`com.sun.net.httpserver`). All responses are JSON with CORS enabled (`Access-Control-Allow-Origin: *`).

## Configuration

The API is configured via the `HttpApi` config file. Default port: **8080**, default thread pool: **8**.

```json
{
  "Port": 8080,
  "ThreadPoolSize": 8
}
```

## Base URL

```
http://<server-host>:8080/api
```

## Endpoints Overview

### Server

| Endpoint | Method | Description |
|---|---|---|
| [`/api/health`](health.md) | GET | Server health check |
| [`/api/server/info`](server.md#get-apiserverinfo) | GET | Server info (player count, version) |
| [`/api/server/config`](server.md#get-apiserverconfig) | GET | Plugin configuration |

### Players

| Endpoint | Method | Description |
|---|---|---|
| [`/api/players`](players.md) | GET | List connected players (paginated) |
| [`/api/players/{uuid}`](players.md#get-apiplayersuuid) | GET | Single player detail |
| [`/api/players/{uuid}/stats`](players.md#get-apiplayersuuidstats) | GET | Player stat values |
| [`/api/players/{uuid}/stats`](players.md#post-apiplayersuuidstats) | POST | Modify a player stat |
| [`/api/players/{uuid}/teleport`](players.md#post-apiplayersuuidteleport) | POST | Teleport player |
| [`/api/players/{uuid}/message`](players.md#post-apiplayersuuidmessage) | POST | Send message to player |
| [`/api/players/{uuid}/kick`](players.md#post-apiplayersuuidkick) | POST | Disconnect player |

### Entities

| Endpoint | Method | Description |
|---|---|---|
| [`/api/entities`](entities.md) | GET | List entities (paginated, filterable) |
| [`/api/entities/types`](entities.md#get-apientitytypes) | GET | List available entity type IDs |
| [`/api/entities/{uuid}`](entities.md#get-apientitiesuuid) | GET | Single entity detail |
| [`/api/entities/{uuid}`](entities.md#delete-apientitiesuuid) | DELETE | Remove/despawn entity |
| [`/api/entities/spawn`](entities.md#post-apientitiesspawn) | POST | Spawn NPC at position |
| [`/api/entities/{uuid}/stats`](entities.md#get-apientitiesuuidstats) | GET | Entity stat values |
| [`/api/entities/{uuid}/stats`](entities.md#post-apientitiesuuidstats) | POST | Modify entity stat |
| [`/api/entities/{uuid}/role`](entities.md#get-apientitiesuuidrole) | GET | Entity role configuration |
| [`/api/entities/{uuid}/teleport`](entities.md#post-apientitiesuuidteleport) | POST | Teleport entity |

### Worlds

| Endpoint | Method | Description |
|---|---|---|
| [`/api/worlds`](worlds.md) | GET | List all worlds |
| [`/api/worlds/{id}`](worlds.md#get-apiworldsid) | GET | World info |
| [`/api/worlds/{id}/surface`](worlds.md#get-apiworldsidsurface) | GET | Surface block map |
| [`/api/worlds/{id}/blocks`](worlds.md#get-apiworldsidblocks) | GET | Block at position |
| [`/api/worlds/{id}/blocks`](worlds.md#post-apiworldsidblocks) | POST | Set block at position |
| [`/api/worlds/{id}/chunks`](worlds.md#get-apiworldsidchunks) | GET | Chunk info |
| [`/api/worlds/{id}/prefabs`](worlds.md#post-apiworldsidprefabs) | POST | Place prefab |

### Assets

| Endpoint | Method | Description |
|---|---|---|
| [`/api/assets`](assets.md) | GET | Full asset tree |
| [`/api/assets/blocks`](assets.md#get-apiassetsblocks) | GET | Block types grouped |
| [`/api/assets/blocks/{id}`](assets.md#get-apiassetsblocksid) | GET | Single block detail |
| [`/api/assets/items`](assets.md#get-apiassetsitems) | GET | Item types grouped |
| [`/api/assets/items/{id}`](assets.md#get-apiassetsitemsid) | GET | Single item detail |
| [`/api/assets/prefabs`](assets.md#get-apiassetsprefabs) | GET | Prefab listing |
| [`/api/assets/npcs`](assets.md#get-apiassetsnpcs) | GET | NPC role templates grouped |
| [`/api/assets/npcs/{name}`](assets.md#get-apiassetsnpcsname) | GET | Single NPC role detail |
| [`/api/assets/models`](assets.md#get-apiassetsmodels) | GET | Model assets grouped |
| [`/api/assets/sounds`](assets.md#get-apiassetssounds) | GET | Sound events grouped |
| [`/api/assets/search`](assets.md#get-apiassetssearch) | GET | Search across asset types |

### Sound

| Endpoint | Method | Description |
|---|---|---|
| [`/api/sound/list`](sound.md#get-apisoundlist) | GET | List available sound events |
| [`/api/sound/categories`](sound.md#get-apisoundcategories) | GET | List sound categories |
| [`/api/sound/play`](sound.md#post-apisoundplay) | POST | Play sound at position |
| [`/api/sound/ambient`](sound.md#post-apisoundambient) | POST | Start ambient sound zone |
| [`/api/sound/ambient/stop`](sound.md#post-apisoundambientstop) | POST | Stop ambient sound(s) |
| [`/api/sound/zones`](sound.md#get-apisoundzones) | GET | List active ambient zones |

### Place (Legacy)

| Endpoint | Method | Description |
|---|---|---|
| [`/api/place`](place.md) | POST | Spawn NPC or place prefab |

### Commands

| Endpoint | Method | Description |
|---|---|---|
| [`/api/commands/list`](commands.md#get-apicommandslist) | GET | List registered commands |
| [`/api/commands/execute`](commands.md#post-apicommandsexecute) | POST | Execute server command |

## Error Format

All errors return a JSON object:

```json
{
  "error": "Description of what went wrong"
}
```

## Pagination

List endpoints support pagination via query parameters:

| Parameter | Default | Max | Description |
|---|---|---|---|
| `offset` | `0` | — | Number of items to skip |
| `limit` | `50` | `500` | Maximum items to return |

Paginated responses use this envelope:

```json
{
  "total": 150,
  "offset": 0,
  "limit": 50,
  "data": [...]
}
```

## Common Parameters

Several endpoints accept a `world` query parameter (default: `"default"`) to specify which world to query.
