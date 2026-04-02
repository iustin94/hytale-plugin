# Commands

## `GET /api/commands/list`

Returns a list of registered server commands.

### Response

```json
[
  { "name": "example", "description": "An example command" }
]
```

### Notes

- Currently returns statically known commands. Will be expanded as the Hytale API exposes more command introspection.

---

## `POST /api/commands/execute`

Execute a server command.

### Request Body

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

### Response

```json
{
  "success": true,
  "output": "Command executed successfully"
}
```

### Notes

- **Not yet implemented** — returns `501` status. Requires a `CommandSource` context from the Hytale API.

### Errors

- `400` — Missing command.
- `501` — Not implemented.
