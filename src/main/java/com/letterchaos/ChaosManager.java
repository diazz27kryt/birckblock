package com.letterchaos;

import com.letterchaos.net.HudPayload;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.Map.Entry;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;

public class ChaosManager {
   private static final BlockState AIR = Blocks.AIR.defaultBlockState();
   private static final int SPIN_STEPS = 26;
   private static final int WHITE = 16777215;
   private static final int ORANGE = 16755200;
   private static final Set<Types> HEIGHTMAPS = EnumSet.of(Types.WORLD_SURFACE, Types.OCEAN_FLOOR, Types.MOTION_BLOCKING, Types.MOTION_BLOCKING_NO_LEAVES);
   private MinecraftServer server;
   private ChaosManager.Phase phase = ChaosManager.Phase.IDLE;
   private int phaseTicks;
   private int cycleTicks;
   private char letter = 1040;
   private String candidates = "";
   private int roundCountdown = 10;
   private int lastStep = -1;
   private boolean warnedNoTable;
   private final Set<Character> usedLetters = new HashSet<>();
   private Character pendingLetter;
   private final ArrayDeque<ChaosManager.Job> removeQueue = new ArrayDeque<>();
   private final ArrayDeque<ChaosManager.ChunkSnapshot> restoreQueue = new ArrayDeque<>();
   private final Map<ChaosManager.Key, ChaosManager.ChunkSnapshot> snapshots = new LinkedHashMap<>();
   private Map<ServerLevel, int[]> removalRanges = new HashMap<>();
   private boolean resendAfterRemoval;
   private List<ChaosManager.ChunkSnapshot> lastRestored;

   public void tick(MinecraftServer server) {
      this.server = server;
      ChaosConfig c = LetterChaos.CONFIG;
      this.processQueues(c);
      if (c.enabled) {
         if (this.phase != ChaosManager.Phase.IDLE) {
            this.phaseTicks++;
            this.cycleTicks++;
         }

         switch (this.phase) {
            case IDLE:
               if (!c.enabled) {
                  return;
               }

               if (++this.cycleTicks >= c.intervalSeconds * 20) {
                  this.startRound(null, null);
               }
               break;
            case SPIN:
               this.spinTick(c);
               if (this.phaseTicks >= c.spinSeconds * 14) {
                  this.phase = ChaosManager.Phase.COUNTDOWN;
                  this.phaseTicks = 0;
                  this.sendHud(2, String.valueOf(this.letter), "До обвала " + this.roundCountdown + " с.", 16755200);
               }
               break;
            case COUNTDOWN:
               if (this.phaseTicks == 40) {
                  this.sendHud(4, String.valueOf(this.letter), "", 16777215);
               }

               if (this.phaseTicks >= this.roundCountdown * 20) {
                  this.startRemoval();
                  this.phase = ChaosManager.Phase.GONE;
                  this.phaseTicks = 0;
                  this.sendHud(3, "", "Пропало!", 16777215);
               }
               break;
            case GONE:
               if (!this.removeQueue.isEmpty()) {
                  this.phaseTicks = Math.min(this.phaseTicks, 1);
               }

               if (this.phaseTicks == 60) {
                  this.sendHud(4, String.valueOf(this.letter), "", 16777215);
               }

               if (this.phaseTicks >= c.goneSeconds * 20) {
                  this.startRestore();
                  this.phase = ChaosManager.Phase.RETURNED;
                  this.phaseTicks = 0;
                  this.sendHud(3, "", "Вернулось!", 16777215);
               }
               break;
            case RETURNED:
               if (this.phaseTicks >= 40 && this.restoreQueue.isEmpty()) {
                  this.phase = ChaosManager.Phase.IDLE;
                  this.phaseTicks = 0;
                  this.sendHud(0, "", "", 16777215);
                  this.cycleTicks = Math.min(this.cycleTicks, c.intervalSeconds * 20 - 100);
               }
         }
      }
   }

