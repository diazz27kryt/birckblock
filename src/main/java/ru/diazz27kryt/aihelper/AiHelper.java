package ru.diazz27kryt.aihelper;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.ChatFormatting;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AiHelper implements ClientModInitializer {
    public static final String MOD_ID = "aihelper";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    /** Сообщения, начинающиеся с этого символа, уходят ИИ, а не на сервер. */
    private static final String CHAT_PREFIX = "!";

    public static AiConfig config;

    @Override
    public void onInitializeClient() {
        config = AiConfig.load();

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(buildCommand()));

        // "!как сделать кровать" в чате -> вопрос ИИ, на сервер не отправляется.
        ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
            if (message.startsWith(CHAT_PREFIX) && message.length() > CHAT_PREFIX.length()
                    && !message.startsWith("!!")) {
                AiClient.ask(message.substring(CHAT_PREFIX.length()));
                return false;
            }
            return true;
        });

        LOGGER.info("AI Helper загружен. Используй /ai <вопрос> или !вопрос в чате.");
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> buildCommand() {
        return ClientCommandManager.literal("ai")
                .executes(ctx -> {
                    help();
                    return 1;
                })
                .then(ClientCommandManager.literal("help").executes(ctx -> {
                    help();
                    return 1;
                }))
                .then(ClientCommandManager.literal("clear").executes(ctx -> {
                    AiClient.clearHistory();
                    AiChat.info("память диалога очищена.");
                    return 1;
                }))
                .then(ClientCommandManager.literal("status").executes(ctx -> {
                    status();
                    return 1;
                }))
                .then(ClientCommandManager.literal("set")
                        .then(setter("url", value -> config.url = value))
                        .then(setter("model", value -> config.model = value))
                        .then(setter("key", value -> config.apiKey = value))
                        .then(ClientCommandManager.literal("context")
                                .then(ClientCommandManager.literal("on").executes(ctx -> {
                                    config.sendWorldContext = true;
                                    config.save();
                                    AiChat.info("контекст мира включён (координаты, биом, здоровье, предмет в руке).");
                                    return 1;
                                }))
                                .then(ClientCommandManager.literal("off").executes(ctx -> {
                                    config.sendWorldContext = false;
                                    config.save();
                                    AiChat.info("контекст мира выключен.");
                                    return 1;
                                })))
                        .then(ClientCommandManager.literal("reset").executes(ctx -> {
                            config.url = AiConfig.DEFAULT_URL;
                            config.model = AiConfig.DEFAULT_MODEL;
                            config.apiKey = "";
                            config.save();
                            AiChat.info("настройки сброшены на бесплатный Pollinations без ключа.");
                            return 1;
                        })))
                .then(ClientCommandManager.argument("question", StringArgumentType.greedyString())
                        .executes(ctx -> {
                            AiClient.ask(StringArgumentType.getString(ctx, "question"));
                            return 1;
                        }));
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> setter(String name,
                                                                           java.util.function.Consumer<String> apply) {
        return ClientCommandManager.literal(name)
                .then(ClientCommandManager.argument("value", StringArgumentType.greedyString())
                        .executes(ctx -> {
                            apply.accept(StringArgumentType.getString(ctx, "value").trim());
                            config.save();
                            AiChat.info(name + " сохранён.");
                            return 1;
                        }));
    }

    private static void help() {
        AiChat.info("бесплатный ИИ-помощник по Minecraft");
        AiChat.plain("  /ai <вопрос>  или  !вопрос в чате — спросить ИИ", ChatFormatting.WHITE);
        AiChat.plain("  /ai clear — забыть прошлые вопросы", ChatFormatting.WHITE);
        AiChat.plain("  /ai status — текущие настройки", ChatFormatting.WHITE);
        AiChat.plain("  /ai set url|model|key <значение> — сменить сервер, модель, ключ", ChatFormatting.WHITE);
        AiChat.plain("  /ai set context on|off — передавать ИИ координаты, биом и т.д.", ChatFormatting.WHITE);
        AiChat.plain("  /ai set reset — вернуть бесплатные настройки по умолчанию", ChatFormatting.WHITE);
    }

    private static void status() {
        String key = config.apiKey.isBlank() ? "нет" : "…" + config.apiKey.substring(Math.max(0, config.apiKey.length() - 4));
        AiChat.info("настройки");
        AiChat.plain("  url: " + config.url, ChatFormatting.GRAY);
        AiChat.plain("  model: " + config.model, ChatFormatting.GRAY);
        AiChat.plain("  ключ: " + key, ChatFormatting.GRAY);
        AiChat.plain("  контекст мира: " + (config.sendWorldContext ? "вкл" : "выкл"), ChatFormatting.GRAY);
        AiChat.plain("  Если «доступ отказан» — получи бесплатный ключ на enter.pollinations.ai и введи:", ChatFormatting.DARK_GRAY);
        AiChat.plain("  /ai set url https://gen.pollinations.ai/v1/chat/completions", ChatFormatting.DARK_GRAY);
        AiChat.plain("  /ai set key <твой ключ>", ChatFormatting.DARK_GRAY);
    }
}
