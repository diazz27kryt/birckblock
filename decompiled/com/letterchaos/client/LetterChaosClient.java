package com.letterchaos.client;

import com.letterchaos.net.HudPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;

public class LetterChaosClient implements ClientModInitializer {
   public void onInitializeClient() {
      ClientPlayNetworking.registerGlobalReceiver(HudPayload.TYPE, (payload, context) -> ChaosHud.onPayload(payload));
      HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("letterchaos", "letter"), ChaosHud::render);
   }
}
