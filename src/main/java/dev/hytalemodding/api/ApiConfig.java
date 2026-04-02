package dev.hytalemodding.api;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;

public class ApiConfig {

    public static final BuilderCodec<ApiConfig> CODEC = BuilderCodec.builder(ApiConfig.class, ApiConfig::new)
            .append(new KeyedCodec<Integer>("Port", Codec.INTEGER),
                    (config, value) -> config.port = value,
                    (config) -> config.port).add()
            .append(new KeyedCodec<Integer>("ThreadPoolSize", Codec.INTEGER),
                    (config, value) -> config.threadPoolSize = value,
                    (config) -> config.threadPoolSize).add()
            .build();

    private int port = 8080;
    private int threadPoolSize = 8;

    public ApiConfig() {}

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public int getThreadPoolSize() {
        return threadPoolSize;
    }

    public void setThreadPoolSize(int threadPoolSize) {
        this.threadPoolSize = threadPoolSize;
    }
}
