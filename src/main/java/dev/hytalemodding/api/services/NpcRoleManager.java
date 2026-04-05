package dev.hytalemodding.api.services;

import javax.annotation.Nonnull;

/**
 * Interface for plugins that manage NPC role generation and spawning.
 *
 * <p>Allows other plugins to request NPC role regeneration and respawning
 * without directly depending on the NPC management plugin.</p>
 *
 * <p>Registered via {@link dev.hytalemodding.api.ServiceRegistry}.</p>
 */
public interface NpcRoleManager {

    /**
     * Regenerate the role file for the given NPC role name and respawn
     * any NPCs using that role so they pick up the changes.
     */
    void regenerateAndRespawn(@Nonnull String npcRoleName, @Nonnull String worldId);
}
