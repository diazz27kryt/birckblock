package ru.diazz27kryt.winvisualsai;

import java.util.ArrayList;
import java.util.List;

/** Общий журнал диалога: его показывает GUI, пишут и команды в чате, и само окно. Только главный поток. */
public final class Conversation {
    public enum Role {USER, AI, ERROR}

    public record Message(Role role, String text) {
    }

    private static final List<Message> MESSAGES = new ArrayList<>();
    private static int version = 0;

    private Conversation() {
    }

    public static List<Message> messages() {
        return MESSAGES;
    }

    /** Растёт при каждом изменении — GUI по нему понимает, что надо пересчитать раскладку. */
    public static int version() {
        return version;
    }

    public static void add(Role role, String text) {
        MESSAGES.add(new Message(role, text));
        while (MESSAGES.size() > 100) {
            MESSAGES.remove(0);
        }
        version++;
    }

    public static void clear() {
        MESSAGES.clear();
        version++;
    }
}
