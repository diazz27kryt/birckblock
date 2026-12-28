package ru.letterdelete;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Every 60 seconds a random letter is erased from the world; the goal is to get a diamond. */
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
                            if (!Game.start(ctx.getSource().getServer())) {
                                ctx.getSource().sendFailure(Component.literal("Сначала убери алмаз из инвентаря."));
                                return 0;
                            }
                            return 1;
                        }))
                        .then(Commands.literal("stop").executes(ctx -> {
                            Game.stop(ctx.getSource().getServer());
                            return 1;
                        }))));

        LOGGER.info("Letter Delete loaded.");
    }
}
