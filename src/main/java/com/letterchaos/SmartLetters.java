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
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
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

      static synchronized SmartLetters.Recipes get(MinecraftServer server) {
         try {
            RecipeManager manager = server.getRecipeManager();
            Collection<RecipeHolder<?>> holders = manager.getRecipes();
            if (holders == null || holders.isEmpty()) {
               if (!failed) {
                  failed = true;
                  LetterChaos.LOG.warn("LetterChaos: не нашёл список рецептов, проверка крафта отключена");
               }

               return null;
            }

            if (cache != null && cacheManager == manager && cacheSize == holders.size()) {
               return cache;
            }

            SmartLetters.Recipes recipes = new SmartLetters.Recipes();
            recipes.build(holders, server);
            cache = recipes;
            cacheManager = manager;
            cacheSize = holders.size();
            LetterChaos.LOG
               .info("LetterChaos: рецептов верстака " + recipes.all.size() + ", из них дают блоки, на которые можно встать: " + recipes.countTargets());
            return recipes;
         } catch (Throwable t) {
            if (!failed) {
               failed = true;
               LetterChaos.LOG.warn("LetterChaos: проверка крафта отключена", t);
            }

            return null;
         }
      }

      int countTargets() {
         int n = 0;

         for (List<SmartLetters.Rec> list : this.targets.values()) {
            n += list.size();
         }

         return n;
      }

      private void build(Collection<RecipeHolder<?>> holders, MinecraftServer server) {
         CraftingInput empty = CraftingInput.of(1, 1, List.of(ItemStack.EMPTY));

         for (RecipeHolder<?> holder : holders) {
            try {
               Recipe<?> recipe = holder.value();
               if (recipe instanceof ShapedRecipe || recipe instanceof ShapelessRecipe) {
                  ItemStack out = ((CraftingRecipe)recipe).assemble(empty, server.registryAccess());
                  if (out != null && !out.isEmpty()) {
                     SmartLetters.Rec rec = new SmartLetters.Rec();
                     rec.result = out.getItem();
                     Map<Object, Boolean> seen = new IdentityHashMap<>();

                     for (Ingredient ing : recipe.placementInfo().ingredients()) {
                        if (seen.put(ing, Boolean.TRUE) == null) {
                           rec.ingredients.add(ing);
                        }
                     }

                     if (!rec.ingredients.isEmpty()) {
                        this.all.add(rec);
                        Character letter = blockLetterIfStandable(rec.result);
                        if (letter != null) {
                           this.targets.computeIfAbsent(letter, k -> new ArrayList<>()).add(rec);
                        }
                     }
                  }
               }
            } catch (Throwable t) {
            }
         }
      }

      private static Character blockLetterIfStandable(Item item) {
         try {
            Block block = Block.byItem(item);
            if (block != null && block.asItem() == item) {
               BlockState state = block.defaultBlockState();
               char c = LetterTable.letterOf(state);
               if (c == 0) {
                  return null;
               } else {
                  return state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() ? null : c;
               }
            } else {
               return null;
            }
         } catch (Throwable t) {
            return null;
         }
      }

      boolean can(SmartLetters.Rec rec, Set<Item> have) {
         for (Object ing : rec.ingredients) {
            boolean ok = false;

            for (Item item : have) {
               if (this.accepts(ing, item)) {
                  ok = true;
                  break;
               }
            }

            if (!ok) {
               return false;
            }
         }

         return true;
      }

      private boolean accepts(Object ing, Item item) {
         Map<Item, Boolean> byItem = this.memo.computeIfAbsent(ing, k -> new HashMap<>());
         Boolean cached = byItem.get(item);
         if (cached != null) {
            return cached;
         }

         boolean result = false;

         try {
            ItemStack stack = this.stacks.computeIfAbsent(item, ItemStack::new);
            result = ((Ingredient)ing).test(stack);
         } catch (Throwable t) {
            result = false;
         }

         byItem.put(item, result);
         return result;
      }
   }

   private static final class Scan {
      final Set<Character> near = new HashSet<>();
      final Set<Character> far = new HashSet<>();
      final Map<Character, Set<Item>> items = new HashMap<>();
   }
}
