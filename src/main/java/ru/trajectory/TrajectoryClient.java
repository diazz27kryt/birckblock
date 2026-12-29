package ru.trajectory;

import com.mojang.brigadier.Command;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.network.chat.Component;

public final class TrajectoryClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Trajectory.loadState();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommandManager.literal("trajectory").executes(ctx -> {
                boolean on = Trajectory.toggle();
                ctx.getSource().sendFeedback(Component.literal(on ? "Trajectory: ON" : "Trajectory: OFF"));
                return Command.SINGLE_SUCCESS;
            })));
        HudRenderCallback.EVENT.register((gui, tickDelta) -> Trajectory.renderHud(gui));
    }
}