   private void processQueues(ChaosConfig c) {
      long start = System.nanoTime();
      int done = 0;

      while (!this.removeQueue.isEmpty() && (done < c.chunksPerTick || System.nanoTime() - start < 25000000L)) {
         if (this.removeChunk(this.removeQueue.poll())) {
            done++;
         }
      }

      if (!this.restoreQueue.isEmpty()) {
         while (!this.restoreQueue.isEmpty() && (done < c.chunksPerTick || System.nanoTime() - start < 25000000L)) {
            this.restoreChunk(this.restoreQueue.poll());
            done++;
         }

         if (this.restoreQueue.isEmpty()) {
            this.unstuckPlayers();
            if (this.lastRestored != null) {
               for (ChaosManager.ChunkSnapshot snap : this.lastRestored) {
                  this.resend(snap);
               }

               this.lastRestored = null;
            }
         }
      }

      if (this.resendAfterRemoval && this.removeQueue.isEmpty() && this.phase == ChaosManager.Phase.GONE) {
         this.resendAfterRemoval = false;

         for (ChaosManager.ChunkSnapshot snap : this.snapshots.values()) {
            this.resend(snap);
         }
      }
   }

   public boolean startRound() {
      return this.startRound(null, null);
   }

   public boolean startRound(Character forced, Integer countdownOverride) {
      forced = null;
      if (this.server != null && this.phase == ChaosManager.Phase.IDLE) {
         if (!LetterTable.isReady()) {
            this.cycleTicks = 0;
            if (!this.warnedNoTable) {
               LetterChaos.LOG.warn("Таблица букв не загружена");
               this.warnedNoTable = true;
            }

            return false;
         } else {
            if (forced == null) {
               forced = this.pendingLetter;
            }

            Map<Character, Double> weights = new TreeMap<>();
            Map<ServerLevel, int[]> near = this.playerSectionRanges(32);

            for (Entry<ServerLevel, List<ChaosManager.Cp>> e : this.collectArea().entrySet()) {
               ServerLevel level = e.getKey();
               int[] yr = near.get(level);

               for (ChaosManager.Cp cp : e.getValue()) {
                  LevelChunk chunk = level.getChunkSource().getChunkNow(cp.x(), cp.z());
                  if (chunk != null) {
                     LevelChunkSection[] sections = chunk.getSections();

                     for (int i = 0; i < sections.length; i++) {
                        LevelChunkSection sec = sections[i];
                        if (!sec.hasOnlyAir()) {
                           sec.getStates().maybeHas(stx -> {
                              if (!stx.isAir()) {
                                 char chx = LetterTable.letterOf(stx);
                                 if (chx != 0) {
                                    weights.putIfAbsent(chx, 0.0);
                                 }
                              }

                              return false;
                           });
                           if (yr != null && i >= yr[0] && i <= yr[1]) {
                              for (int y = 1; y < 16; y += 4) {
                                 for (int z = 1; z < 16; z += 4) {
                                    for (int x = 1; x < 16; x += 4) {
                                       BlockState st = sec.getBlockState(x, y, z);
                                       if (!st.isAir()) {
                                          char ch = LetterTable.letterOf(st);
                                          if (ch != 0) {
                                             weights.merge(ch, 1.0, Double::sum);
                                          }
                                       }
                                    }
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }

            Set<Character> absent = new HashSet<>();

            for (char ch : LetterTable.allLetters()) {
               if (!weights.containsKey(ch)) {
                  weights.put(ch, 0.0);
                  absent.add(ch);
               }
            }

            if (weights.isEmpty() && forced == null) {
               return false;
            }

            double sampled = 0.0;

            for (double v : weights.values()) {
               sampled += v;
            }

            Map<Character, Double> all = new TreeMap<>();

            for (Entry<Character, Double> e : weights.entrySet()) {
               double w;
               if (absent.contains(e.getKey())) {
                  w = 0.3;
               } else {
                  w = Math.sqrt(e.getValue()) + 0.5;
                  double share = sampled > 0.0 ? e.getValue() / sampled : 0.0;
                  if (share > 0.35) {
                     w *= 0.35;
                  } else if (share > 0.2) {
                     w *= 0.6;
                  }
               }

               all.put(e.getKey(), w);
            }

            SmartLetters.filter(this.server, all, absent);
            StringBuilder sb = new StringBuilder();

            for (char ch : all.keySet()) {
               sb.append(ch);
            }

            if (forced != null) {
               this.letter = forced;
               if (sb.indexOf(String.valueOf(forced)) < 0) {
                  sb.append(forced);
               }
            } else {
               Map<Character, Double> pool = new TreeMap<>(all);
               pool.keySet().removeAll(this.usedLetters);
               if (pool.isEmpty()) {
                  this.usedLetters.clear();
                  pool = new TreeMap<>(all);
               }

               double total = 0.0;

               for (double v : pool.values()) {
                  total += v;
               }

               double roll = ThreadLocalRandom.current().nextDouble(total);
               this.letter = pool.keySet().iterator().next();

               for (Entry<Character, Double> e : pool.entrySet()) {
                  roll -= e.getValue();
                  if (roll <= 0.0) {
                     this.letter = e.getKey();
                     break;
                  }
               }
            }

            this.usedLetters.add(this.letter);
            this.candidates = sb.toString();
            this.roundCountdown = countdownOverride != null ? Math.max(1, countdownOverride) : LetterChaos.CONFIG.countdownSeconds;
            this.cycleTicks = 0;
            this.phase = ChaosManager.Phase.SPIN;
            this.phaseTicks = 0;
            this.lastStep = -1;
            return true;
         }
      } else {
         return false;
      }
   }

   public void setPendingLetter(Character var1) {
   }

   public Character getPendingLetter() {
      return null;
   }

   public String statusText() {
      if (!LetterChaos.CONFIG.enabled) {
         return "ПАУЗА";
      }

      return switch (this.phase) {
         case IDLE -> "ожидание";
         case SPIN -> "рулетка";
         case COUNTDOWN -> "скоро всё пропадёт, буква " + this.letter;
         case GONE -> "блоки пропали, буква " + this.letter;
         case RETURNED -> "блоки возвращаются";
      };
   }

   public char currentLetter() {
      return this.phase == ChaosManager.Phase.IDLE ? '\u0000' : this.letter;
   }

   public boolean isIdle() {
      return this.phase == ChaosManager.Phase.IDLE;
   }

   private void spinTick(ChaosConfig var1) {
      if (this.lastStep < 0) {
         this.sendHud(5, Reel.start(this.letter, this.candidates, var1.spinSeconds * 14), "Крутим...", var1.spinSeconds * 14);
      }

      int var2 = Reel.step(this.phaseTicks, var1.spinSeconds * 14);
      if (var2 != this.lastStep) {
         this.lastStep = var2;
         this.sendHud(1, Reel.letter(var2), "Крутим...", 16777215);
         this.playSound(SoundEvents.UI_BUTTON_CLICK, Reel.pitch(var2));
         if (this.phaseTicks >= var1.spinSeconds * 14) {
            this.playSound(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.PLAYER_LEVELUP), 1.0F);
         }
      }
   }

   private void startRemoval() {
      this.playSound(
         BuiltInRegistries.SOUND_EVENT
            .wrapAsHolder(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("minecraft", "block.beacon.deactivate"))),
         1.0F
      );
      this.removalRanges = new HashMap<>();
      this.resendAfterRemoval = true;

      for (Entry<ServerLevel, List<ChaosManager.Cp>> e : this.collectArea().entrySet()) {
         for (ChaosManager.Cp cp : e.getValue()) {
            this.removeQueue.add(new ChaosManager.Job(e.getKey(), cp));
         }
      }
   }

   private void startRestore() {
      this.removeQueue.clear();
      this.lastRestored = new ArrayList<>(this.snapshots.values());
      this.restoreQueue.addAll(this.snapshots.values());
      this.snapshots.clear();
   }

   public void restoreAllNow() {
      this.startRestore();

      while (!this.restoreQueue.isEmpty()) {
         this.restoreChunk(this.restoreQueue.poll());
      }

      if (this.server != null) {
         this.unstuckPlayers();
      }

      this.phase = ChaosManager.Phase.IDLE;
      this.phaseTicks = 0;
      this.cycleTicks = 0;
      this.sendHud(0, "", "", 16777215);
   }

   public void onPlayerDeath() {
      if (this.phase != ChaosManager.Phase.IDLE || !this.snapshots.isEmpty() || !this.restoreQueue.isEmpty()) {
         this.restoreAllNow();
      }
   }

   public void onServerStopped() {
      this.removeQueue.clear();
      this.restoreQueue.clear();
      this.snapshots.clear();
      this.usedLetters.clear();
      this.phase = ChaosManager.Phase.IDLE;
      this.cycleTicks = 0;
      this.server = null;
      this.warnedNoTable = false;
   }

   private void forEachPlayer(Consumer<ServerPlayer> action) {
      if (this.server != null) {
         for (ServerLevel level : this.server.getAllLevels()) {
            for (ServerPlayer p : level.players()) {
               action.accept(p);
            }
         }
      }
   }

   private Map<ServerLevel, int[]> playerSectionRanges(int blocks) {
      Map<ServerLevel, int[]> out = new HashMap<>();
      if (blocks <= 0) {
         return out;
      }

      for (ServerLevel level : this.server.getAllLevels()) {
         for (ServerPlayer p : level.players()) {
            if (!p.isSpectator()) {
               int lo = Math.max(0, p.getBlockY() - blocks - level.getMinY() >> 4);
               int hi = Math.max(0, p.getBlockY() + blocks - level.getMinY() >> 4);
               out.merge(level, new int[]{lo, hi}, (a, b) -> new int[]{Math.min(a[0], b[0]), Math.max(a[1], b[1])});
            }
         }
      }

      return out;
   }

   private Map<ServerLevel, List<ChaosManager.Cp>> collectArea() {
      int r = LetterChaos.CONFIG.radiusChunks;
      Map<ServerLevel, Map<ChaosManager.Cp, Integer>> dist = new LinkedHashMap<>();

      for (ServerLevel level : this.server.getAllLevels()) {
         for (ServerPlayer p : level.players()) {
            if (!p.isSpectator()) {
               int cx = p.getBlockX() >> 4;
               int cz = p.getBlockZ() >> 4;
               Map<ChaosManager.Cp, Integer> m = dist.computeIfAbsent(level, k -> new HashMap<>());

               for (int dx = -r; dx <= r; dx++) {
                  for (int dz = -r; dz <= r; dz++) {
                     m.merge(new ChaosManager.Cp(cx + dx, cz + dz), Math.max(Math.abs(dx), Math.abs(dz)), Math::min);
                  }
               }
            }
         }
      }

      Map<ServerLevel, List<ChaosManager.Cp>> out = new LinkedHashMap<>();

      for (Entry<ServerLevel, Map<ChaosManager.Cp, Integer>> e : dist.entrySet()) {
         List<Entry<ChaosManager.Cp, Integer>> entries = new ArrayList<>(e.getValue().entrySet());
         entries.sort(Entry.comparingByValue());
         List<ChaosManager.Cp> list = new ArrayList<>(entries.size());

         for (Entry<ChaosManager.Cp, Integer> en : entries) {
            list.add(en.getKey());
         }

         out.put(e.getKey(), list);
      }

      return out;
   }

   private boolean shouldRemove(BlockState s) {
      return !s.isAir() && LetterTable.letterOf(s) != this.letter;
   }

   private boolean removeChunk(ChaosManager.Job job) {
      ServerLevel level = job.level();
      ChaosManager.Key key = new ChaosManager.Key(level.dimension(), job.pos().x(), job.pos().z());
      if (this.snapshots.containsKey(key)) {
         return false;
      }

      LevelChunk chunk = level.getChunkSource().getChunkNow(job.pos().x(), job.pos().z());
      if (chunk == null) {
         return false;
      }

      int[] yr = this.removalRanges.get(level);
      LevelChunkSection[] sections = chunk.getSections();
      ChaosManager.ChunkSnapshot snap = null;

      for (int i = 0; i < sections.length; i++) {
         if (yr == null || i >= yr[0] && i <= yr[1]) {
            LevelChunkSection sec = sections[i];
            if (!sec.hasOnlyAir() && sec.getStates().maybeHas(this::shouldRemove)) {
               if (snap == null) {
                  snap = new ChaosManager.ChunkSnapshot(level, job.pos());
               }

               snap.sections.put(i, sec.getStates().copy());
            }
         }
      }

      if (snap == null) {
         return false;
      }

      List<Entry<BlockPos, BlockEntity>> bes = new ArrayList<>(chunk.getBlockEntities().entrySet());
      BlockState cached = null;
      boolean cachedRemove = false;

      for (int i : snap.sections.keySet()) {
         LevelChunkSection sec = sections[i];

         for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
               for (int x = 0; x < 16; x++) {
                  BlockState s = sec.getBlockState(x, y, z);
                  if (s != cached) {
                     cached = s;
                     cachedRemove = this.shouldRemove(s);
                  }

                  if (cachedRemove) {
                     sec.setBlockState(x, y, z, AIR, false);
                  }
               }
            }
         }
      }

      for (Entry<BlockPos, BlockEntity> e : bes) {
         BlockPos p = e.getKey();
         if (snap.sections.containsKey(p.getY() - level.getMinY() >> 4) && chunk.getBlockState(p).isAir()) {
            snap.blockEntities.put(p.immutable(), e.getValue());
            chunk.removeBlockEntity(p);
         }
      }

      this.snapshots.put(key, snap);
      this.finishChunk(level, chunk);
      return true;
   }

   private void restoreChunk(ChaosManager.ChunkSnapshot snap) {
      ServerLevel level = snap.level;
      LevelChunk chunk = level.getChunk(snap.pos.x(), snap.pos.z());
      LevelChunkSection[] sections = chunk.getSections();

      for (Entry<Integer, PalettedContainer<BlockState>> e : snap.sections.entrySet()) {
         LevelChunkSection sec = sections[e.getKey()];
         PalettedContainer<BlockState> orig = e.getValue();

         for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
               for (int x = 0; x < 16; x++) {
                  BlockState o = (BlockState)orig.get(x, y, z);
                  if (sec.getBlockState(x, y, z) != o) {
                     sec.setBlockState(x, y, z, o, false);
                  }
               }
            }
         }
      }

      for (Entry<BlockPos, BlockEntity> e : new ArrayList<Entry<BlockPos, BlockEntity>>(chunk.getBlockEntities().entrySet())) {
         BlockPos p = e.getKey();
         if (snap.sections.containsKey(p.getY() - level.getMinY() >> 4) && !chunk.getBlockState(p).hasBlockEntity()) {
            chunk.removeBlockEntity(p);
         }
      }

      for (Entry<BlockPos, BlockEntity> e : snap.blockEntities.entrySet()) {
         chunk.removeBlockEntity(e.getKey());
         chunk.addAndRegisterBlockEntity(e.getValue());
      }

      chunk.markUnsaved();
      this.finishChunk(level, chunk);
   }

   private void finishChunk(ServerLevel level, LevelChunk chunk) {
      Heightmap.primeHeightmaps(chunk, HEIGHTMAPS);
      this.sendChunk(level, chunk);
   }

   private void sendChunk(ServerLevel level, LevelChunk chunk) {
      ClientboundLevelChunkWithLightPacket pkt = new ClientboundLevelChunkWithLightPacket(chunk, level.getLightEngine(), null, null);

      for (ServerPlayer p : PlayerLookup.tracking(level, chunk.getPos())) {
         p.connection.send(pkt);
      }
   }

   private void resend(ChaosManager.ChunkSnapshot snap) {
      LevelChunk chunk = snap.level.getChunkSource().getChunkNow(snap.pos.x(), snap.pos.z());
      if (chunk != null) {
         this.sendChunk(snap.level, chunk);
      }
   }

   private void unstuckPlayers() {
      this.forEachPlayer(p -> {
         ServerLevel level = p.level();
         if (!level.noCollision(p)) {
            AABB box = p.getBoundingBox();

            for (int dy = 1; p.getY() + dy < level.getMaxY(); dy++) {
               if (level.noCollision(p, box.move(0.0, dy, 0.0))) {
                  p.connection.teleport(p.getX(), p.getY() + dy, p.getZ(), p.getYRot(), p.getXRot());
                  break;
               }
            }
         }
      });
   }

   private void sendHud(int kind, String big, String sub, int subColor) {
      HudPayload payload = new HudPayload(kind, big, sub, subColor);
      this.forEachPlayer(p -> {
         if (ServerPlayNetworking.canSend(p, HudPayload.TYPE)) {
            ServerPlayNetworking.send(p, payload);
         } else if (kind == 1 || (kind == 2 || kind == 3) && !sub.isEmpty()) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(0, kind == 1 ? 20 : 40, 10));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(sub).withColor(subColor)));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(big.isEmpty() ? " " : big).withColor(16777215)));
         }
      });
   }

   private void playSound(Holder<SoundEvent> sound, float pitch) {
      long seed = ThreadLocalRandom.current().nextLong();
      this.forEachPlayer(p -> p.connection.send(new ClientboundSoundPacket(sound, SoundSource.MASTER, p.getX(), p.getY(), p.getZ(), 0.5F, pitch, seed)));
   }

   private static final class ChunkSnapshot {
      final ServerLevel level;
      final ChaosManager.Cp pos;
      final Map<Integer, PalettedContainer<BlockState>> sections = new HashMap<>();
      final Map<BlockPos, BlockEntity> blockEntities = new HashMap<>();

      ChunkSnapshot(ServerLevel level, ChaosManager.Cp pos) {
         this.level = level;
         this.pos = pos;
      }
   }

   private record Cp(int x, int z) {
   }

   private record Job(ServerLevel level, ChaosManager.Cp pos) {
   }

   private record Key(ResourceKey<Level> dim, int x, int z) {
   }

   public enum Phase {
      IDLE,
      SPIN,
      COUNTDOWN,
      GONE,
      RETURNED;
   }
}
