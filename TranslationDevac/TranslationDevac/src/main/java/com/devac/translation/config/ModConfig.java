package com.devac.translation.config;

import com.devac.translation.TranslationDevacClient;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class ModConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("translationdevac.json");
    private static ModConfig instance = new ModConfig();

    public volatile String apiKey = "";
    public volatile String model = "gemini-4-live-translate";
    /** Пустая строка = язык самого Minecraft */
    public volatile String voiceFrom = "";
    public volatile String voiceTo = "";
    public volatile String listenFrom = "";
    public volatile String listenTo = "";

    public static ModConfig get() {
        return instance;
    }

    public String resolvedApiKey() {
        if (apiKey != null && !apiKey.isBlank()) return apiKey.trim();
        String env = System.getenv("GEMINI_API_KEY");
        return env == null ? "" : env.trim();
    }

    public static void load() {
        try {
            if (Files.exists(PATH)) {
                ModConfig loaded = GSON.fromJson(Files.readString(PATH, StandardCharsets.UTF_8), ModConfig.class);
                if (loaded != null) instance = loaded;
            } else {
                instance.save();
            }
        } catch (IOException | RuntimeException e) {
            TranslationDevacClient.LOG.error("Не удалось прочитать конфиг", e);
        }
    }

    public void save() {
        try {
            Files.writeString(PATH, GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (IOException e) {
            TranslationDevacClient.LOG.error("Не удалось сохранить конфиг", e);
        }
    }
}
