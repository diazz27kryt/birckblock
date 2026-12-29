package ru.hittiming;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.nio.file.Files;
import java.nio.file.Path;

/** Decides, on the client only, whether another player can be hit right now. */
public final class HitTiming {
    private HitTiming() {}

    private static boolean enabled = true;

    private static Path stateFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("hittiming.txt");
    }

    public static void loadState() {
        try {
            Path p = stateFile();
            if (Files.exists(p)) enabled = !Files.readString(p).trim().equalsIgnoreCase("off");
        } catch (Exception ignored) {
        }
    }

    public static boolean toggle() {
        enabled = !enabled;
        try {
            Files.writeString(stateFile(), enabled ? "on" : "off");
        } catch (Exception ignored) {
        }
        return enabled;
    }

    /** True when {@code target} is an enemy player that a hit would land on this very moment. */
    public static boolean canHit(Entity target) {
        if (!enabled || !(target instanceof Player other) || other.isSpectator()) return false;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        if (me == null || other == me || me.isSpectator()) return false;
        // The game's own aim test: the entity under the crosshair, inside reach and not behind a block.
        if (mc.crosshairPickEntity != target) return false;
        ItemStack held = me.getMainHandItem();
        boolean mace = held.is(Items.MACE);
        boolean weapon = mace || held.is(ItemTags.SWORDS) || held.is(ItemTags.AXES) || held.is(Items.TRIDENT);
        if (!weapon) return false;
        if (me.getAttackStrengthScale(0.0f) < 0.9f) return false;
        if (mace) return !me.onGround() && me.fallDistance > 1.5;
        return true;
    }
}
