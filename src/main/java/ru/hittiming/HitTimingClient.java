package ru.hittiming;

import com.mojang.brigadier.Command;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.network.chat.Component;

public final class HitTimingClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        HitTiming.loadState();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommandManager.literal("hittiming").executes(ctx -> {
                boolean on = HitTiming.toggle();
                ctx.getSource().sendFeedback(Component.literal(on ? "Hit Timing: ON" : "Hit Timing: OFF"));
                return Command.SINGLE_SUCCESS;
            })));
    }
}
