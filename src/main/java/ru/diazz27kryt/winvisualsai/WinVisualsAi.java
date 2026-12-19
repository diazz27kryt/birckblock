package ru.diazz27kryt.winvisualsai;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Consumer;

public final class WinVisualsAi implements ClientModInitializer {
    public static final String MOD_ID = "winvisualsai";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    /** Сообщения, начинающиеся с этого символа, уходят ИИ, а не на сервер. */
    private static final String CHAT_PREFIX = "!";

    public static AiConfig config;

    private static KeyMapping openKey;
    /** Окно нельзя открывать прямо из команды (чат закроется следом), поэтому откроем в конце тика. */
    private static boolean openRequested;

    @Override
    public void onInitializeClient() {
        config = AiConfig.load();

        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "main"));
        openKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.winvisualsai.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openKey.consumeClick()) {
                if (client.screen == null) {
                    openRequested = true;
                }
            }
            if (openRequested) {
                openRequested = false;
                if (client.player != null && !(client.screen instanceof AiChatScreen)) {
                    client.setScreen(new AiChatScreen());
                }
            }
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(buildCommand("wv"));
            dispatcher.register(buildCommand("ai"));
        });

        // "!как сделать кровать" в чате -> вопрос ИИ, на сервер не отправляется.
        ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
            if (message.startsWith(CHAT_PREFIX) && message.length() > CHAT_PREFIX.length()
                    && !message.startsWith("!!")) {
                AiClient.ask(message.substring(CHAT_PREFIX.length()), true);
                return false;
            }
            return true;
        });

        LOGGER.info("WinVisuals AI загружен. Клавиша K — окно, /wv <вопрос> — вопрос в чате.");
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> buildCommand(String name) {
        return ClientCommandManager.literal(name)
                .executes(ctx -> {
                    openRequested = true;
                    return 1;
                })
                .then(ClientCommandManager.literal("gui").executes(ctx -> {
                    openRequested = true;
                    return 1;
                }))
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
                            AiClient.ask(StringArgumentType.getString(ctx, "question"), true);
                            return 1;
                        }));
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> setter(String name, Consumer<String> apply) {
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
        AiChat.info("WinVisuals AI — бесплатный ИИ-помощник");
        AiChat.plain("  K  или  /wv — открыть окно ИИ-чата", ChatFormatting.WHITE);
        AiChat.plain("  /wv <вопрос>  или  !вопрос в чате — спросить ИИ прямо в чате", ChatFormatting.WHITE);
        AiChat.plain("  /wv clear — забыть прошлые вопросы", ChatFormatting.WHITE);
        AiChat.plain("  /wv status — текущие настройки", ChatFormatting.WHITE);
        AiChat.plain("  /wv set url|model|key <значение> — сменить сервер, модель, ключ", ChatFormatting.WHITE);
        AiChat.plain("  /wv set context on|off — передавать ИИ координаты, биом и т.д.", ChatFormatting.WHITE);
        AiChat.plain("  /wv set reset — вернуть бесплатные настройки по умолчанию", ChatFormatting.WHITE);
    }

    private static void status() {
        String key = config.apiKey.isBlank() ? "нет"
                : "…" + config.apiKey.substring(Math.max(0, config.apiKey.length() - 4));
        AiChat.info("настройки");
        AiChat.plain("  url: " + config.url, ChatFormatting.GRAY);
        AiChat.plain("  model: " + config.model, ChatFormatting.GRAY);
        AiChat.plain("  ключ: " + key, ChatFormatting.GRAY);
        AiChat.plain("  контекст мира: " + (config.sendWorldContext ? "вкл" : "выкл"), ChatFormatting.GRAY);
        AiChat.plain("  Если «доступ отказан» — получи бесплатный ключ на enter.pollinations.ai и введи:",
                ChatFormatting.DARK_GRAY);
        AiChat.plain("  /wv set url https://gen.pollinations.ai/v1/chat/completions", ChatFormatting.DARK_GRAY);
        AiChat.plain("  /wv set key <твой ключ>", ChatFormatting.DARK_GRAY);
    }
}
