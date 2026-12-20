package com.letterchaos;

import com.letterchaos.net.HudPayload;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AfterDeath;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.ServerStarted;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.ServerStopped;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.ServerStopping;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.ClickEvent.RunCommand;
import net.minecraft.network.chat.HoverEvent.ShowText;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LetterChaos implements ModInitializer {
   public static final String MOD_ID = "letterchaos";
   public static final Logger LOG = LoggerFactory.getLogger("letterchaos");
   public static ChaosConfig CONFIG;
   public static final ChaosManager MANAGER = new ChaosManager();
   private static Predicate<CommandSourceStack> OP;
   static final List<LetterChaos.Setting> SETTINGS = List.of(
      new LetterChaos.Setting("interval", "Интервал между раундами", 5, 3600, 5, " с", () -> CONFIG.intervalSeconds, v -> CONFIG.intervalSeconds = v),
      new LetterChaos.Setting("spin", "Время рулетки", 1, 30, 1, " с", () -> CONFIG.spinSeconds, v -> CONFIG.spinSeconds = v),
      new LetterChaos.Setting("countdown", "Время на реакцию", 1, 300, 5, " с", () -> CONFIG.countdownSeconds, v -> CONFIG.countdownSeconds = v),
      new LetterChaos.Setting("gone", "Блоки пропадают на", 1, 300, 5, " с", () -> CONFIG.goneSeconds, v -> CONFIG.goneSeconds = v),
      new LetterChaos.Setting("radius", "Радиус", 0, 16, 1, " чанков", () -> CONFIG.radiusChunks, v -> CONFIG.radiusChunks = v),
      new LetterChaos.Setting("chunks", "Чанков за тик", 1, 64, 1, "", () -> CONFIG.chunksPerTick, v -> CONFIG.chunksPerTick = v)
   );

   public void onInitialize() {
      CONFIG = ChaosConfig.load();
      PayloadTypeRegistry.clientboundPlay().register(HudPayload.TYPE, HudPayload.CODEC);
      ServerLifecycleEvents.SERVER_STARTED.register((ServerStarted)server -> LetterTable.load());
      ServerTickEvents.END_SERVER_TICK.register(MANAGER::tick);
      ServerLifecycleEvents.SERVER_STOPPING.register((ServerStopping)server -> MANAGER.restoreAllNow());
      ServerLifecycleEvents.SERVER_STOPPED.register((ServerStopped)server -> MANAGER.onServerStopped());
      ServerLivingEntityEvents.AFTER_DEATH.register((AfterDeath)(entity, source) -> {
         if (entity instanceof ServerPlayer) {
            MANAGER.onPlayerDeath();
         }
      });
      CommandRegistrationCallback.EVENT
         .register(
            (CommandRegistrationCallback)(dispatcher, registryAccess, environment) -> {
               OP = Commands.hasPermission(Commands.LEVEL_GAMEMASTERS);
               LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("letterchaos");
               root.executes(guard(ctx -> {
                  sendMenu((CommandSourceStack)ctx.getSource());
                  return 1;
               }));
               root.then(Commands.literal("menu").executes(guard(ctx -> {
                  sendMenu((CommandSourceStack)ctx.getSource());
                  return 1;
               })));
               root.then(Commands.literal("toggle").executes(guard(ctx -> {
                  CONFIG.enabled = !CONFIG.enabled;
                  CONFIG.save();
                  sendMenu((CommandSourceStack)ctx.getSource());
                  return 1;
               })));
               root.then(Commands.literal("start").executes(guard(ctx -> {
                  CONFIG.enabled = true;
                  CONFIG.save();
                  sendMenu((CommandSourceStack)ctx.getSource());
                  return 1;
               })));
               root.then(Commands.literal("stop").executes(guard(ctx -> {
                  CONFIG.enabled = false;
                  CONFIG.save();
                  sendMenu((CommandSourceStack)ctx.getSource());
                  return 1;
               })));
               root.then(Commands.literal("restore").executes(guard(ctx -> {
                  MANAGER.restoreAllNow();
                  sendMenu((CommandSourceStack)ctx.getSource());
                  return 1;
               })));
               root.then(
                  ((LiteralArgumentBuilder)Commands.literal("now").executes(guard(ctx -> doNow((CommandSourceStack)ctx.getSource(), null, null))))
                     .then(
                        Commands.literal("time")
                           .then(
                              (RequiredArgumentBuilder)Commands.argument("seconds", IntegerArgumentType.integer(1, 300))
                                 .executes(guard(ctx -> doNow((CommandSourceStack)ctx.getSource(), null, IntegerArgumentType.getInteger(ctx, "seconds"))))
                           )
                     )
               );
               LiteralArgumentBuilder<CommandSourceStack> set = Commands.literal("set");
               LiteralArgumentBuilder<CommandSourceStack> adjust = Commands.literal("adjust");

               for (LetterChaos.Setting st : SETTINGS) {
                  set.then(setCommand(st));
                  adjust.then(adjustCommand(st));
               }

               root.then(set);
               root.then(adjust);
               root.then(Commands.literal("reload").executes(guard(ctx -> {
                  CONFIG = ChaosConfig.load();
                  sendMenu((CommandSourceStack)ctx.getSource());
                  return 1;
               })));
               root.then(
                  Commands.literal("check")
                     .executes(
                        guard(
                           ctx -> {
                              ServerPlayer p = ((CommandSourceStack)ctx.getSource()).getPlayerOrException();
                              ServerLevel level = p.level();
                              BlockState stx = level.getBlockState(new BlockPos(p.getBlockX(), p.getBlockY() - 1, p.getBlockZ()));
                              char c = LetterTable.letterOf(stx);
                              char cur = MANAGER.currentLetter();
                              reply(
                                 (CommandSourceStack)ctx.getSource(),
                                 "Блок под тобой: "
                                    + BuiltInRegistries.BLOCK.getKey(stx.getBlock())
                                    + ", буква: "
                                    + (c == 0 ? "?" : String.valueOf(c))
                                    + ", буква раунда: "
                                    + (cur == 0 ? "-" : String.valueOf(cur))
                              );
                              return 1;
                           }
                        )
                     )
               );
               dispatcher.register(root);
            }
         );
      LOG.info("Буквенный хаос загружен");
   }

   private static Command<CommandSourceStack> guard(Command<CommandSourceStack> inner) {
      return ctx -> {
         if (!OP.test((CommandSourceStack)ctx.getSource())) {
            ((CommandSourceStack)ctx.getSource()).sendFailure(Component.literal("Нужны права оператора"));
            return 0;
         } else {
            return inner.run(ctx);
         }
      };
   }

   private static void apply(LetterChaos.Setting st, int value) {
      st.set().accept(Math.max(st.min(), Math.min(st.max(), value)));
      CONFIG.sanitize();
      CONFIG.save();
   }

   private static LiteralArgumentBuilder<CommandSourceStack> setCommand(LetterChaos.Setting st) {
      return (LiteralArgumentBuilder<CommandSourceStack>)Commands.literal(st.name())
         .then(Commands.argument("value", IntegerArgumentType.integer(st.min(), st.max())).executes(guard(ctx -> {
            apply(st, IntegerArgumentType.getInteger(ctx, "value"));
            sendMenu((CommandSourceStack)ctx.getSource());
            return 1;
         })));
   }

   private static LiteralArgumentBuilder<CommandSourceStack> adjustCommand(LetterChaos.Setting st) {
      return (LiteralArgumentBuilder<CommandSourceStack>)Commands.literal(st.name())
         .then(Commands.argument("delta", IntegerArgumentType.integer(-1000, 1000)).executes(guard(ctx -> {
            apply(st, st.get().getAsInt() + IntegerArgumentType.getInteger(ctx, "delta"));
            sendMenu((CommandSourceStack)ctx.getSource());
            return 1;
         })));
   }

   static MutableComponent button(String label, int color, String command, String hint) {
      return Component.literal(label)
         .withStyle(Style.EMPTY.withColor(color).withClickEvent(new RunCommand(command)).withHoverEvent(new ShowText(Component.literal(hint))));
   }

   static void send(CommandSourceStack src, Component c) {
      src.sendSuccess(() -> c, false);
   }

   private static void sendMenu(CommandSourceStack var0) {
      MenuPatch.build(var0);
   }

   private static RequiredArgumentBuilder<CommandSourceStack, String> letterArg(boolean withTime) {
      return (RequiredArgumentBuilder<CommandSourceStack, String>)Commands.argument("letter", StringArgumentType.greedyString())
         .executes(
            guard(
               ctx -> doNow(
                  (CommandSourceStack)ctx.getSource(),
                  parseLetter(StringArgumentType.getString(ctx, "letter")),
                  withTime ? IntegerArgumentType.getInteger(ctx, "seconds") : null
               )
            )
         );
   }

   private static Character parseLetter(String s) {
      String t = s == null ? "" : s.trim();
      return t.isEmpty() ? null : String.valueOf(t.charAt(0)).toUpperCase(Locale.forLanguageTag("ru")).charAt(0);
   }

   private static int doNow(CommandSourceStack src, Character letter, Integer seconds) {
      String error = null;
      if (!CONFIG.enabled) {
         error = "Сейчас пауза, сначала нажми «Продолжить»";
      } else if (!MANAGER.isIdle()) {
         error = "Раунд уже идёт";
      } else if (!MANAGER.startRound(letter, seconds)) {
         error = "Раунд не запустился: таблица букв не загружена или мир ещё не готов";
      }

      sendMenu(src);
      if (error != null) {
         src.sendFailure(Component.literal(error));
         return 0;
      } else {
         return 1;
      }
   }

   private static void reply(CommandSourceStack src, String text) {
      src.sendSuccess(() -> Component.literal(text), false);
   }

   private record Setting(String name, String title, int min, int max, int step, String unit, IntSupplier get, IntConsumer set) {
   }
}
