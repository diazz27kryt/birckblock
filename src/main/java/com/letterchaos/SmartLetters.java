package com.letterchaos;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

public final class SmartLetters {
   private static final int NEAR_R = 8;
   private static final int NEAR_UP = 3;
   private static final int NEAR_DOWN = 10;
   private static final int FAR_R = 24;
   private static final int FAR_UP = 8;
   private static final int FAR_DOWN = 24;
   private static boolean warned;

   private SmartLetters() {
   }

   public static void filter(MinecraftServer var0, Map<Character, Double> var1, Set<Character> var2) {
      TreeMap var3 = new TreeMap(var1);
      Set var4 = null;

      try {
         var4 = eligible(var0);
      } catch (Throwable var6) {
         LetterChaos.LOG.warn("LetterChaos: не удалось проверить буквы по месту игрока, беру обычный выбор", var6);
      }

      if (var4 != null && !var4.isEmpty()) {
         var1.keySet().retainAll(var4);
         LetterChaos.LOG.info("LetterChaos: подходящие буквы для раунда: " + new TreeSet(var1.keySet()));
      } else {
         var1.keySet().removeAll(var2);
         LetterChaos.LOG.info("LetterChaos: подходящих букв по месту не нашлось, беру буквы из окружающих блоков");
      }

      if (var1.isEmpty()) {
         var1.putAll(var3);
      }
   }

   private static Set<Character> eligible(MinecraftServer var0) {
      ArrayList var1 = new ArrayList();

      for (ServerLevel var3 : var0.getAllLevels()) {
         for (ServerPlayer var5 : var3.players()) {
            if (!var5.isSpectator()) {
               Set var6 = forPlayer(var0, var3, var5);
               if (!var6.isEmpty()) {
                  var1.add(var6);
               }
            }
         }
      }

      if (var1.isEmpty()) {
         return null;
      }

      HashSet var7 = new HashSet((Collection)var1.get(0));

      for (Set var10 : (java.util.List<Set>)var1) {
         var7.retainAll(var10);
      }

      if (!var7.isEmpty()) {
         return var7;
      }

      HashSet var9 = new HashSet();

      for (Set var12 : (java.util.List<Set>)var1) {
         var9.addAll(var12);
      }

      return var9;
   }

   private static Set<Character> forPlayer(MinecraftServer var0, ServerLevel var1, ServerPlayer var2) {
      SmartLetters.Scan var3 = scan(var1, var2);
      HashSet var4 = new HashSet<>(var3.near);

      try {
         var4.addAll(craftable(var0, var2, var3));
      } catch (Throwable var6) {
         warnOnce("крафт", var6);
      }

      if (var4.isEmpty()) {
         var4.addAll(var3.far);
      }

      return var4;
   }

