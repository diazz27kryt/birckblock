package ru.letterdelete;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * "Letter Delete": every 60 seconds the players choose one of two letters and
 * everything whose Russian name starts with that letter is erased from the world.
 */
public final class LetterDelete implements ModInitializer {
    public static final String MOD_ID = "letterdelete";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        Names.load();

        ServerTickEvents.END_SERVER_TICK.register(Game::tick);

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("letterdelete")
                        .then(Commands.literal("start").executes(ctx -> {
                            Game.start(ctx.getSource().getServer());
                            return 1;
                        }))
                        .then(Commands.literal("stop").executes(ctx -> {
                            Game.stop(ctx.getSource().getServer());
                            return 1;
                        }))
                        .then(Commands.literal("pick")
                                .then(Commands.argument("number", IntegerArgumentType.integer(1, 2))
                                        .executes(ctx -> {
                                            int number = IntegerArgumentType.getInteger(ctx, "number");
                                            boolean ok = Game.pick(ctx.getSource().getServer(), number);
                                            if (!ok) {
                                                ctx.getSource().sendFailure(Component.literal("Сейчас нечего выбирать."));
                                            }
                                            return ok ? 1 : 0;
                                        })))));

        LOGGER.info("Letter Delete loaded.");
    }
}
