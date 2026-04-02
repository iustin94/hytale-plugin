# Hytale Game Objects Reference

This document catalogs all game object types, components, and systems accessible through the Hytale server plugin API. These represent the **data model** that the REST API exposes through generic query endpoints.

---

## Table of Contents

1. [Entity Component System (ECS)](#entity-component-system)
2. [Core Components](#core-components)
3. [Stat System](#stat-system)
4. [NPC System](#npc-system)
5. [Inventory System](#inventory-system)
6. [Block System](#block-system)
7. [World System](#world-system)
8. [Asset System](#asset-system)
9. [Sound System](#sound-system)
10. [Interaction System](#interaction-system)
11. [Event System](#event-system)
12. [Command System](#command-system)
13. [World Generation System](#world-generation-system)
14. [Custom UI System](#custom-ui-system)

---

## Entity Component System

The Hytale engine uses an Entity Component System (ECS) architecture. Entities are unique IDs, components are pure data containers, and systems contain the logic.

### Core ECS Concepts

| Concept | Description |
|---|---|
| **Entity** | Unique identifier (no data or logic attached) |
| **Component** | Pure data container with getters/setters, no behavior |
| **System** | Logic that operates on entities matching a component query |
| **Store** | Central registry holding all entities and their components |
| **Holder** | Blueprint for an entity before it's added to the store |
| **Ref\<T\>** | Safe handle/pointer to an entity; tracks if entity is alive |
| **CommandBuffer** | Thread-safe queue for batching entity modifications |
| **ArchetypeChunk** | Memory-optimized chunk of entities sharing the same component set |

### Store Types

| Store | Description |
|---|---|
| **EntityStore** | Stores game entities; maintains lookup by UUID and NetworkId |
| **ChunkStore** | Stores block-related components and WorldChunk data |

### System Types

| System | Description |
|---|---|
| **EntityTickingSystem\<T\>** | Runs every tick for each entity matching a Query |
| **TickingSystem\<T\>** | Runs once per tick globally |
| **DelayedEntitySystem\<T\>** | EntityTickingSystem with configurable delay between runs |
| **RefSystem** | Listens for entity add/remove events |
| **RefChangeSystem\<T, C\>** | Listens for specific component add/set/remove events |

### Query System

Systems use `Query<T>` to filter entities by component presence:
- `Query.and(ComponentType...)` — entity must have all listed components
- `Query.not(ComponentType)` — entity must not have a component

### Codec System (Serialization)

The engine uses a codec-based serialization system for all data.

**Built-in Codec Types:**

| Codec | Java Type |
|---|---|
| `STRING` | String |
| `BOOLEAN` | boolean |
| `DOUBLE` | double |
| `FLOAT` | float |
| `BYTE` | byte |
| `SHORT` | short |
| `INTEGER` | int |
| `LONG` | long |
| `DOUBLE_ARRAY` | double[] |
| `FLOAT_ARRAY` | float[] |
| `INT_ARRAY` | int[] |
| `LONG_ARRAY` | long[] |
| `STRING_ARRAY` | String[] |
| `PATH` | Path |
| `INSTANT` | Instant |
| `DURATION` | Duration |
| `UUID_BINARY` | UUID |
| `UUID_STRING` | UUID |

Custom types use `BuilderCodec` with `KeyedCodec` fields, `MapCodec` for maps, and `EnumCodec` for enums.

---

## Core Components

These are the data components that can be attached to entities. The REST API exposes these as fields on entity query responses.

### Identity & Transform

| Component | Key Fields | Description |
|---|---|---|
| **UUIDComponent** | `uuid: UUID` | Persistent unique entity identifier |
| **NetworkId** | `id: int` | Required for entity to be visible to clients |
| **TransformComponent** | `position: Vector3d`, `rotation: Vector3f` | Entity position and rotation in world space |
| **DisplayNameComponent** | `displayName: String` | Rendered name above entity |

### Player Components

| Component | Key Fields | Description |
|---|---|---|
| **PlayerRef** | `username: String`, `uuid: UUID`, `language: String` | Player connection identity; persists across world switches |
| **Player** | *(world-specific gameplay data)* | Player's physical presence in a specific world; provides `sendMessage()`, inventory access |

### NPC Components

| Component | Key Fields | Description |
|---|---|---|
| **NPCEntity** | `npcTypeId: String`, `role: Role`, `roleName: String`, `spawnRoleIndex: int`, `spawnConfiguration: int`, `spawnInstant: Instant`, `isDespawning: boolean` | NPC identity and spawn metadata |
| **Role** | *(see NPC System section)* | NPC behavior definition with 70+ attributes |

### Physical Components

| Component | Key Fields | Description |
|---|---|---|
| **ModelComponent** | *(model data)* | 3D model attached to entity |
| **PersistentModel** | `modelAsset: String` | Saved model asset reference |
| **BoundingBox** | `min: Vector3d`, `max: Vector3d` | Collision and selection boundaries |
| **PropComponent** | *(prefab data)* | Marks entity as spawned from a prefab; auto-adds NetworkId |

### Interaction Components

| Component | Key Fields | Description |
|---|---|---|
| **Interactions** | *(interaction definitions)* | Interactive behaviors attached to entity |
| **Interactable** | *(flag)* | Marks entity as interactable by players |

### Permission Components

| Component | Key Fields | Description |
|---|---|---|
| **PermissionAttachment** | *(permission data)* | Permissions attached to a player entity |

---

## Stat System

Entity stats are managed via `EntityStatMap` component using `DefaultEntityStatTypes`.

### Available Stat Types

| Stat | Index Accessor | Description |
|---|---|---|
| **Health** | `DefaultEntityStatTypes.getHealth()` | Current/max health |
| **Stamina** | `DefaultEntityStatTypes.getStamina()` | Energy resource |
| **Mana** | `DefaultEntityStatTypes.getMana()` | Magic resource |
| **Oxygen** | `DefaultEntityStatTypes.getOxygen()` | Breathing resource |
| **Signature Energy** | `DefaultEntityStatTypes.getSignatureEnergy()` | Special ability resource |
| **Ammo** | `DefaultEntityStatTypes.getAmmo()` | Ammunition counter |

### EntityStatMap Operations

| Method | Description |
|---|---|
| `setStatValue(statIndex, value)` | Set stat to specific value |
| `addStatValue(statIndex, amount)` | Add to current value |
| `subtractStatValue(statIndex, amount)` | Subtract from current value |
| `maximizeStatValue(statIndex)` | Set to max |
| `resetStatValue(statIndex)` | Set to min |
| `getStatValue(statIndex)` | Get current value |
| `getMaxStatValue(statIndex)` | Get max value |

### JSON Representation

Stats are exposed in API responses as:

```json
{
  "health": { "current": 20.0, "max": 20.0 },
  "stamina": { "current": 100.0, "max": 100.0 },
  "mana": null,
  "oxygen": { "current": 10.0, "max": 10.0 },
  "signatureEnergy": null,
  "ammo": null
}
```

Null indicates the entity does not have that stat type.

---

## NPC System

The NPC system is data-driven with 183+ builder types. NPCs are configured via **Roles** which define behavior through **Instructions** containing **Sensors**, **Actions**, **Body Motions**, and **Head Motions**.

### Role Types

| Type | Description |
|---|---|
| **Abstract** | Base NPC role template; can be inherited by Variants |
| **Generic** | Standard standalone role implementation |
| **Variant** | Role derived from existing template via `Reference` + `Modify` |
| **Component** | Reusable logic block (instruction, sensor, etc.) referenced by other roles |

### Role Attributes

These are the configurable properties on every NPC role. The REST API returns these when querying entity details.

#### Core Identity

| Attribute | Type | Description |
|---|---|---|
| `MaxHealth` | number | Maximum health value |
| `Appearance` | string | Visual model/appearance reference |
| `DisplayNames` | string[] | Possible display names |
| `NameTranslationKey` | string | i18n key for display name |

#### Inventory & Equipment

| Attribute | Type | Description |
|---|---|---|
| `InventorySize` | int (0-36) | Number of inventory slots |
| `HotbarSize` | int (3-8) | Number of hotbar slots |
| `OffHandSlots` | int (0-4) | Number of off-hand slots |
| `HotbarItems` | ItemStack[] | Default hotbar contents |
| `OffHandItems` | ItemStack[] | Default off-hand contents |
| `Armor` | ItemStack[] | Default armor pieces |
| `PossibleInventoryItems` | string[] | Items NPC may carry |
| `DefaultOffHandSlot` | int | Default active off-hand slot |
| `DropList` | string | Loot table reference for death drops |

#### Physical Properties

| Attribute | Type | Default | Description |
|---|---|---|---|
| `Invulnerable` | boolean | false | Cannot take damage |
| `BreathesInAir` | boolean | true | Can breathe in air |
| `BreathesInWater` | boolean | false | Can breathe in water |
| `Inertia` | float | — | Movement inertia |
| `KnockbackScale` | float | 0.5 | Knockback multiplier |
| `CollisionDistance` | float | — | Collision detection distance |
| `CollisionRadius` | float | — | Collision radius |
| `OverrideHeadPitchAngle` | float | — | Override head pitch |
| `HeadPitchAngleRange` | float[] | — | Min/max head pitch |

#### Combat & Interaction

| Attribute | Type | Description |
|---|---|---|
| `CombatConfig` | object | Combat behavior configuration |
| `DeathAnimation` | string | Animation on death |
| `DeathAnimationTime` | float | Death animation duration (seconds) |
| `DespawnAnimation` | string | Animation on despawn |
| `DespawnAnimationTime` | float | Despawn animation duration |
| `DeathInteraction` | string | Interaction triggered on death |
| `InteractionVars` | object | Damage and interaction variable definitions |
| `DefaultPlayerAttitude` | string | Attitude toward players: `"Hostile"`, `"Friendly"`, `"Ignore"` |
| `DefaultNPCAttitude` | string | Attitude toward other NPCs |
| `AttitudeGroup` | string | Attitude group reference |

#### Flocking Behavior

| Attribute | Type | Description |
|---|---|---|
| `SeparationDistance` | float | Minimum distance from flock members |
| `SeparationWeight` | float | Separation force weight |
| `SeparationDistanceTarget` | float | Target separation distance |
| `FlockAllowedNPC` | string[] | NPC types allowed in flock |
| `FlockCanLead` | boolean | Whether NPC can lead a flock |
| `FlockInfluenceRange` | float | Range of flock influence |
| `FlockWeightAlignment` | float | Alignment behavior weight |
| `FlockWeightSeparation` | float | Separation behavior weight |
| `FlockWeightCohesion` | float | Cohesion behavior weight |
| `ApplyAvoidance` | boolean | Enable obstacle avoidance |
| `AvoidanceMode` | string | Avoidance algorithm mode |
| `EntityAvoidanceStrength` | float | Entity avoidance force |

#### State & Behavior

| Attribute | Type | Description |
|---|---|---|
| `StartState` | string | Initial state on spawn (e.g., `"Idle"`) |
| `DefaultSubState` | string | Default sub-state |
| `BusyStates` | string[] | States where NPC is considered busy |
| `MotionControllerList` | object[] | Movement controller configurations |
| `Instructions` | object[] | Behavior tree instructions |
| `InteractionInstruction` | object | Player interaction instruction |
| `StateTransitions` | object[] | State transition definitions with actions |
| `StateEvaluator` | object | State evaluation logic |
| `SpawnLockTime` | float | Time after spawn before AI activates |
| `SpawnParticles` | string | Particle effect on spawn |

### Motion Controllers

| Type | Key Parameters | Description |
|---|---|---|
| **Walk** | `MaxWalkSpeed`, `Gravity`, `MaxFallSpeed`, `Acceleration` | Ground-based movement |
| **Fly** | `MaxFlySpeed`, `Gravity`, `Acceleration` | Airborne movement |
| **Dive** | `MaxDiveSpeed`, `Acceleration` | Underwater movement |

### Body Motions

| Type | Key Parameters | Description |
|---|---|---|
| **Nothing** | — | Stand still |
| **Seek** | `SlowDownDistance`, `StopDistance`, `RelativeSpeed`, `UsePathfinder` | Move toward target |
| **Flee** | `RelativeSpeed` | Move away from target |
| **MaintainDistance** | `Distance`, `RelativeSpeed` | Keep distance from target |
| **Wander** | `MaxHeadingChange`, `RelativeSpeed` | Random wandering |
| **WanderInCircle** | `Radius`, `MaxHeadingChange`, `RelativeSpeed` | Circular wandering |
| **WanderInRect** | `Width`, `Height`, `RelativeSpeed` | Rectangular wandering |
| **Path** | `Waypoints`, `RelativeSpeed`, `Loop` | Follow waypoint path |
| **Leave** | `RelativeSpeed` | Leave current area |
| **Land** | `RelativeSpeed` | Landing (for flying NPCs) |
| **TakeOff** | `RelativeSpeed` | Take off (for flying NPCs) |
| **Teleport** | `Position` | Instant teleport |
| **Sequence** | `Looped`, `Motions[]` | Sequence of motions |
| **Timer** | `Time[min, max]`, `Motion` | Run motion for duration |
| **Flock** | *(flock params)* | Flock movement behavior |

### Head Motions

| Type | Key Parameters | Description |
|---|---|---|
| **Nothing** | — | Default head orientation |
| **Watch** | — | Look at detected target |
| **Aim** | `RelativeTurnSpeed` | Aim at target (combat) |
| **Observe** | `Range` | Look around observantly |
| **Sequence** | `Motions[]` | Sequence of head motions |
| **Timer** | `Time`, `Motion` | Head motion for duration |

### Sensors

Sensors detect conditions that trigger actions within instructions.

| Type | Key Parameters | Description |
|---|---|---|
| **Any** | `Once` | Always true |
| **State** | `State`, `Once` | Detects current state |
| **Target** | `Range`, `TargetSlot`, `Filters[]` | Detects target entity in range |
| **Mob** | `Range`, `Filters[]` | Detects NPCs matching filters |
| **Player** | `Range`, `Filters[]` | Detects players |
| **Beacon** | `Message`, `Range`, `TargetSlot` | Receives messages from other NPCs |
| **Damage** | `Combat`, `TargetSlot` | Detects incoming damage |
| **Leash** | `Range` | Detects distance from spawn point |
| **Health** | `Threshold`, `Below` | Health threshold check |
| **Age** | `MinAge`, `MaxAge` | Entity age check |
| **Alarm** | `AlarmId` | Alarm timer triggered |
| **Animation** | `Animation`, `Finished` | Animation state check |
| **Block** | `BlockType`, `Range` | Block type nearby |
| **BlockChange** | `Range` | Block changed nearby |
| **BlockType** | `BlockType` | Standing on block type |
| **InAir** | — | Entity is airborne |
| **InWater** | — | Entity is in water |
| **Kill** | `TargetSlot` | Entity killed target |
| **Light** | `Min`, `Max` | Light level check |
| **LineOfSight** | `Target` | Has line of sight to target |
| **SpotsMe** | `Range` | Target is looking at NPC |
| **Weather** | `WeatherType` | Current weather matches |
| **Time** | `Min`, `Max` | Time of day check |
| **Timer** | `Duration` | Timer elapsed |
| **Nav** | `Status` | Navigation status check |
| **Flag** | `FlagId`, `Value` | Flag value check |
| **And** | `Sensors[]` | All sensors must be true |
| **Or** | `Sensors[]` | Any sensor must be true |
| **Not** | `Sensor` | Inverts sensor result |

### Actions

Actions are executed when sensor conditions are met.

| Type | Key Parameters | Description |
|---|---|---|
| **State** | `State` | Transition to state |
| **ParentState** | `State` | Transition to imported parent state |
| **Attack** | `Attack`, `AttackPauseRange[min, max]` | Perform attack |
| **CombatAbility** | `Ability` | Use combat ability |
| **Die** | — | Kill entity |
| **Despawn** | — | Despawn entity |
| **Remove** | — | Remove entity from world |
| **DropItem** | `Item`, `Quantity` | Drop item |
| **PickUpItem** | `Range` | Pick up nearby item |
| **Inventory** | `Operation`, `Item`, `Slot`, `UseTarget` | Inventory manipulation |
| **PlayAnimation** | `Slot`, `Animation` | Play animation |
| **PlaySound** | `Sound`, `Category` | Play sound |
| **SetStat** | `Stat`, `Value` | Set stat value |
| **Spawn** | `Type`, `Position` | Spawn entity |
| **SpawnParticles** | `Particles` | Spawn particle effect |
| **Role** | `Role` | Change NPC role |
| **Appearance** | `Appearance` | Change appearance |
| **DisplayName** | `Name` | Change display name |
| **Mount** | `Target` | Mount entity |
| **Crouch** | `Crouch` | Toggle crouch |
| **Beacon** | `Message`, `TargetGroups[]`, `SendTargetSlot` | Send message to NPCs |
| **Notify** | `Message` | Send notification |
| **SetAlarm** | `AlarmId`, `Duration` | Set alarm timer |
| **SetFlag** | `FlagId`, `Value` | Set flag value |
| **SetInteractable** | `Interactable` | Toggle interactable |
| **SetLeashPosition** | — | Update leash anchor |
| **OpenShop** | `Shop` | Open shop interface |
| **OpenBarterShop** | `Shop` | Open barter interface |
| **StartObjective** | `Objective` | Start quest objective |
| **CompleteTask** | `Task` | Complete quest task |
| **TriggerSpawnBeacon** | `BeaconSpawn`, `Range` | Trigger spawn beacon |
| **TriggerSpawners** | `Range` | Trigger nearby spawners |
| **ApplyEntityEffect** | `Effect` | Apply status effect |
| **Random** | `Actions[]{Weight, Action}` | Random weighted action |
| **Sequence** | `Actions[]` | Execute actions in order |
| **Timeout** | `Delay[min, max]` | Wait before continuing |
| **Nothing** | — | Do nothing |
| **Log** | `Message` | Debug log |

### Entity Filters

Filters narrow down sensor target detection.

| Type | Key Parameters | Description |
|---|---|---|
| **Altitude** | `Min`, `Max` | Target altitude range |
| **Attitude** | `Attitudes[]` | Target attitude match |
| **Combat** | `InCombat` | Target combat state |
| **Flock** | `InFlock` | Target flock membership |
| **HeightDifference** | `Max` | Vertical distance limit |
| **InsideBlock** | `BlockType` | Target inside block type |
| **Inventory** | `HasItem` | Target inventory check |
| **ItemInHand** | `Item` | Target held item check |
| **LineOfSight** | — | Line of sight required |
| **MovementState** | `State` | Target movement state |
| **NPCGroup** | `IncludeGroups[]`, `ExcludeGroups[]` | NPC group membership |
| **SpotsMe** | `Range` | Target facing NPC |
| **StandingOnBlock** | `BlockType` | Target standing on block |
| **Stat** | `Stat`, `Min`, `Max` | Target stat range |
| **ViewSector** | `Angle` | Target within view cone |
| **And** | `Filters[]` | All filters must pass |
| **Or** | `Filters[]` | Any filter must pass |
| **Not** | `Filter` | Invert filter result |

### Instruction Structure

Instructions combine sensors, motions, and actions into NPC behavior:

```json
{
  "Sensor": { "Type": "State", "State": "Idle" },
  "BodyMotion": { "Type": "Wander", "RelativeSpeed": 0.5 },
  "HeadMotion": { "Type": "Observe" },
  "Actions": [{ "Type": "State", "State": "Combat" }],
  "Instructions": [],
  "Continue": true,
  "ActionsBlocking": false
}
```

### State Transitions

Define actions when transitioning between states:

```json
{
  "States": [
    { "From": ["Idle"], "To": ["Combat"] }
  ],
  "Actions": [
    { "Type": "PlayAnimation", "Slot": "Status", "Animation": "Alert" },
    { "Type": "Timeout", "Delay": [0.5, 0.5] }
  ]
}
```

- Empty `From` array = "from any state"
- Empty `To` array = "to any state"

---

## Inventory System

### Container Types

| Container | Description |
|---|---|
| **Hotbar** | Quick-access slots (3-8 slots) |
| **Storage** | General storage slots |
| **Armor** | Equipment slots |
| **Backpack** | Extended storage |
| **Utility** | Utility item slots |

### ItemStack Structure

| Field | Type | Description |
|---|---|---|
| `id` | string | Asset ID (e.g., `"Sword_Iron"`) |
| `quantity` | int | Stack count |
| `durability` | float | Current durability |
| `maxDurability` | float | Maximum durability |
| `metadata` | BsonDocument | Custom metadata |

### Container Operations

| Method | Description |
|---|---|
| `addItemStack(ItemStack)` | Add item to first available slot |
| `addItemStackToSlot(slot, ItemStack)` | Add item to specific slot |
| `removeItemStack(ItemStack)` | Remove item from container |
| `removeItemStackFromSlot(slot)` | Remove item from specific slot |
| `setItemStackForSlot(slot, ItemStack)` | Set specific slot contents |

### Combined Accessors

| Method | Containers Included |
|---|---|
| `CombinedEverything` | All containers |
| `CombinedArmorHotbarStorage` | Armor + Hotbar + Storage |

### Item Properties

| Method | Return | Description |
|---|---|---|
| `getId()` | string | Asset identifier |
| `getMaxStack()` | int | Maximum stack size |
| `hasBlockType()` | boolean | Is a placeable block |
| `isConsumable()` | boolean | Can be consumed |

---

## Block System

### BlockType Properties

| Field | Type | Description |
|---|---|---|
| `id` | string | Block identifier (e.g., `"Soil_Grass"`) |
| `material` | Material | Solid, Fluid, etc. |
| `drawType` | DrawType | Cube, Model, etc. |
| `particleColor` | RGBA | Block particle color |
| `tintUp` | Color | Top-face tint color |
| `gatheringInfo` | GatheringInfo | Breaking info (type, drop item) |
| `textures` | TextureSet | Face textures |

### Block Access

| Method | On | Description |
|---|---|---|
| `getBlockType(localX, y, localZ)` | WorldChunk | Get block at local position |
| `getFluidId(localX, y, localZ)` | WorldChunk | Get fluid at position |
| `getHeight(localX, localZ)` | WorldChunk | Get height at XZ position |

### Chunk Structure

| Type | Size | Description |
|---|---|---|
| **WorldChunk** | 16×16 in XZ | Full chunk column |
| **BlockSection** | 32×32×16 | Section within chunk |
| **ChunkSection** | *(metadata)* | Section metadata (Y position, column ref) |

### ChunkUtil

| Method | Description |
|---|---|
| `chunkCoordinate(blockCoord)` | Convert block coordinate to chunk coordinate |
| `localCoordinate(blockCoord)` | Convert block coordinate to local-in-chunk coordinate |
| `indexChunk(chunkX, chunkZ)` | Get chunk index from coordinates |
| `indexChunkFromBlock(blockX, blockZ)` | Get chunk index from block coordinates |

---

## World System

### Universe (Top Level)

| Method | Description |
|---|---|
| `Universe.get()` | Get the universe singleton |
| `getWorld(id)` | Get world by identifier |
| `getPlayers()` | Get all connected PlayerRef instances |

### World

| Method | Description |
|---|---|
| `getChunkAsync(chunkKey)` | Load chunk asynchronously → `CompletableFuture<WorldChunk>` |
| `execute(Runnable)` | Execute code on world thread |
| `getEntityStore()` | Get the world's entity store |

### World Generation Layers

| Layer | Description |
|---|---|
| **Zones** | Large-scale world regions defining structure |
| **Biomes** | Terrain characteristics within zones |
| **Caves** | Underground structures within zones |

### Zone System

| Class | Key Fields |
|---|---|
| **Zone** | `id`, `name`, `discoveryConfig`, `caveGenerator`, `biomeGenerator` |
| **ZoneDiscoveryConfig** | `notification`, `displayName`, `sound`, `icon`, `duration` |

### Custom World Generation Interface

```java
public interface IWorldGen {
    CompletableFuture<GeneratedChunk> generate(int seed, long index, int x, int z, LongPredicate stillNeeded);
    ISpawnProvider getDefaultSpawnProvider(int seed);
    Transform[] getSpawnPoints(int seed);
}
```

---

## Asset System

Assets are queried dynamically at runtime via asset maps. The REST API exposes these through generic listing endpoints.

### Asset Registries

| Registry | Access | Returns |
|---|---|---|
| **BlockType** | `BlockType.getAssetMap()` | All block type definitions |
| **Item** | `Item.getAssetMap()` | All item definitions |
| **ModelAsset** | `ModelAsset.getAssetMap()` | All 3D model assets |
| **SoundEvent** | `SoundEvent.getAssetMap()` | All sound events |

Each asset map provides:
- `getAssetMap()` → `Map<String, Asset>` (all assets keyed by ID)
- `getIndex(id)` → `int` (numeric index for asset)

### Prefab System

| Method | On | Description |
|---|---|---|
| `PrefabStore.get()` | — | Get prefab store singleton |
| `getServerPrefabsPath()` | PrefabStore | Server prefab directory |
| `getAssetPrefabsPath()` | PrefabStore | Asset pack prefab directory |
| `getWorldGenPrefabsPath()` | PrefabStore | Worldgen prefab directory |
| `getPrefab(path)` | PrefabStore | Load prefab by path |
| `getServerPrefab(name)` | PrefabStore | Load server prefab by name |
| `getAssetPrefabFromAnyPack(name)` | PrefabStore | Search all asset packs |

### NPC Plugin

| Method | On | Description |
|---|---|---|
| `NPCPlugin.get()` | — | Get NPC plugin singleton |
| `getRoleTemplateNames(boolean)` | NPCPlugin | List available NPC role template names |
| `spawnNPC(store, type, null, position, rotation)` | NPCPlugin | Spawn NPC in world |

### BlockSelection (Prefab Placement)

| Method | Description |
|---|---|
| `setPosition(Vector3d)` | Set placement position |
| `placeNoReturn()` | Place prefab at position |

---

## Sound System

### SoundEvent

Accessed via `SoundEvent.getAssetMap()` — returns all sound events keyed by string ID.

### SoundCategory

| Category | Description |
|---|---|
| `SFX` | Sound effects |
| `Ambient` | Ambient/environment sounds |
| `Music` | Music tracks |
| `UI` | User interface sounds |

### Sound Playback

| Method | Parameters | Description |
|---|---|---|
| `SoundUtil.playSoundEvent3d()` | `index`, `category`, `x`, `y`, `z`, `store` | Play 3D positional sound |

---

## Interaction System

The interaction system defines how entities interact with the world and each other.

### Interaction Types

| Type | Description |
|---|---|
| Primary | Primary action (left click) |
| Secondary | Secondary action (right click) |
| Ability1-3 | Ability slots |
| Use | Use interaction |
| Pick | Pick/select |
| Pickup | Pick up item |
| CollisionEnter/Leave/Collision | Collision events |
| EntityStatEffect | Stat effect application |
| Death | Death interaction |
| ProjectileSpawn/Hit/Miss/Bounce | Projectile events |
| Dodge | Dodge action |

### Interaction Fields

| Field | Type | Description |
|---|---|---|
| `ViewDistance` | double (default 96.0) | Max interaction view distance |
| `RunTime` | float | Interaction duration |
| `Effects` | InteractionEffects | Visual/audio effects |
| `Rules` | InteractionRules | Blocking/interruption rules |
| `Camera` | CameraSettings | Camera behavior |
| `Next` | Interaction | Follow-up interaction |
| `Failed` | Interaction | Failure interaction |

### InteractionEffects

| Field | Type |
|---|---|
| `Particles` | ModelParticle[] |
| `WorldSoundEventId` | SoundEvent |
| `LocalSoundEventId` | SoundEvent |
| `ItemPlayerAnimationsId` | string |
| `ItemAnimationId` | string |
| `CameraEffect` | CameraEffect |
| `StartDelay` | float |

### Damage Calculator

```json
{
  "Type": "Absolute",
  "BaseDamage": { "Physical": 10 },
  "RandomPercentageModifier": 0.1
}
```

---

## Event System

### Player Events (IEvent)

| Event | Description |
|---|---|
| `PlayerReadyEvent` | Player fully loaded and ready |
| `PlayerConnectEvent` | Player connected to server |
| `PlayerDisconnectEvent` | Player disconnected |
| `PlayerChatEvent` | Player sent chat message |
| `PlayerMouseButtonEvent` | Player mouse input |
| `PlayerMouseMotionEvent` | Player mouse movement |

### World Events

| Event | Description |
|---|---|
| `AddWorldEvent` | World added to universe |
| `RemoveWorldEvent` | World removed |
| `StartWorldEvent` | World started |
| `AddPlayerToWorldEvent` | Player added to world |
| `DrainPlayerFromWorldEvent` | Player removed from world |

### Entity Events (EcsEvent)

| Event | Cancellable | Description |
|---|---|---|
| `BreakBlockEvent` | Yes | Block being broken |
| `PlaceBlockEvent` | Yes | Block being placed |
| `DamageBlockEvent` | Yes | Block taking damage |
| `Damage` | Yes | Entity taking damage |
| `DropItemEvent` | Yes | Item being dropped |
| `InteractivelyPickupItemEvent` | Yes | Item being picked up |
| `UseBlockEvent` | Yes | Block being used (Pre/Post) |
| `CraftRecipeEvent` | Yes | Item being crafted (Pre/Post) |
| `ChangeGameModeEvent` | Yes | Game mode change |
| `PrefabPasteEvent` | Yes | Prefab being placed |
| `SwitchActiveSlotEvent` | Yes | Hotbar slot switch |
| `DiscoverZoneEvent` | Yes | Zone discovered |
| `DiscoverInstanceEvent` | Yes | Instance discovered |
| `MoonPhaseChangeEvent` | Yes | Moon phase change |

### Server Lifecycle Events

| Event | Description |
|---|---|
| `BootEvent` | Server starting |
| `ShutdownEvent` | Server shutting down |
| `AllWorldsLoadedEvent` | All worlds loaded |
| `AllNPCsLoadedEvent` | All NPCs loaded |
| `LoadAssetEvent` | Asset loaded |
| `LoadedNPCEvent` | NPC loaded |

### Chunk Events

| Event | Description |
|---|---|
| `ChunkEvent` | Generic chunk event |
| `ChunkPreLoadProcessEvent` | Chunk about to load |
| `ChunkSaveEvent` | Chunk saving |
| `ChunkUnloadEvent` | Chunk unloading |

### Event Registration

```java
EventManager.registerGlobal(PlayerReadyEvent.class, event -> {
    // handle event
});
```

---

## Command System

### AbstractCommand

Base class for plugin commands.

| Method | Description |
|---|---|
| `register(String name, builder)` | Register command with argument builder |
| `execute(CommandContext)` | Command execution logic |

### CommandContext

| Method | Description |
|---|---|
| `getSource()` | Get command sender |
| `getArgument(name, type)` | Get typed argument value |

### Argument Types

| Category | Types |
|---|---|
| **Primitives** | Boolean, Integer, String, Float, Double, UUID |
| **Player** | Player_UUID, Player_Ref, Game_Profile_Lookup_Async |
| **Coordinates** | Relative_Double_Coord, Relative_Int_Coord, Relative_Position, Relative_Block_Position, Relative_Chunk_Position |
| **Vectors** | Vector2I, Vector3I, Rotation |
| **Ranges** | Int_Range, Relative_Int_Range |
| **Assets** | Model_Asset, Item_Asset, Block_Type_Asset, Sound_Event_Asset, Weather_Asset, Interaction_Asset, Effect_Asset, Environment_Asset, Particle_System |
| **Game** | Entity_ID, Game_Mode, Block_Type_Key, Block_ID, Sound_Category, Tick_Rate, Color |
| **Blocks** | Weighted_Block_Type, Block_Pattern, Block_Mask, Individual_Block_Mask |

---

## World Generation System

The worldgen system is fully data-driven with composable builder types.

### Density Providers (3D Value Fields)

| Type | Parameters | Description |
|---|---|---|
| **Constant** | `Value` | Constant decimal value |
| **SimplexNoise2D** | `Lacunarity`, `Persistence`, `Scale`, `Octaves`, `Seed` | 2D simplex noise (XZ plane) |
| **SimplexNoise3D** | `Lacunarity`, `Persistence`, `ScaleXZ`, `ScaleY`, `Octaves`, `Seed` | 3D simplex noise |
| **PositionsCellNoise** | `Positions`, `ReturnType`, `DistanceFunction`, `MaxDistance` | Cell noise from positions |
| **Distance** | `Curve` | Distance from origin mapped via curve |

### Props (Placeable Content)

| Type | Parameters | Description |
|---|---|---|
| **Cuboid** | `Bounds`, `Material` | Place material cuboid |
| **Manual** | `Blocks[]` | Place specific blocks |
| **Locator** | `Prop`, `Pattern`, `Scanner`, `PlacementCap` | Find valid positions |
| **Orienter** | `Prop`, `Rotations`, `Pattern`, `Scanner`, `SelectionMode` | Orient placed content |
| **Prefab** | `WeightedPrefabPaths` | Place weighted prefabs |
| **Union** | `Props[]` | Place all props at position |
| **Offset** | `Offset`, `Prop` | Offset placement |
| **Weighted** | `Entries[]`, `Seed` | Weighted random selection |
| **PondFiller** | `Bounds`, `BarrierBlockSet`, `FillMaterial` | Fill depressions |
| **Density** | `Bounds`, `Density`, `Material` | Generate from density field |
| **Mask** | `Prop`, `Mask` | Apply block mask |
| **Queue** | `Props[]` | First valid prop wins |
| **DensitySelector** | `Delimiters`, `Density` | Select by density value |
| **RandomRotator** | `Prop`, `Rotations`, `Seed` | Random rotation |
| **StaticRotator** | `Prop`, `Rotation` | Fixed rotation |

### Patterns (Block Validation)

| Type | Parameters | Description |
|---|---|---|
| **BlockType** | `Material` | Check specific block |
| **BlockSet** | `BlockSet` | Check block set membership |
| **Floor** | `Origin`, `Floor` | Floor below position |
| **Ceiling** | `Origin`, `Ceiling` | Ceiling above position |
| **Wall** | `Origin`, `Wall`, `Directions` | Wall next to position |
| **Surface** | `Surface`, `Medium`, `Facings` | Surface transition |
| **Gap** | `GapSize`, `AnchorSize`, `Angles` | Gap between anchors |
| **Cuboid** | `Min`, `Max`, `SubPattern` | Cuboid region |
| **And/Or/Not** | `Patterns[]` / `Pattern` | Logical operators |

### Scanners (Position Search)

| Type | Parameters | Description |
|---|---|---|
| **Origin** | — | Only origin position |
| **Linear** | `Range`, `Axis` | Linear block-by-block scan |
| **Random** | `Range`, `Axis`, `Seed` | Random order scan |
| **Radial** | `Bounds` | Outward from anchor |
| **Queue** | `Scanners[]` | Sequential scanners |

### Material Providers

| Type | Parameters | Description |
|---|---|---|
| **Constant** | `Material` | Single material |
| **Solidity** | `Solid`, `Empty` | Split by solidity |
| **Weighted** | `Seed`, `SkipChance`, `WeightedMaterials` | Random material |
| **FieldFunction** | `FieldFunction`, `Delimiters` | Density-based selection |
| **SpaceAndDepth** | `LayerContext`, `MaxExpectedDepth`, `Layers` | Layered materials |
| **Queue** | `Queue[]` | First matching provider |
| **Striped** | `Stripes[]`, `Material` | Horizontal stripes |

### Curves (Value Mapping)

| Type | Parameters | Description |
|---|---|---|
| **Manual** | `Points[]` | User-plotted curve |
| **DistanceExponential** | `Exponent`, `Range` | Exponential falloff |
| **DistanceS** | `ExponentA/B`, `Range`, `Transition` | S-shaped curve |
| **Ceiling/Floor** | `Value`, `Curve` | Clamp output |
| **SmoothCeiling/Floor** | `Value`, `Range`, `Curve` | Smooth clamp |
| **SmoothClamp** | `WallA`, `WallB`, `Range`, `Curve` | Smooth range limit |
| **Clamp** | `WallA`, `WallB`, `Curve` | Hard range limit |
| **Inverter** | `Curve` | Negate output |
| **Max/Min** | `Curves[]` | Max/min of curves |
| **Multiplier** | `Curves[]` | Multiply curves |
| **Sum** | `Curves[]` | Add curves |
| **Not** | `Curve` | Logical NOT (0↔1) |

---

## Custom UI System

The Hytale engine provides a server-driven custom UI framework. UI definitions are JSON-based and sent from server to client.

### UI Element Types (40+)

| Element | Description |
|---|---|
| ActionButton | Button with alignment options |
| AssetImage | Image from asset reference |
| Button | Standard clickable button |
| Checkbox | Toggle checkbox |
| CheckboxContainer | Container for checkbox groups |
| CircularProgressBar | Circular progress indicator |
| CodeEditor | Code editing field |
| ColorOptionGrid | Grid of color options |
| ColorPicker | Color selection widget |
| ColorPickerDropdownBox | Color picker in dropdown |
| CompactTextField | Compact text input |
| DropdownBox | Dropdown selection |
| DropdownEntry | Entry in dropdown |
| DynamicPane | Dynamic content pane |
| DynamicPaneContainer | Container for dynamic panes |
| FloatSlider | Floating-point slider |
| Group | Layout container |
| HotkeyLabel | Hotkey display label |
| ItemGrid | Grid of item slots |
| ItemIcon | Item icon display |
| ItemPreviewComponent | 3D item preview |
| ItemSlot | Single item slot |
| ItemSlotButton | Clickable item slot |
| Label | Text label |
| LabeledCheckbox | Checkbox with label |
| MenuItem | Menu item entry |
| MultilineTextField | Multi-line text input |
| NumberField | Numeric input |
| Panel | Container panel |
| ProgressBar | Linear progress bar |
| ReorderableList | Drag-to-reorder list |
| SceneBlur | Background blur effect |
| Slider | Integer slider |
| Sprite | Sprite/image display |
| TabButton | Tab navigation button |
| TabNavigation | Tab navigation container |
| TextButton | Text-styled button |
| TextField | Text input field |
| TimerLabel | Countdown/timer display |
| ToggleButton | Toggle button |

### UI Enums

| Enum | Values |
|---|---|
| ActionButtonAlignment | Left, Center, Right |
| CodeEditorLanguage | JSON, JavaScript, etc. |
| ColorFormat | RGB, HSV, Hex |
| DropdownBoxAlign | Left, Right |
| LabelAlignment | Left, Center, Right |
| LayoutMode | Horizontal, Vertical |
| ProgressBarDirection | LeftToRight, RightToLeft, BottomToTop, TopToBottom |
| ResizeType | None, Horizontal, Vertical, Both |
| TimerDirection | Up, Down |
| TooltipAlignment | Top, Bottom, Left, Right |

### UI Property Types

Common styling types: Anchor, ButtonStyle, ButtonSounds, CheckboxStyle, DropdownBoxStyle, InputFieldStyle, ItemGridStyle, LabelStyle, PatchStyle, PopupStyle, ScrollbarStyle, SliderStyle, SoundStyle, SpriteFrame, TabStyle, TextButtonStyle, ToggleButtonStyle, TooltipStyle — each with corresponding state variants (Normal, Hover, Pressed, Disabled).