   private static SmartLetters.Scan scan(ServerLevel var0, ServerPlayer var1) {
      SmartLetters.Scan var2 = new SmartLetters.Scan();
      int var3 = var1.getBlockX();
      int var4 = var1.getBlockY();
      int var5 = var1.getBlockZ();
      MutableBlockPos var6 = new MutableBlockPos(0, 0, 0);

      for (int var7 = var3 - 24 >> 4; var7 <= var3 + 24 >> 4; var7++) {
         for (int var8 = var5 - 24 >> 4; var8 <= var5 + 24 >> 4; var8++) {
            LevelChunk var9 = var0.getChunkSource().getChunkNow(var7, var8);
            if (var9 != null) {
               int var10 = Math.max(var3 - 24, var7 << 4);
               int var11 = Math.min(var3 + 24, (var7 << 4) + 15);
               int var12 = Math.max(var5 - 24, var8 << 4);
               int var13 = Math.min(var5 + 24, (var8 << 4) + 15);

               for (int var14 = var10; var14 <= var11; var14++) {
                  for (int var15 = var12; var15 <= var13; var15++) {
                     boolean var16 = Math.abs(var14 - var3) <= 8 && Math.abs(var15 - var5) <= 8;

                     for (int var17 = var4 - 24; var17 <= var4 + 8; var17++) {
                        var6.set(var14, var17, var15);
                        BlockState var18 = var9.getBlockState(var6);
                        if (!var18.isAir()) {
                           char var19 = LetterTable.letterOf(var18);
                           if (var19 != 0) {
                              Character var20 = var19;
                              Set var21 = var2.items.get(var20);
                              if (var21 == null) {
                                 var21 = new HashSet();
                                 var2.items.put(var20, var21);
                              }

                              Item var22 = var18.getBlock().asItem();
                              if (var22 != null && !var21.contains(var22) && !new ItemStack(var22).isEmpty()) {
                                 var21.add(var22);
                              }

                              if (!var18.getCollisionShape(var9, var6).isEmpty()) {
                                 var2.far.add(var20);
                                 int var23 = var17 - var4;
                                 if (var16 && var23 >= -10 && var23 <= 3) {
                                    var2.near.add(var20);
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      return var2;
   }

   private static Set<Character> craftable(MinecraftServer var0, ServerPlayer var1, SmartLetters.Scan var2) {
      HashSet var3 = new HashSet();
      SmartLetters.Recipes var4 = SmartLetters.Recipes.get(var0);
      if (var4 == null) {
         return var3;
      }

      HashSet var5 = new HashSet();
      Inventory var6 = var1.getInventory();
      int var7 = var6.getContainerSize();

      for (int var8 = 0; var8 < var7; var8++) {
         ItemStack var9 = var6.getItem(var8);
         if (var9 != null && !var9.isEmpty()) {
            var5.add(var9.getItem());
         }
      }

      for (Entry var17 : var4.targets.entrySet()) {
         Character var10 = (Character)var17.getKey();
         HashSet var11 = new HashSet(var5);
         Set var12 = var2.items.get(var10);
         if (var12 != null) {
            var11.addAll(var12);
         }

         if (!var11.isEmpty()) {
            HashSet var13 = new HashSet(var11);

            for (SmartLetters.Rec var15 : var4.all) {
               if (!var13.contains(var15.result) && var4.can(var15, var11)) {
                  var13.add(var15.result);
               }
            }

            for (SmartLetters.Rec var19 : (List<SmartLetters.Rec>)var17.getValue()) {
               if (var4.can(var19, var13)) {
                  var3.add(var10);
                  break;
               }
            }
         }
      }

      return var3;
   }

   private static void warnOnce(String var0, Throwable var1) {
      if (!warned) {
         warned = true;
         LetterChaos.LOG.warn("LetterChaos: проверка (" + var0 + ") не сработала, использую только блоки вокруг", var1);
      }
   }

   private static final class Rec {
      Item result;
      final List<Object> ingredients = new ArrayList<>();
   }

   private static final class Recipes {
      private static Object cacheManager;
      private static int cacheSize = -1;
      private static SmartLetters.Recipes cache;
      private static boolean failed;
      final List<SmartLetters.Rec> all = new ArrayList<>();
      final Map<Character, List<SmartLetters.Rec>> targets = new HashMap<>();
      private final Map<Object, Map<Item, Boolean>> memo = new IdentityHashMap<>();
      private final Map<Item, ItemStack> stacks = new HashMap<>();
      private final Map<Class<?>, Method> testMethods = new HashMap<>();

      static synchronized SmartLetters.Recipes get(MinecraftServer var0) {
         try {
            Object var1 = var0.getClass().getMethod("getRecipeManager").invoke(var0);
            Collection var2 = findHolders(var1);
            if (var2 == null) {
               if (!failed) {
                  failed = true;
                  LetterChaos.LOG.warn("LetterChaos: не нашёл список рецептов, проверка крафта отключена");
               }

               return null;
            } else {
               if (cache != null && cacheManager == var1 && cacheSize == var2.size()) {
                  return cache;
               }

               SmartLetters.Recipes var3 = new SmartLetters.Recipes();
               var3.build(var2);
               cache = var3;
               cacheManager = var1;
               cacheSize = var2.size();
               LetterChaos.LOG
                  .info("LetterChaos: рецептов верстака " + var3.all.size() + ", из них дают блоки, на которые можно встать: " + var3.countTargets());
               return var3;
            }
         } catch (Throwable var4) {
            if (!failed) {
               failed = true;
               LetterChaos.LOG.warn("LetterChaos: проверка крафта отключена", var4);
            }

            return null;
         }
      }

      int countTargets() {
         int var1 = 0;

         for (List var3 : this.targets.values()) {
            var1 += var3.size();
         }

         return var1;
      }

      private static Collection<?> findHolders(Object var0) {
         for (String var4 : new String[]{"getRecipes", "getAllRecipes", "recipes"}) {
            try {
               if (var0.getClass().getMethod(var4).invoke(var0) instanceof Collection var6 && !var6.isEmpty()) {
                  return var6;
               }
            } catch (Throwable var8) {
            }
         }

         for (Method var12 : var0.getClass().getMethods()) {
            if (var12.getParameterCount() == 0 && Collection.class.isAssignableFrom(var12.getReturnType())) {
               try {
                  if (var12.invoke(var0) instanceof Collection var14
                     && !var14.isEmpty()
                     && var14.iterator().next().getClass().getSimpleName().equals("RecipeHolder")) {
                     return var14;
                  }
               } catch (Throwable var7) {
               }
            }
         }

         return null;
      }

      private void build(Collection<?> var1) {
         for (Object var3 : var1) {
            try {
               Object var4 = var3;

               try {
                  var4 = var3.getClass().getMethod("value").invoke(var3);
               } catch (NoSuchMethodException var8) {
               }

               if (var4 != null && isCrafting(var4.getClass())) {
                  Item var5 = findResult(var4);
                  if (var5 != null) {
                     SmartLetters.Rec var6 = new SmartLetters.Rec();
                     var6.result = var5;
                     collect(var4, 0, var6.ingredients, new IdentityHashMap<>());
                     if (!var6.ingredients.isEmpty()) {
                        this.all.add(var6);
                        Character var7 = blockLetterIfStandable(var5);
                        if (var7 != null) {
                           this.targets.computeIfAbsent(var7, var0 -> new ArrayList<>()).add(var6);
                        }
                     }
                  }
               }
            } catch (Throwable var9) {
            }
         }
      }

      private static boolean isCrafting(Class<?> var0) {
         while (var0 != null) {
            String var1 = var0.getSimpleName();
            if (var1.equals("ShapedRecipe") || var1.equals("ShapelessRecipe")) {
               return true;
            }

            var0 = var0.getSuperclass();
         }

         return false;
      }

      private static Character blockLetterIfStandable(Item var0) {
         try {
            Block var1 = Block.byItem(var0);
            if (var1 != null && var1.asItem() == var0) {
               BlockState var2 = var1.defaultBlockState();
               char var3 = LetterTable.letterOf(var2);
               if (var3 == 0) {
                  return null;
               } else {
                  return var2.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() ? null : var3;
               }
            } else {
               return null;
            }
         } catch (Throwable var4) {
            return null;
         }
      }

      private static Item findResult(Object var0) throws Exception {
         for (Class var1 = var0.getClass(); var1 != null && var1 != Object.class; var1 = var1.getSuperclass()) {
            for (Field var5 : var1.getDeclaredFields()) {
               if (!Modifier.isStatic(var5.getModifiers())) {
                  var5.setAccessible(true);
                  Item var6 = itemOf(var5.get(var0));
                  if (var6 != null) {
                     return var6;
                  }
               }
            }
         }

         return null;
      }

      private static Item itemOf(Object var0) {
         if (var0 == null) {
            return null;
         } else if (var0 instanceof ItemStack var4) {
            return var4.isEmpty() ? null : var4.getItem();
         } else if (var0.getClass().getSimpleName().equals("ItemStackTemplate")) {
            Object var1 = call(var0, "item");
            if (var1 instanceof Item var5) {
               return var5;
            } else {
               return call(var1, "value") instanceof Item var3 ? var3 : null;
            }
         } else {
            return null;
         }
      }

      private static Object call(Object var0, String var1) {
         if (var0 == null) {
            return null;
         }

         try {
            Method var2 = var0.getClass().getMethod(var1);
            var2.setAccessible(true);
            return var2.invoke(var0);
         } catch (Throwable var3) {
            return null;
         }
      }

      private static void collect(Object var0, int var1, List<Object> var2, Map<Object, Boolean> var3) throws Exception {
         if (var0 != null && var1 <= 6) {
            if (var0 instanceof Optional var11) {
               if (var11.isPresent()) {
                  collect(var11.get(), var1, var2, var3);
               }
            } else if (var0 instanceof Iterable) {
               for (Object var15 : (Iterable)var0) {
                  collect(var15, var1 + 1, var2, var3);
               }
            } else {
               Class var4 = var0.getClass();
               if (var4.isArray()) {
                  if (!var4.getComponentType().isPrimitive()) {
                     for (Object var17 : (Object[])var0) {
                        collect(var17, var1 + 1, var2, var3);
                     }
                  }
               } else if (var4.getSimpleName().equals("Ingredient")) {
                  if (var3.put(var0, Boolean.TRUE) == null) {
                     var2.add(var0);
                  }
               } else if (!var4.isEnum() && var4.getName().startsWith("net.minecraft.world.item.crafting.")) {
                  if (var3.put(var0, Boolean.TRUE) == null) {
                     for (Class var5 = var4; var5 != null && var5 != Object.class; var5 = var5.getSuperclass()) {
                        for (Field var9 : var5.getDeclaredFields()) {
                           if (!Modifier.isStatic(var9.getModifiers())) {
                              var9.setAccessible(true);
                              collect(var9.get(var0), var1 + 1, var2, var3);
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      boolean can(SmartLetters.Rec var1, Set<Item> var2) {
         for (Object var4 : var1.ingredients) {
            boolean var5 = false;

            for (Item var7 : var2) {
               if (this.accepts(var4, var7)) {
                  var5 = true;
                  break;
               }
            }

            if (!var5) {
               return false;
            }
         }

         return true;
      }

      private boolean accepts(Object var1, Item var2) {
         Map var3 = this.memo.get(var1);
         if (var3 == null) {
            var3 = new HashMap();
            this.memo.put(var1, var3);
         }

         Boolean var4 = (Boolean)var3.get(var2);
         if (var4 != null) {
            return var4;
         }

         boolean var5 = false;

         try {
            ItemStack var6 = this.stacks.get(var2);
            if (var6 == null) {
               var6 = new ItemStack(var2);
               this.stacks.put(var2, var6);
            }

            Method var7 = this.testMethods.get(var1.getClass());
            if (var7 == null) {
               var7 = var1.getClass().getMethod("test", ItemStack.class);
               var7.setAccessible(true);
               this.testMethods.put(var1.getClass(), var7);
            }

            var5 = Boolean.TRUE.equals(var7.invoke(var1, var6));
         } catch (Throwable var8) {
            var5 = false;
         }

         var3.put(var2, var5);
         return var5;
      }
   }

   private static final class Scan {
      final Set<Character> near = new HashSet<>();
      final Set<Character> far = new HashSet<>();
      final Map<Character, Set<Item>> items = new HashMap<>();
   }
}
