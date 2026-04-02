package dev.hytalemodding;

import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent;
import com.hypixel.hytale.server.core.util.Config;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import dev.hytalemodding.api.ApiConfig;
import dev.hytalemodding.api.HttpApiServer;
import dev.hytalemodding.api.handlers.AssetsHandler;
import dev.hytalemodding.api.handlers.CommandHandler;
import dev.hytalemodding.api.handlers.EntitiesHandler;
import dev.hytalemodding.api.handlers.PlaceHandler;
import dev.hytalemodding.api.handlers.PlayersHandler;
import dev.hytalemodding.api.handlers.ServerHandler;
import dev.hytalemodding.api.handlers.SoundHandler;
import dev.hytalemodding.api.handlers.WorldsHandler;
import dev.hytalemodding.commands.ExampleCommand;
import dev.hytalemodding.events.ExampleEvent;

import javax.annotation.Nonnull;

public class ExamplePlugin extends JavaPlugin {

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static ExamplePlugin instance;

    private final Config<ApiConfig> apiConfig = this.withConfig("HttpApi", ApiConfig.CODEC);
    private HttpApiServer apiServer;

    public static ExamplePlugin get() {
        return instance;
    }

    public ExamplePlugin(@Nonnull JavaPluginInit init) {
        super(init);
        instance = this;
    }

    @Override
    protected void setup() {
        apiConfig.save();
        this.getCommandRegistry().registerCommand(new ExampleCommand("example", "An example command"));
        this.getEventRegistry().registerGlobal(PlayerReadyEvent.class, ExampleEvent::onPlayerReady);
    }

    @Override
    protected void start() {
        try {
            int port = apiConfig.get().getPort();
            int threadPoolSize = apiConfig.get().getThreadPoolSize();
            this.apiServer = new HttpApiServer(port, threadPoolSize);
            this.apiServer.registerHandler("/api/assets", new AssetsHandler());
            this.apiServer.registerHandler("/api/worlds", new WorldsHandler());
            this.apiServer.registerHandler("/api/sound", new SoundHandler());
            this.apiServer.registerHandler("/api/place", new PlaceHandler());
            this.apiServer.registerHandler("/api/players", new PlayersHandler());
            this.apiServer.registerHandler("/api/entities", new EntitiesHandler());
            this.apiServer.registerHandler("/api/server", new ServerHandler(this));
            this.apiServer.registerHandler("/api/commands", new CommandHandler(this));
            this.apiServer.start();
        } catch (Exception e) {
            LOGGER.atSevere().withCause(e).log("Failed to start HTTP API server");
        }
    }

    public HttpApiServer getApiServer() {
        return apiServer;
    }
}
