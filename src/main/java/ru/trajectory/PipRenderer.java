package ru.trajectory;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.ProjectionType;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.PerspectiveProjectionMatrixBuffer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;
import ru.trajectory.mixin.CameraInvoker;
import ru.trajectory.mixin.MinecraftAccessor;

/**
 * Renders the world a second time from a camera standing at the landing spot, into a small texture that the HUD
 * shows in a corner. It runs at the very start of the normal world render, so the main picture is untouched.
 */
public final class PipRenderer {
    private PipRenderer() {}

    public static final int W = 384, H = 216;
    private static TextureTarget target;
    private static PerspectiveProjectionMatrixBuffer projection, restore;
    private static int frame;
    private static boolean busy;
    /** Render every n-th frame; the picture of the other frames is reused. */
    public static int every = 2;

    public static RenderTarget target() {
        return target;
    }

    public static void render(LevelRenderer lr, GraphicsResourceAllocator pool, DeltaTracker dt, Camera cam,
                              Matrix4f mainProjection, GpuBufferSlice fogBuffer, Vector4f fogColor) {
        if (busy || !Trajectory.pipReady) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if ((frame++ % Math.max(1, every)) != 0 && target != null) return;
        busy = true;
        Vec3 oldPos = cam.position();
        float oldYaw = cam.yRot(), oldPitch = cam.xRot();
        RenderTarget oldTarget = mc.getMainRenderTarget();
        MinecraftAccessor acc = (MinecraftAccessor) mc;
        CameraInvoker inv = (CameraInvoker) cam;
        try {
            if (target == null) {
                target = new TextureTarget("trajectory_pip", W, H, true);
                projection = new PerspectiveProjectionMatrixBuffer("trajectory_pip");
                restore = new PerspectiveProjectionMatrixBuffer("trajectory_main");
                PipView.bind(target);
            }
            inv.trajectory$setRotation(Trajectory.pipYaw, Trajectory.pipPitch);
            inv.trajectory$setPosition(Trajectory.pipPos);
            acc.trajectory$setMainRenderTarget(target);

            Matrix4f proj = new Matrix4f().perspective((float) Math.toRadians(62.0), (float) W / H, 0.05f,
                mc.gameRenderer.getDepthFar());
            RenderSystem.setProjectionMatrix(projection.getBuffer(proj), ProjectionType.PERSPECTIVE);
            Matrix4f view = new Matrix4f().rotation(cam.rotation().conjugate(new Quaternionf()));
            lr.renderLevel(pool, dt, false, cam, view, proj, proj, fogBuffer, fogColor, true);
        } finally {
            acc.trajectory$setMainRenderTarget(oldTarget);
            inv.trajectory$setRotation(oldYaw, oldPitch);
            inv.trajectory$setPosition(oldPos);
            // The normal render that follows expects its own projection to be the active one.
            RenderSystem.setProjectionMatrix(restore.getBuffer(mainProjection), ProjectionType.PERSPECTIVE);
            busy = false;
        }
    }
}
