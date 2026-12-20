package com.letterchaos.client;

import com.letterchaos.net.HudPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;
import org.joml.Matrix3x2fStack;

final class ChaosHud {
   private static final float BIG = 5.0F;
   private static final int LETTER_H = 45;
   private static final int PAD = 6;
   private static final int HALF_W = 25;
   private static final int LINE = 2;
   private static final int GOLD = -22016;
   private static int center;
   private static final int SPACING = 48;
   private static final int ROLL = 4;
   private static String cur = "";
   private static String sub = "";
   private static String top = "";
   private static String strip = "";
   private static int subColor = -1;
   private static long startAt;
   private static int durationMs = 1;

   private ChaosHud() {
   }

   static void onPayload(HudPayload p) {
      long now = Util.getMillis();
      switch (p.kind()) {
         case 0:
            center = 0;
            cur = "";
            sub = "";
            top = "";
            break;
         case 1:
            if (center != 4) {
               top = "";
               cur = p.big();
               sub = p.sub();
               subColor = p.subColor() | 0xFF000000;
               center = 1;
            }
            break;
         case 2:
            top = "";
            cur = p.big();
            sub = p.sub();
            subColor = p.subColor() | 0xFF000000;
            center = 2;
            break;
         case 3:
            sub = p.sub();
            subColor = p.subColor() | 0xFF000000;
            center = 3;
            break;
         case 4:
         default:
            center = 0;
            sub = "";
            top = p.big();
            break;
         case 5:
            top = "";
            strip = p.big();
            sub = p.sub();
            durationMs = Math.max(1, (p.subColor() - 1) * 50);
            startAt = now;
            center = 4;
      }
   }

   static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && (center != 0 || !top.isEmpty())) {
         Font font = mc.font;
         long now = Util.getMillis();
         int cx = mc.getWindow().getGuiScaledWidth() / 2;
         int cy = mc.getWindow().getGuiScaledHeight() / 2 - 40;
         if (center == 4 && !strip.isEmpty()) {
            drawRoll(g, font, now, cx, cy);
         } else if (center == 1) {
            text(g, font, cur, cx, cy, 5.0F, -1);
         } else if (center == 2) {
            text(g, font, cur, cx, cy, 5.0F, -1);
            text(g, font, sub, cx, cy + 45 + 6 + 2 + 6, 1.5F, subColor);
         } else if (center == 3) {
            text(g, font, sub, cx, cy + 22.5F - 12.0F, 3.0F, subColor);
         }

         if (!top.isEmpty() && (center == 0 || center == 3)) {
            text(g, font, top, cx, 6.0F, 3.5F, -1);
         }
      }
   }

   private static void drawRoll(GuiGraphicsExtractor g, Font font, long now, int cx, int cy) {
      int y0 = cy - 6;
      int y1 = cy + 45 + 6;
      int last = strip.length() - 1;
      double p = Math.min(1.0, (double)(now - startAt) / durationMs);
      double position = last * (1.6 * p - 0.6 * p * p);
      int index = (int)position;
      float frac = (float)(position - index);
      g.fill(cx - 25, y0 - 2, cx + 25, y0, -22016);
      g.fill(cx - 25, y1, cx + 25, y1 + 2, -22016);
      g.enableScissor(cx - 25, y0, cx + 25, y1);

      for (int i = index - 1; i <= index + 1; i++) {
         if (i >= 0 && i <= last) {
            float offset = (float)(position - i) * 48.0F;
            float alpha = 1.0F - 0.7F * Math.min(1.0F, Math.abs(offset) / 48.0F);
            text(g, font, String.valueOf(strip.charAt(i)), cx, cy + offset, 5.0F, argb(alpha, 16777215));
         }
      }

      g.disableScissor();
      text(g, font, sub, cx, y1 + 2 + 6, 1.5F, -1);
   }

   private static int argb(float alpha, int rgb) {
      int a = Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F);
      return a << 24 | rgb & 16777215;
   }

   private static void text(GuiGraphicsExtractor g, Font font, String s, float x, float y, float scale, int color) {
      if (!s.isEmpty() && color >>> 24 >= 8) {
         Matrix3x2fStack pose = g.pose();
         pose.pushMatrix();
         pose.translate(x, y);
         pose.scale(scale, scale);
         g.text(font, s, -font.width(s) / 2, 0, color, true);
         pose.popMatrix();
      }
   }
}
