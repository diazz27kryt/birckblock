package com.letterchaos;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public class ChaosConfig {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   public boolean enabled = true;
   public int intervalSeconds = 60;
   public int spinSeconds = 3;
   public int countdownSeconds = 10;
   public int goneSeconds = 15;
   public int radiusChunks = 5;
   public int chunksPerTick = 6;
   public int verticalRange = 0;

   private static Path path() {
      return FabricLoader.getInstance().getConfigDir().resolve("letterchaos.json");
   }

   public static ChaosConfig load() {
      Path p = path();
      ChaosConfig cfg = null;
      if (Files.exists(p)) {
         try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
            cfg = (ChaosConfig)GSON.fromJson(r, ChaosConfig.class);
         } catch (Exception e) {
            LetterChaos.LOG.error("Не удалось прочитать конфиг, используются значения по умолчанию", e);
         }
      }

      if (cfg == null) {
         cfg = new ChaosConfig();
      }

      cfg.sanitize();
      cfg.save();
      return cfg;
   }

   public void sanitize() {
      this.spinSeconds = Math.max(1, this.spinSeconds);
      this.countdownSeconds = Math.max(1, this.countdownSeconds);
      this.goneSeconds = Math.max(1, this.goneSeconds);
      this.intervalSeconds = Math.max(5, this.intervalSeconds);
      this.radiusChunks = Math.max(0, Math.min(16, this.radiusChunks));
      this.chunksPerTick = Math.max(1, this.chunksPerTick);
      this.verticalRange = Math.max(0, this.verticalRange);
   }

   public void save() {
      try (Writer w = Files.newBufferedWriter(path(), StandardCharsets.UTF_8)) {
         GSON.toJson(this, w);
      } catch (Exception e) {
         LetterChaos.LOG.error("Не удалось сохранить конфиг", e);
      }
   }
}
