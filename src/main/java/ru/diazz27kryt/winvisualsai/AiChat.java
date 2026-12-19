package ru.diazz27kryt.winvisualsai;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Вывод сообщений мода в локальный чат (на сервер ничего не уходит). */
public final class AiChat {
    private AiChat() {
    }

    private static void add(Component component) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.gui.getChat().addMessage(component));
    }

    private static MutableComponent prefix() {
        return Component.literal("[ИИ] ").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
    }

    public static void you(String question) {
        add(Component.literal("[Ты → ИИ] ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(question).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)));
    }

    public static void info(String text) {
        add(prefix().append(Component.literal(text).withStyle(ChatFormatting.DARK_GRAY)));
    }

    public static void error(String text) {
        add(prefix().append(Component.literal(text).withStyle(ChatFormatting.RED)));
    }

    public static void answer(String text) {
        boolean first = true;
        for (String line : text.split("\n")) {
            if (line.isBlank()) continue;
            Component body = Component.literal(line.trim()).withStyle(ChatFormatting.WHITE);
            add(first ? prefix().append(body) : Component.literal("   ").append(body));
            first = false;
        }
    }

    public static void plain(String text, ChatFormatting color) {
        add(Component.literal(text).withStyle(color));
    }
}
