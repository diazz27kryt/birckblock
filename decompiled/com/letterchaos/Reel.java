package com.letterchaos;

import java.util.concurrent.ThreadLocalRandom;

final class Reel {
   private static final String ABC = "АБВГДЕЖЗИКЛМНОПРСТУФХЦЧШЭЮЯ";
   private static char[] strip = new char[]{' '};

   static String start(char target, String candidates, int spinTicks) {
      String pool = candidates != null && candidates.length() >= 6 ? candidates : "АБВГДЕЖЗИКЛМНОПРСТУФХЦЧШЭЮЯ";
      ThreadLocalRandom random = ThreadLocalRandom.current();
      int last = Math.max(8, spinTicks * 3 / 5);
      strip = new char[last + 1];
      strip[last] = target;

      for (int i = last - 1; i >= 0; i--) {
         do {
            strip[i] = pool.charAt(random.nextInt(pool.length()));
         } while (strip[i] == strip[i + 1]);
      }

      return new String(strip);
   }

   static int step(int ticks, int spinTicks) {
      int last = strip.length - 1;
      if (ticks >= spinTicks) {
         return last;
      }

      double p = Math.max(0.0, (ticks - 1.0) / (spinTicks - 1.0));
      double position = last * (1.6 * p - 0.6 * p * p);
      return Math.min(last - 1, (int)position);
   }

   static String letter(int step) {
      return String.valueOf(strip[step]);
   }

   static float pitch(int step) {
      return 1.0F + 0.5F * step / (strip.length - 1);
   }
}
