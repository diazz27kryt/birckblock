package ru.letterdelete;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

public final class Game {
    private static final int IDLE = 0;
    private static final int COUNTDOWN = 1;
    private static final int CHOOSING = 2;

    /** Seconds between two deletions. */
    public static final int ROUND_SECONDS = 60;
    /** Seconds the players have to choose. */
    public static final int CHOOSE_SECONDS = 20;
    /** Chunks around every player that get cleaned. */
    private static final int RADIUS_CHUNKS = 10;
    /** Max chunks cleaned per tick. */
    private static final int CHUNKS_PER_TICK = 3;

    private static final Random RANDOM = new Random();
    private static final Set<Character> DELETED = new HashSet<>();
    private static final Set<Block> GONE_BLOCKS = new HashSet<>();
    private static final Map<String, Integer> CLEANED = new HashMap<>();

    private static int phase = IDLE;
    private static int ticksLeft;
    private static int revision = 0;
    private static char[] offer = new char[0];
    private static long tickCounter = 0;

    private Game() {
    }

    // ---------------------------------------------------------------- control

    public static void start(MinecraftServer server) {
        DELETED.clear();
        GONE_BLOCKS.clear();
        CLEANED.clear();
        revision++;
        phase = COUNTDOWN;
        ticksLeft = ROUND_SECONDS * 20;
        broadcast(server, Component.literal("Letter Delete: игра началась! Каждые " + ROUND_SECONDS
                + " сек. вы выбираете букву — всё, что на неё начинается, исчезнет.").withStyle(ChatFormatting.GOLD));
    }

    public static void stop(MinecraftServer server) {
        phase = IDLE;
        broadcast(server, Component.literal("Letter Delete: игра остановлена.").withStyle(ChatFormatting.GRAY));
    }

    public static boolean isRunning() {
        return phase != IDLE;
    }

    /** Player picks option 1 or 2. Returns false when there is nothing to pick. */
    public static boolean pick(MinecraftServer server, int number) {
        if (phase != CHOOSING || number < 1 || number > offer.length) {
            return false;
        }
        delete(server, offer[number - 1]);
        return true;
    }

    // ------------------------------------------------------------------- tick

    public static void tick(MinecraftServer server) {
        if (phase == IDLE) {
            return;
        }
        tickCounter++;

        purgeChunks(server);
        if (tickCounter % 10 == 0 && !DELETED.isEmpty()) {
            cleanInventories(server);
            cleanEntities(server);
        }

        ticksLeft--;
        if (tickCounter % 20 == 0) {
            int seconds = Math.max(0, ticksLeft / 20);
            Component bar = phase == COUNTDOWN
                    ? Component.literal("Следующее удаление через " + seconds + " с").withStyle(ChatFormatting.YELLOW)
                    : Component.literal("Выбери букву! " + seconds + " с (/letterdelete pick 1|2)").withStyle(ChatFormatting.RED);
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                player.displayClientMessage(bar, true);
            }
        }

