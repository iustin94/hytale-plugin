package dev.hytalemodding.api;

import com.hypixel.hytale.logger.HytaleLogger;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Static registry where plugins register their {@link DashboardSchemaProvider}
 * implementations. The {@link dev.hytalemodding.api.handlers.PluginsHandler}
 * queries this registry to serve schema and entity data via REST.
 *
 * <p>Thread-safe. Plugins may register/unregister from any thread.</p>
 */
public final class DashboardRegistry {

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static final Map<String, DashboardSchemaProvider> providers = new ConcurrentHashMap<>();

    private DashboardRegistry() {}

    /**
     * Register a schema provider. Overwrites any existing provider with the same plugin ID.
     */
    public static void register(@Nonnull DashboardSchemaProvider provider) {
        providers.put(provider.getPluginId(), provider);
        LOGGER.atInfo().log("[Dashboard] Registered schema provider: %s (%s)",
                provider.getPluginName(), provider.getPluginId());
    }

    /**
     * Unregister a provider by plugin ID.
     */
    public static void unregister(@Nonnull String pluginId) {
        DashboardSchemaProvider removed = providers.remove(pluginId);
        if (removed != null) {
            LOGGER.atInfo().log("[Dashboard] Unregistered schema provider: %s", pluginId);
        }
    }

    /**
     * Look up a provider by plugin ID.
     */
    @Nullable
    public static DashboardSchemaProvider get(@Nonnull String pluginId) {
        return providers.get(pluginId);
    }

    /**
     * Returns all registered providers.
     */
    @Nonnull
    public static Collection<DashboardSchemaProvider> getAll() {
        return Collections.unmodifiableCollection(providers.values());
    }
}
