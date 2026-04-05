package dev.hytalemodding.api.services;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Interface for plugins that manage quest giver NPC assignments.
 *
 * <p>A quest giver provider maps NPC role names to objective IDs.
 * NPC management plugins (e.g., HyCitizens) query this during role
 * generation to inject quest interaction behavior.</p>
 *
 * <p>Registered via {@link dev.hytalemodding.api.ServiceRegistry}.</p>
 */
public interface QuestGiverProvider {

    /**
     * Returns the objective ID that should be started when a player
     * interacts with an NPC of the given role, or null if this role
     * is not a quest giver.
     */
    @Nullable
    String getQuestGiverObjectiveId(@Nonnull String npcRoleName);

    /**
     * Returns true if the given NPC role is assigned as a quest giver.
     */
    default boolean isQuestGiver(@Nonnull String npcRoleName) {
        return getQuestGiverObjectiveId(npcRoleName) != null;
    }
}
