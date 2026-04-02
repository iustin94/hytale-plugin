package dev.hytalemodding.api;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.UUID;

/**
 * Shared utility for looking up entities and players by UUID.
 * Must be called from the world thread (inside world.execute()) for entity lookups.
 */
public final class EntityLookup {

    private EntityLookup() {}

    /**
     * Find an entity by UUID in a world's entity store.
     * Must be called from the world thread.
     */
    public static Ref<EntityStore> findEntityByUuid(World world, String uuidStr) {
        if (world == null || uuidStr == null || uuidStr.isEmpty()) return null;
        try {
            UUID uuid = UUID.fromString(uuidStr);
            Store<EntityStore> store = world.getEntityStore().getStore();
            return store.getEntityByUuid(uuid);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Find a connected player by UUID string.
     * Thread-safe — can be called from any thread.
     */
    public static PlayerRef findPlayerByUuid(String uuidStr) {
        if (uuidStr == null || uuidStr.isEmpty()) return null;
        try {
            UUID uuid = UUID.fromString(uuidStr);
            for (PlayerRef player : Universe.get().getPlayers()) {
                if (player.isValid() && uuid.equals(player.getUuid())) {
                    return player;
                }
            }
        } catch (IllegalArgumentException ignored) {}
        return null;
    }

    /**
     * Get a world by ID, with "default" as fallback.
     */
    public static World getWorld(String worldId) {
        return Universe.get().getWorld(worldId != null ? worldId : "default");
    }
}
