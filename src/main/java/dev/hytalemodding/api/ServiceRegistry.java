package dev.hytalemodding.api;

import com.hypixel.hytale.logger.HytaleLogger;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cross-plugin service registry using dependency inversion.
 *
 * <p>Plugins register service implementations against interfaces defined in this
 * core module. Other plugins query the registry to discover capabilities without
 * depending on each other directly.</p>
 *
 * <p>Thread-safe. Plugins may register/query from any thread.</p>
 *
 * <h3>Example</h3>
 * <pre>
 * // In hytale-adventure (provider):
 * ServiceRegistry.register(QuestGiverProvider.class, myImpl);
 *
 * // In hytale-citizens (consumer):
 * QuestGiverProvider qgp = ServiceRegistry.get(QuestGiverProvider.class);
 * if (qgp != null) {
 *     String objectiveId = qgp.getQuestGiverObjectiveId(roleName);
 * }
 * </pre>
 */
public final class ServiceRegistry {

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static final Map<Class<?>, Object> services = new ConcurrentHashMap<>();

    private ServiceRegistry() {}

    /**
     * Register a service implementation for the given interface.
     * Overwrites any previous registration for the same interface.
     */
    public static <T> void register(@Nonnull Class<T> serviceInterface, @Nonnull T implementation) {
        services.put(serviceInterface, implementation);
        LOGGER.atInfo().log("[ServiceRegistry] Registered: %s -> %s",
                serviceInterface.getSimpleName(), implementation.getClass().getSimpleName());
    }

    /**
     * Unregister a service by interface.
     */
    public static void unregister(@Nonnull Class<?> serviceInterface) {
        Object removed = services.remove(serviceInterface);
        if (removed != null) {
            LOGGER.atInfo().log("[ServiceRegistry] Unregistered: %s", serviceInterface.getSimpleName());
        }
    }

    /**
     * Look up a service implementation. Returns null if no plugin has registered one.
     */
    @Nullable
    @SuppressWarnings("unchecked")
    public static <T> T get(@Nonnull Class<T> serviceInterface) {
        return (T) services.get(serviceInterface);
    }

    /**
     * Check if a service is available without retrieving it.
     */
    public static boolean has(@Nonnull Class<?> serviceInterface) {
        return services.containsKey(serviceInterface);
    }
}
