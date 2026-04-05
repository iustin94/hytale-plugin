package dev.hytalemodding.api;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

/**
 * Interface for Hytale plugins to expose their configurable entities
 * to the admin dashboard. Implementing plugins register themselves via
 * {@link DashboardRegistry#register(DashboardSchemaProvider)} in their
 * {@code start()} method.
 *
 * <p>The dashboard client fetches the schema once and dynamically generates
 * a UI form from it, then reads/writes entity values through the same provider.</p>
 */
public interface DashboardSchemaProvider {

    /** Unique plugin identifier used in API paths (e.g., "hycitizens"). */
    @Nonnull
    String getPluginId();

    /** Human-readable plugin name (e.g., "HyCitizens"). */
    @Nonnull
    String getPluginName();

    /** Plugin version string (e.g., "1.6.1"). */
    @Nonnull
    String getVersion();

    /** Singular noun for the managed entity type (e.g., "citizen", "shop"). */
    @Nonnull
    String getEntityType();

    /** Plural display label for the entity list (e.g., "Citizens", "Shops"). */
    @Nonnull
    String getEntityLabel();

    /**
     * Returns the field schema describing all configurable parameters.
     * The returned map is serialized directly to JSON with this structure:
     * <pre>{
     *   "pluginId": "...",
     *   "pluginName": "...",
     *   "version": "...",
     *   "entityType": "...",
     *   "entityLabel": "...",
     *   "groups": [
     *     {
     *       "id": "identity",
     *       "label": "Identity",
     *       "order": 0,
     *       "fields": [
     *         { "id": "name", "label": "Name", "type": "string" },
     *         { "id": "scale", "label": "Scale", "type": "float", "min": 0.1, "max": 10.0 }
     *       ]
     *     }
     *   ]
     * }</pre>
     *
     * Supported field types: string, int, float, bool, enum, vector3d, vector3f, stringList.
     * Optional field properties: min, max, enumValues, readOnly.
     */
    @Nonnull
    Map<String, Object> buildSchema();

    /**
     * Lists all entities managed by this plugin.
     * Each entry should contain at minimum: "id" and "label".
     * Additional summary fields (e.g., "group", "x", "y", "z") are optional.
     */
    @Nonnull
    List<Map<String, Object>> listEntities();

    /**
     * Returns the current values for a single entity.
     * The returned map should contain "entityId", "entityLabel", and a "values" map
     * keyed by the same dot-path field IDs defined in the schema.
     *
     * @param entityId the entity identifier
     * @return entity values, or an empty map if the entity was not found
     */
    @Nonnull
    Map<String, Object> getEntityValues(@Nonnull String entityId);

    /**
     * Applies a partial update to an entity's fields.
     * Keys in the values map are dot-path field IDs; values are strings
     * that the provider parses according to the field's schema type.
     *
     * @param entityId the entity identifier
     * @param values   map of field ID to new value (as string)
     * @return list of error messages; empty list means success
     */
    @Nonnull
    List<String> updateEntity(@Nonnull String entityId, @Nonnull Map<String, String> values);

    /**
     * Executes a named action, optionally on a specific entity.
     * Actions are declared in the schema's "actions" array. Each action
     * has an ID, and the client sends the action's form parameters.
     *
     * @param actionId   the action identifier (e.g., "create", "delete")
     * @param entityId   the target entity ID, or null for entity-less actions
     * @param parameters map of parameter field IDs to string values
     * @return result map containing "success" (boolean), and optionally
     *         "entityId" (for create actions), "message", and "errors" (list)
     */
    @Nonnull
    default Map<String, Object> executeAction(@Nonnull String actionId,
                                               @Nullable String entityId,
                                               @Nonnull Map<String, String> parameters) {
        return Map.of("success", false, "errors", List.of("Actions not supported by this plugin"));
    }
}
