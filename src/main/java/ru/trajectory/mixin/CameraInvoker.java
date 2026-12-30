package ru.trajectory.mixin;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Camera.class)
public interface CameraInvoker {
    @Invoker("setPosition")
    void trajectory$setPosition(Vec3 pos);

    @Invoker("setRotation")
    void trajectory$setRotation(float yRot, float xRot);
}
