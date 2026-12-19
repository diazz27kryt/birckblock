package ru.diazz27kryt.aihelper;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicBoolean;

/** Отправляет вопросы в OpenAI-совместимый API и возвращает ответ в чат. */
public final class AiClient {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static final AtomicBoolean BUSY = new AtomicBoolean(false);
    /** Пары: [0] = вопрос игрока, [1] = ответ ИИ. */
    private static final List<String[]> HISTORY = new ArrayList<>();

    private AiClient() {
    }

    public static void clearHistory() {
        synchronized (HISTORY) {
            HISTORY.clear();
        }
    }

    public static void ask(String question) {
        question = question.trim();
        if (question.isEmpty()) {
            AiChat.error("Напиши вопрос: /ai как сделать кровать?");
            return;
        }
        if (!BUSY.compareAndSet(false, true)) {
            AiChat.error("Подожди, предыдущий ответ ещё готовится…");
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        AiConfig cfg = AiHelper.config;
        AiChat.you(question);
        AiChat.info("думаю…");

        final String q = question;
        try {
            JsonArray messages = new JsonArray();
            messages.add(message("system", buildSystemPrompt(mc, cfg)));
            synchronized (HISTORY) {
                for (String[] pair : HISTORY) {
                    messages.add(message("user", pair[0]));
                    messages.add(message("assistant", pair[1]));
                }
            }
            messages.add(message("user", q));

            JsonObject body = new JsonObject();
            body.addProperty("model", cfg.model);
            body.add("messages", messages);
            body.addProperty("max_tokens", cfg.maxTokens);
            body.addProperty("temperature", 0.6);

            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(cfg.url.trim()))
                    .timeout(Duration.ofSeconds(60))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
            if (!cfg.apiKey.isBlank()) {
                request.header("Authorization", "Bearer " + cfg.apiKey.trim());
            }

            HTTP.sendAsync(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .whenComplete((response, error) -> mc.execute(() -> {
                        BUSY.set(false);
                        if (error != null) {
                            Throwable cause = error instanceof CompletionException && error.getCause() != null
                                    ? error.getCause() : error;
                            AiHelper.LOGGER.warn("Ошибка запроса к ИИ", cause);
                            AiChat.error("Не удалось связаться с ИИ: " + describe(cause));
                            return;
                        }
                        handleResponse(q, response.statusCode(), response.body());
                    }));
        } catch (Exception e) {
            BUSY.set(false);
            AiHelper.LOGGER.warn("Ошибка подготовки запроса к ИИ", e);
            AiChat.error("Неверные настройки (проверь /ai status): " + describe(e));
        }
    }

    private static void handleResponse(String question, int status, String body) {
        if (status == 429) {
            AiChat.error("Слишком много запросов. Подожди 10–15 секунд и спроси снова.");
            return;
        }
        if (status == 401 || status == 402 || status == 403) {
            AiChat.error("Сервер ИИ отказал в доступе (код " + status + "). Нужен бесплатный ключ: "
                    + "см. /ai status и README.");
            return;
        }
        if (status < 200 || status >= 300) {
            AiChat.error("Сервер ИИ ответил ошибкой " + status + ": " + shorten(body, 160));
            return;
        }

        String answer = extractAnswer(body);
        if (answer == null || answer.isBlank()) {
            AiChat.error("ИИ вернул пустой ответ. Попробуй ещё раз.");
            return;
        }
        answer = cleanup(answer);

        AiConfig cfg = AiHelper.config;
        synchronized (HISTORY) {
            HISTORY.add(new String[]{question, answer});
            while (HISTORY.size() > cfg.maxHistory) {
                HISTORY.remove(0);
            }
        }
        AiChat.answer(answer);
    }

    private static String extractAnswer(String body) {
        if (body == null) return null;
        String trimmed = body.trim();
        if (!trimmed.startsWith("{")) {
            // Некоторые бесплатные шлюзы возвращают просто текст.
            return trimmed;
        }
        try {
            JsonObject root = JsonParser.parseString(trimmed).getAsJsonObject();
            JsonArray choices = root.getAsJsonArray("choices");
            if (choices != null && !choices.isEmpty()) {
                JsonObject msg = choices.get(0).getAsJsonObject().getAsJsonObject("message");
                if (msg != null) {
                    JsonElement content = msg.get("content");
                    if (content != null && !content.isJsonNull()) {
                        return content.getAsString();
                    }
                }
            }
            JsonElement err = root.get("error");
            if (err != null && !err.isJsonNull()) {
                return "Ошибка сервера ИИ: " + shorten(err.toString(), 160);
            }
        } catch (Exception e) {
            AiHelper.LOGGER.warn("Не удалось разобрать ответ ИИ: {}", shorten(trimmed, 300), e);
        }
        return null;
    }

    /** Убирает Markdown и «размышления» моделей, которые плохо выглядят в чате. */
    static String cleanup(String text) {
        String s = text.replaceAll("(?s)<think>.*?</think>", "")
                .replace("\r", "")
                .replace("**", "")
                .replace("__", "")
                .replace("`", "")
                .replaceAll("(?m)^\\s{0,3}#{1,6}\\s*", "")
                .replaceAll("(?m)^\\s*[-*]\\s+", "• ")
                .replaceAll("\n{3,}", "\n\n");
        return s.trim();
    }

    private static String buildSystemPrompt(Minecraft mc, AiConfig cfg) {
        StringBuilder sb = new StringBuilder(cfg.systemPrompt);
        LocalPlayer player = mc.player;
        if (cfg.sendWorldContext && player != null && mc.level != null) {
            try {
                BlockPos pos = player.blockPosition();
                String dimension = keyName(mc.level.dimension().toString());
                String biome = mc.level.getBiome(pos).unwrapKey()
                        .map(key -> keyName(key.toString())).orElse("неизвестно");
                String held = player.getMainHandItem().isEmpty()
                        ? "пусто" : player.getMainHandItem().getHoverName().getString();
                sb.append("\n\nТекущее состояние игрока (используй, если это важно для ответа): ")
                        .append("координаты ").append(pos.getX()).append(' ').append(pos.getY()).append(' ')
                        .append(pos.getZ()).append(", измерение ").append(dimension)
                        .append(", биом ").append(biome)
                        .append(", здоровье ").append(Math.round(player.getHealth()))
                        .append("/").append(Math.round(player.getMaxHealth()))
                        .append(", голод ").append(player.getFoodData().getFoodLevel()).append("/20")
                        .append(", в руке: ").append(held).append('.');
            } catch (Exception e) {
                AiHelper.LOGGER.debug("Не удалось собрать контекст мира", e);
            }
        }
        return sb.toString();
    }

    /** "ResourceKey[minecraft:dimension / minecraft:overworld]" -> "minecraft:overworld". */
    private static String keyName(String raw) {
        int slash = raw.lastIndexOf(" / ");
        String name = slash >= 0 ? raw.substring(slash + 3) : raw;
        return name.replace("]", "").trim();
    }

    private static JsonObject message(String role, String content) {
        JsonObject o = new JsonObject();
        o.addProperty("role", role);
        o.addProperty("content", content);
        return o;
    }

    private static String describe(Throwable t) {
        String msg = t.getMessage();
        return t.getClass().getSimpleName() + (msg == null || msg.isBlank() ? "" : ": " + shorten(msg, 120));
    }

    private static String shorten(String s, int max) {
        if (s == null) return "";
        String one = s.replace('\n', ' ').trim();
        return one.length() <= max ? one : one.substring(0, max) + "…";
    }
}
