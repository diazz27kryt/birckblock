package ru.automace;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

/** While the player is falling: take the mace and hit a monster below on the last possible tick. */
public final class AutoMace implements ModInitializer {
    private static boolean enabled = true;
    private static final Map<UUID, State> STATES = new HashMap<>();

    private static final class State {
        double lastY = Double.NaN;
        int previousSlot = -1;
        int heldTicks = 0;
    }

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(AutoMace::tick);
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) ->
                dispatcher.register(Commands.literal("automace")
                        .then(Commands.literal("on").executes(ctx -> {
                            enabled = true;
                            ctx.getSource().sendSuccess(() -> Component.literal("Auto Mace включён"), false);
                            return 1;
                        }))
                        .then(Commands.literal("off").executes(ctx -> {
                            enabled = false;
                            ctx.getSource().sendSuccess(() -> Component.literal("Auto Mace выключен"), false);
                            return 1;
                        }))));
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            State state = STATES.computeIfAbsent(player.getUUID(), id -> new State());
            double speed = Double.isNaN(state.lastY) ? 0 : state.lastY - player.getY();
            state.lastY = player.getY();

            boolean falling = enabled && player.isAlive() && !player.isSpectator() && !player.isFallFlying()
                    && player.fallDistance > 1.5;
            if (!falling) {
                restore(player, state);
                continue;
            }

            double reach = player.entityInteractionRange();
            // look down as far as the player will travel in the next few ticks
            AABB area = player.getBoundingBox().inflate(reach).expandTowards(0, -speed * 6, 0);
            LivingEntity target = player.level()
                    .getEntitiesOfClass(LivingEntity.class, area, e -> e instanceof Enemy && e.isAlive()
                            && e.getY() < player.getY())
                    .stream()
                    .min(Comparator.comparingDouble(player::distanceToSqr))
                    .orElse(null);
            if (target == null) {
                continue;
            }
            if (!take(player, state)) {
                continue;
            }
            state.heldTicks++;

            double gap = player.getY() - target.getBoundingBox().maxY;
            boolean inReach = target.getBoundingBox().distanceToSqr(player.getEyePosition()) <= reach * reach;
            // hit as late as possible: the longer the fall, the stronger the smash
            if (inReach && state.heldTicks >= 2 && gap <= Math.max(speed, 0.3) + 0.8) {
                player.attack(target);
                player.swing(InteractionHand.MAIN_HAND, true);
            }
        }
    }

    private static boolean take(ServerPlayer player, State state) {
        var inventory = player.getInventory();
        if (player.getMainHandItem().is(Items.MACE)) {
            return true;
        }
        for (int slot = 0; slot < 9; slot++) {
            if (inventory.getItem(slot).is(Items.MACE)) {
                if (state.previousSlot < 0) {
                    state.previousSlot = inventory.getSelectedSlot();
                }
                select(player, slot);
                state.heldTicks = 0;
                return true;
            }
        }
        return false;
    }

    private static void restore(ServerPlayer player, State state) {
        if (state.previousSlot >= 0) {
            select(player, state.previousSlot);
            state.previousSlot = -1;
        }
        state.heldTicks = 0;
    }

    private static void select(ServerPlayer player, int slot) {
        player.getInventory().setSelectedSlot(slot);
        player.connection.send(new ClientboundSetHeldSlotPacket(slot));
    }
}
