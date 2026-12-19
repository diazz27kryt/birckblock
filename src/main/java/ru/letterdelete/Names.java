package ru.letterdelete;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/** Maps game objects to the first letter of their Russian name (names_ru.tsv). */
public final class Names {
    private static final Map<String, Character> BLOCKS = new HashMap<>();
    private static final Map<String, Character> ITEMS = new HashMap<>();
    private static final Map<String, Character> ENTITIES = new HashMap<>();
    private static final Map<Character, Integer> COUNTS = new HashMap<>();

    private Names() {
    }

    public static void load() {
        try (InputStream in = Names.class.getResourceAsStream("/letterdelete/names_ru.tsv")) {
            if (in == null) {
                LetterDelete.LOGGER.error("names_ru.tsv not found");
                return;
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split("\t");
                if (parts.length < 3 || parts[2].isEmpty()) {
                    continue;
                }
                char letter = normalize(parts[2].charAt(0));
                Map<String, Character> target = switch (parts[0]) {
                    case "block" -> BLOCKS;
                    case "item" -> ITEMS;
                    case "entity" -> ENTITIES;
                    default -> null;
                };
                if (target == null) {
                    continue;
                }
                target.put(parts[1], letter);
                COUNTS.merge(letter, 1, Integer::sum);
            }
        } catch (Exception e) {
            LetterDelete.LOGGER.error("Failed to load names", e);
        }
    }

    private static char normalize(char c) {
        c = Character.toUpperCase(c);
        return c == '\u0401' ? '\u0415' : c; // Ё -> Е
    }

    /** Letters that have at least one thing starting with them. */
    public static Map<Character, Integer> counts() {
        return COUNTS;
    }

    /** Returns the letter or 0 when the name is unknown. */
    public static char letter(Block block) {
        String id = BuiltInRegistries.BLOCK.getKey(block).getPath();
        return BLOCKS.getOrDefault(id, (char) 0);
    }

    public static char letter(Item item) {
        String id = BuiltInRegistries.ITEM.getKey(item).getPath();
        Character c = ITEMS.get(id);
        if (c == null) {
            c = BLOCKS.get(id); // block items are named like their block
        }
        return c == null ? 0 : c;
    }

    public static char letter(Entity entity) {
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
        return ENTITIES.getOrDefault(id, (char) 0);
    }
}
