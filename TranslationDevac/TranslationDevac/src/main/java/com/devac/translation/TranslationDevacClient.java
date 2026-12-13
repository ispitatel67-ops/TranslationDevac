package com.devac.translation;

import com.devac.translation.config.ModConfig;
import com.devac.translation.voice.TranslationManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TranslationDevacClient implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("TranslationDevac");

    @Override
    public void onInitializeClient() {
        ModConfig.load();
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> TranslationManager.INSTANCE.reset());
    }
}
