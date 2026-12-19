package ru.breakall;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Minecraft but breaking a block breaks them all.
 * When a player breaks a block, every block of the same type in the loaded
 * chunks around the player disappears.
 */
public class BreakAllMod implements ModInitializer {

    /** Radius in chunks around the player that gets cleaned. */
    private static final int RADIUS_CHUNKS = 16;

    @Override
    public void onInitialize() {
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (!(world instanceof ServerLevel level)) {
                return;
            }
            Block target = state.getBlock();
            if (state.isAir() || target == Blocks.BEDROCK) {
                return;
            }
            breakAll(level, pos, target);
        });
    }

    private static void breakAll(ServerLevel level, BlockPos origin, Block target) {
        int centerCx = origin.getX() >> 4;
        int centerCz = origin.getZ() >> 4;
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int minY = level.getMinY();

        for (int cx = centerCx - RADIUS_CHUNKS; cx <= centerCx + RADIUS_CHUNKS; cx++) {
            for (int cz = centerCz - RADIUS_CHUNKS; cz <= centerCz + RADIUS_CHUNKS; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue; // chunk is not loaded
                }
                int sections = chunk.getSectionsCount();
                for (int i = 0; i < sections; i++) {
                    LevelChunkSection section = chunk.getSection(i);
                    if (section.hasOnlyAir() || !section.maybeHas(s -> s.is(target))) {
                        continue;
                    }
                    int baseY = minY + i * 16;
                    for (int dx = 0; dx < 16; dx++) {
                        for (int dy = 0; dy < 16; dy++) {
                            for (int dz = 0; dz < 16; dz++) {
                                if (section.getBlockState(dx, dy, dz).is(target)) {
                                    cursor.set((cx << 4) + dx, baseY + dy, (cz << 4) + dz);
                                    // flags: 2 = send to clients, 16 = no neighbour shape updates
                                    level.setBlock(cursor, air, 2 | 16);
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