        if (ticksLeft > 0) {
            return;
        }
        if (phase == COUNTDOWN) {
            openOffer(server);
        } else if (phase == CHOOSING) {
            pick(server, 1 + RANDOM.nextInt(offer.length));
        }
    }

    // ------------------------------------------------------------------ rounds

    private static void openOffer(MinecraftServer server) {
        List<Character> pool = new ArrayList<>();
        for (char letter : Names.counts().keySet()) {
            if (!DELETED.contains(letter)) {
                pool.add(letter);
            }
        }
        if (pool.isEmpty()) {
            phase = IDLE;
            broadcast(server, Component.literal("Letter Delete: все буквы удалены. Игра окончена!").withStyle(ChatFormatting.GOLD));
            return;
        }
        Collections.shuffle(pool, RANDOM);
        int n = Math.min(2, pool.size());
        offer = new char[n];
        for (int i = 0; i < n; i++) {
            offer[i] = pool.get(i);
        }

        MutableComponent message = Component.literal("Выбери букву, которую удалить: ").withStyle(ChatFormatting.GOLD);
        for (int i = 0; i < n; i++) {
            int number = i + 1;
            String label = " [" + offer[i] + "] (" + Names.counts().get(offer[i]) + ") ";
            message.append(Component.literal(label).withStyle(style -> style
                    .withColor(ChatFormatting.GREEN)
                    .withBold(true)
                    .withClickEvent(new ClickEvent.SuggestCommand("/letterdelete pick " + number))));
        }
        message.append(Component.literal("— нажми на букву и Enter, либо /letterdelete pick 1|2")
                .withStyle(ChatFormatting.GRAY));
        broadcast(server, message);

        phase = CHOOSING;
        ticksLeft = CHOOSE_SECONDS * 20;
    }

    private static void delete(MinecraftServer server, char letter) {
        DELETED.add(letter);
        GONE_BLOCKS.clear();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (DELETED.contains(Names.letter(block))) {
                GONE_BLOCKS.add(block);
            }
        }
        revision++; // every chunk has to be cleaned again
        broadcast(server, Component.literal("Удалена буква «" + letter + "»! Всё на «" + letter + "» исчезает.")
                .withStyle(ChatFormatting.RED));
        cleanInventories(server);
        cleanEntities(server);

        if (DELETED.size() >= Names.counts().size()) {
            phase = IDLE;
            broadcast(server, Component.literal("Letter Delete: все буквы удалены. Игра окончена!").withStyle(ChatFormatting.GOLD));
            return;
        }
        phase = COUNTDOWN;
        ticksLeft = ROUND_SECONDS * 20;
    }

    // ----------------------------------------------------------------- cleaning

    private static boolean gone(ItemStack stack) {
        return !stack.isEmpty() && DELETED.contains(Names.letter(stack.getItem()));
    }

    private static void cleanInventories(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            var inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                if (gone(inventory.getItem(i))) {
                    inventory.setItem(i, ItemStack.EMPTY);
                }
            }
        }
    }

    private static void cleanEntities(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            List<Entity> remove = new ArrayList<>();
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof Player) {
                    continue;
                }
                if (entity instanceof ItemEntity item) {
                    if (gone(item.getItem())) {
                        remove.add(entity);
                    }
                } else if (DELETED.contains(Names.letter(entity))) {
                    remove.add(entity);
                }
            }
            for (Entity entity : remove) {
                entity.discard();
            }
        }
    }

    /** Removes deleted blocks from the loaded chunks around the players, a few chunks per tick. */
    private static void purgeChunks(MinecraftServer server) {
        if (GONE_BLOCKS.isEmpty()) {
            return;
        }
        int budget = CHUNKS_PER_TICK;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerLevel level = player.level();
            int pcx = player.blockPosition().getX() >> 4;
            int pcz = player.blockPosition().getZ() >> 4;
            for (int r = 0; r <= RADIUS_CHUNKS && budget > 0; r++) {
                for (int dx = -r; dx <= r && budget > 0; dx++) {
                    for (int dz = -r; dz <= r && budget > 0; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                            continue; // only the ring of radius r
                        }
                        int cx = pcx + dx;
                        int cz = pcz + dz;
                        String key = level.dimension().identifier() + "/" + cx + "/" + cz;
                        Integer done = CLEANED.get(key);
                        if (done != null && done == revision) {
                            continue;
                        }
                        LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                        if (chunk == null) {
                            continue;
                        }
                        cleanChunk(level, chunk, cx, cz);
                        CLEANED.put(key, revision);
                        budget--;
                    }
                }
            }
            if (budget <= 0) {
                return;
            }
        }
    }

    private static void cleanChunk(ServerLevel level, LevelChunk chunk, int cx, int cz) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int minY = level.getMinY();
        int sections = chunk.getSectionsCount();
        for (int i = 0; i < sections; i++) {
            LevelChunkSection section = chunk.getSection(i);
            if (section.hasOnlyAir() || !section.maybeHas(state -> GONE_BLOCKS.contains(state.getBlock()))) {
                continue;
            }
            int baseY = minY + i * 16;
            for (int dx = 0; dx < 16; dx++) {
                for (int dy = 0; dy < 16; dy++) {
                    for (int dz = 0; dz < 16; dz++) {
                        if (GONE_BLOCKS.contains(section.getBlockState(dx, dy, dz).getBlock())) {
                            cursor.set((cx << 4) + dx, baseY + dy, (cz << 4) + dz);
                            // flags: 2 = send to clients, 16 = no neighbour shape updates
                            level.setBlock(cursor, air, 2 | 16);
                        }
                    }
                }
            }
        }
    }

    private static void broadcast(MinecraftServer server, Component message) {
        server.getPlayerList().broadcastSystemMessage(message, false);
    }
}
