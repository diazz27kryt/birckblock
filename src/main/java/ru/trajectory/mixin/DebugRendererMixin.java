package ru.trajectory.mixin;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.debug.DebugRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.trajectory.Trajectory;

/** Draws the lines at the moment the level renderer gathers its per-frame 3D lines. */
@Mixin(DebugRenderer.class)
public abstract class DebugRendererMixin {
    @Inject(method = "emitGizmos", at = @At("TAIL"))
    private void trajectory$render(Frustum frustum, double camX, double camY, double camZ, float partialTick,
                                   CallbackInfo ci) {
        Trajectory.render(partialTick);
    }
}
