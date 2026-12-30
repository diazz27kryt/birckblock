package ru.trajectory;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

import java.util.Locale;

/** Draws the picture-in-picture panel: title, distance and time on top, the landing camera below. */
public final class PipView {
    private PipView() {}

    private static final Identifier TEX = Identifier.fromNamespaceAndPath("trajectory", "pip");
    private static boolean registered;

    /** Exposes the render target's colour texture to the GUI under a texture id. */
    private static final class TargetTexture extends AbstractTexture {
        TargetTexture(RenderTarget t) {
            this.texture = t.getColorTexture();
            this.textureView = t.getColorTextureView();
            this.sampler = com.mojang.blaze3d.systems.RenderSystem.getSamplerCache()
                .getClampToEdge(com.mojang.blaze3d.textures.FilterMode.LINEAR);
        }

        @Override
        public void close() {
            // The render target owns the texture.
        }
    }

    public static void bind(RenderTarget target) {
        Minecraft.getInstance().getTextureManager().register(TEX, new TargetTexture(target));
        registered = true;
    }

    public static void draw(GuiGraphics gui, Minecraft mc, double seconds, double distance) {
        if (!registered || !Trajectory.pipReady) return;
        int pw = 150, ph = 84, head = 14;
        int x = gui.guiWidth() - pw - 8, y = 8;
        gui.fill(x - 3, y - 3, x + pw + 3, y + head + ph + 3, 0xC0101218);
        gui.drawString(mc.font, "Landing Cam", x + 3, y + 3, 0xFFE8ECF6, false);
        String info = String.format(Locale.ROOT, "%.0f м  %.1f с", distance, seconds);
        gui.drawString(mc.font, info, x + pw - mc.font.width(info) - 3, y + 3, 0xFFB8C0D8, false);
        // The target's rows run bottom to top, so the picture is drawn upside down on purpose.
        gui.blit(RenderPipelines.GUI_TEXTURED, TEX, x, y + head, 0f, PipRenderer.H, pw, ph, PipRenderer.W,
            -PipRenderer.H, PipRenderer.W, PipRenderer.H);
    }
}
