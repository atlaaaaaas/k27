package dev.k27;

import dev.k27.config.K27Config;
import net.fabricmc.api.ClientModInitializer;

public class K27Mod implements ClientModInitializer {
    public static K27Config config;

    @Override
    public void onInitializeClient() {
        config = K27Config.load();
    }
}
