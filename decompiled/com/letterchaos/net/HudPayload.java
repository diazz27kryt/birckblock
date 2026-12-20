package com.letterchaos.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.Identifier;

public record HudPayload(int kind, String big, String sub, int subColor) implements CustomPacketPayload {
   public static final Type<HudPayload> TYPE = new Type(Identifier.fromNamespaceAndPath("letterchaos", "hud"));
   public static final StreamCodec<RegistryFriendlyByteBuf, HudPayload> CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT,
      HudPayload::kind,
      ByteBufCodecs.STRING_UTF8,
      HudPayload::big,
      ByteBufCodecs.STRING_UTF8,
      HudPayload::sub,
      ByteBufCodecs.VAR_INT,
      HudPayload::subColor,
      HudPayload::new
   );

   public Type<? extends CustomPacketPayload> type() {
      return TYPE;
   }
}
