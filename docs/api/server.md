# Server

## `GET /api/server/info`

Returns server overview information.

### Response

```json
{
  "playerCount": 5,
  "pluginVersion": "1.0.0"
}
```

---

## `GET /api/server/config`

Returns current plugin configuration.

### Response

```json
{
  "port": 8080
}
```
