package ru.diazz27kryt.winvisualsai;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Настройки мода, хранятся в config/winvisualsai.json. */
public final class AiConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public static final String DEFAULT_URL = "https://text.pollinations.ai/openai";
    public static final String DEFAULT_MODEL = "openai-fast";
    public static final String DEFAULT_PROMPT =
            "Тебя зовут WinVisuals AI. Ты — помощник по Minecraft Java Edition 1.21.11, который отвечает игроку прямо в игровом чате. "
                    + "Отвечай на языке игрока, коротко (до 5 коротких предложений), без Markdown и без списков с символами # и *. "
                    + "Давай точные рецепты, механики, команды и советы по выживанию. "
                    + "Если не уверен в ответе — честно скажи об этом.";

    /** Адрес OpenAI-совместимого эндпоинта /chat/completions. */
    public String url = DEFAULT_URL;
    public String model = DEFAULT_MODEL;
    /** Ключ API. Для Pollinations без ключа можно оставить пустым. */
    public String apiKey = "";
    public String systemPrompt = DEFAULT_PROMPT;
    /** Сколько последних пар «вопрос-ответ» помнит ИИ. */
    public int maxHistory = 8;
    public int maxTokens = 500;
    /** Передавать ИИ координаты, биом, здоровье и предмет в руке. */
    public boolean sendWorldContext = true;

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("winvisualsai.json");
    }

    public static AiConfig load() {
        Path file = path();
        if (Files.exists(file)) {
            try {
                AiConfig loaded = GSON.fromJson(Files.readString(file), AiConfig.class);
                if (loaded != null) {
                    loaded.fixNulls();
                    return loaded;
                }
            } catch (Exception e) {
                WinVisualsAi.LOGGER.warn("Не удалось прочитать winvisualsai.json, использую настройки по умолчанию", e);
            }
        }
        AiConfig fresh = new AiConfig();
        fresh.save();
        return fresh;
    }

    private void fixNulls() {
        if (url == null || url.isBlank()) url = DEFAULT_URL;
        if (model == null || model.isBlank()) model = DEFAULT_MODEL;
        if (apiKey == null) apiKey = "";
        if (systemPrompt == null || systemPrompt.isBlank()) systemPrompt = DEFAULT_PROMPT;
        if (maxHistory < 0) maxHistory = 0;
        if (maxTokens < 50) maxTokens = 500;
    }

    public void save() {
        try {
            Files.writeString(path(), GSON.toJson(this));
        } catch (IOException e) {
            WinVisualsAi.LOGGER.warn("Не удалось сохранить winvisualsai.json", e);
        }
    }
}
