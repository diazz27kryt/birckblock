package ru.trajectory.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Screenshot;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Boots a client, throws a pearl's preview at the ground and screenshots the landing camera. */
public class TrajectoryClientTest implements FabricClientGameTest {
    private static final Path SHOTS = Path.of(System.getProperty("java.io.tmpdir"), "wvshots");

    private static void shot(ClientGameTestContext context, String name) {
        context.runOnClient(client -> Screenshot.takeScreenshot(client.getMainRenderTarget(), image -> {
            try (NativeImage img = image) {
                Files.createDirectories(SHOTS);
                img.writeToFile(SHOTS.resolve(name + ".png"));
                System.out.println("WVSHOT saved " + name);
            } catch (IOException e) {
                System.out.println("WVSHOT failed " + name + " " + e);
            }
        }));
        context.waitTicks(6);
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        context.runOnClient(client -> {
            client.options.renderDistance().set(2);
            client.options.simulationDistance().set(5);
            client.options.framerateLimit().set(10);
        });
        try (TestSingleplayerContext world = context.worldBuilder()
            .setUseConsistentSettings(false)
            .adjustSettings(ui -> {
                for (var entry : ui.getNormalPresetList()) {
                    if (entry.preset() != null && entry.preset().is(WorldPresets.FLAT)) {
                        ui.setWorldType(entry);
                        break;
                    }
                }
                ui.setGenerateStructures(false);
            })
            .create()) {
            context.runOnClient(client -> {
                client.options.renderDistance().set(3);
                client.options.framerateLimit().set(30);
            });
            world.getServer().runCommand("difficulty peaceful");
            world.getServer().runCommand("gamemode creative @p");
            world.getServer().runCommand("time set noon");
            world.getServer().runCommand("weather clear");
            world.getServer().runCommand("setblock ~3 ~ ~8 minecraft:stone");
            world.getServer().runCommand("fill ~-2 ~ ~12 ~2 ~4 ~12 minecraft:oak_planks");
            world.getServer().runCommand("clear @p");
            world.getServer().runCommand("give @p minecraft:ender_pearl");
            world.getServer().runCommand("tp @p ~ ~ ~ 10 -14");
            world.getClientWorld().waitForChunksRender();
            context.waitTicks(40);
            context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
            context.waitTicks(30);
            shot(context, "tj_pip_a");
            context.waitTicks(20);
            shot(context, "tj_pip_b");
            System.out.println("WVTEST done=true");
        }
    }
}
