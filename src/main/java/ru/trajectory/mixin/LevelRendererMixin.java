package ru.trajectory.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.trajectory.PipRenderer;

/** Runs the landing camera render just before the normal world render, with the same frame parameters. */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void trajectory$pip(GraphicsResourceAllocator allocator, DeltaTracker deltaTracker, boolean outline,
                                Camera camera, Matrix4f view, Matrix4f projection, Matrix4f cullProjection,
                                GpuBufferSlice fogBuffer, Vector4f fogColor, boolean renderSky, CallbackInfo ci) {
        PipRenderer.render((LevelRenderer) (Object) this, allocator, deltaTracker, camera, projection, fogBuffer,
            fogColor);
    }
}
