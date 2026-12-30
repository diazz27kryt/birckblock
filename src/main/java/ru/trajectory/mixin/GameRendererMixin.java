package ru.trajectory.mixin;

import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.trajectory.PipRenderer;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow
    private GraphicsResourceAllocator resourcePool;
    @Shadow
    private FogRenderer fogRenderer;

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void trajectory$pip(DeltaTracker deltaTracker, CallbackInfo ci) {
        PipRenderer.render((GameRenderer) (Object) this, this.resourcePool, this.fogRenderer, deltaTracker);
    }
}
