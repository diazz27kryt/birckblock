package com.letterchaos;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class LetterTable {
   private static final Map<Block, Character> BY_BLOCK = new IdentityHashMap<>();
   private static final Map<BlockState, Character> BY_STATE = new IdentityHashMap<>();
   private static final Set<Character> LETTERS = new TreeSet<>();
   private static boolean ready;

   private LetterTable() {
   }

   public static boolean isReady() {
      return ready;
   }

   public static void load() {
      BY_BLOCK.clear();
      BY_STATE.clear();
      LETTERS.clear();
      ready = false;

      JsonObject names;
      try {
         label73: {
            try (InputStream in = LetterTable.class.getResourceAsStream("/data/letterchaos/ru_letters.json")) {
               if (in != null) {
                  names = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                  break label73;
               }

               LetterChaos.LOG.error("ru_letters.json не найден внутри мода");
            }

            return;
         }
      } catch (Exception e) {
         LetterChaos.LOG.error("Не удалось прочитать ru_letters.json", e);
         return;
      }

      int missing = 0;

      for (Block block : BuiltInRegistries.BLOCK) {
         Identifier id = BuiltInRegistries.BLOCK.getKey(block);
         String key = "block." + id.getNamespace() + "." + id.getPath().replace('/', '.');
         if (names.has(key)) {
            char ch = names.get(key).getAsString().charAt(0);
            BY_BLOCK.put(block, ch);
            if (!block.defaultBlockState().isAir()) {
               LETTERS.add(ch);
            }
         } else {
            missing++;
         }
      }

      ready = !LETTERS.isEmpty();
      LetterChaos.LOG.info("Таблица букв: {} букв, блоков без русского названия: {}", LETTERS.size(), missing);
   }

   public static char letterOf(BlockState s) {
      Character c = BY_STATE.get(s);
      if (c == null) {
         c = BY_BLOCK.getOrDefault(s.getBlock(), '\u0000');
         BY_STATE.put(s, c);
      }

      return c;
   }

   public static Set<Character> allLetters() {
      return LETTERS;
   }
}
