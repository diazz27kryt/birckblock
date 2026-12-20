package com.letterchaos;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

final class MenuPatch {
   private MenuPatch() {
   }

   static void build(CommandSourceStack var0) {
      for (int var1 = 0; var1 < 30; var1++) {
         LetterChaos.send(var0, Component.literal(""));
      }

      LetterChaos.send(var0, Component.literal("═══ Буквенный хаос ═══").withColor(16755200));

      for (LetterChaos.Setting var2 : LetterChaos.SETTINGS) {
         String var3 = var2.name();
         String var4 = String.valueOf(var2.step());
         MutableComponent var5 = Component.literal(var2.title() + ":").withColor(11184810);
         var5.append(LetterChaos.button("[-" + var4 + "]", 16733525, "/letterchaos adjust " + var3 + " -" + var4, "Уменьшить на " + var4));
         var5.append(Component.literal(" " + var2.get().getAsInt() + var2.unit()).withColor(16777215));
         var5.append(LetterChaos.button("[+" + var4 + "]", 5635925, "/letterchaos adjust " + var3 + " " + var4, "Увеличить на " + var4));
         LetterChaos.send(var0, var5);
      }

      LetterChaos.send(var0, LetterChaos.button("[ ▶ Запустить раунд сейчас ]", 5636095, "/letterchaos now", "Раунд со случайной буквой"));
      if (!LetterChaos.MANAGER.isIdle()) {
         LetterChaos.send(var0, LetterChaos.button("[ ↺ Вернуть мир и отменить раунд ]", 16755200, "/letterchaos restore", "Сразу вернуть все блоки"));
      }

      LetterChaos.send(var0, Component.literal("Сейчас: " + LetterChaos.MANAGER.statusText()).withColor(11184810));
      if (LetterChaos.CONFIG.enabled) {
         LetterChaos.send(
            var0, LetterChaos.button("[ ⏸ ИДЁТ, нажми чтобы поставить на паузу ]", 5635925, "/letterchaos toggle", "Поставить на паузу: таймеры остановятся")
         );
      } else {
         LetterChaos.send(var0, LetterChaos.button("[ ▶ НА ПАУЗЕ, нажми чтобы продолжить ]", 16777045, "/letterchaos toggle", "Снять с паузы"));
      }
   }
}
