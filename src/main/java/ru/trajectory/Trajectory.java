package ru.trajectory;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.component.DataComponents;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Client-side flight preview. Every frame the flight is stepped tick by tick the same way the game does it:
 * move, then drag (air or water), then gravity. Nothing is sent to the server.
 */
public final class Trajectory {
    private Trajectory() {}

    private static final int PREDICT = 0xFF3FA9FF;  // held item, blue
    private static final int FLYING = 0xFFFF9A1F;   // projectiles already in the air, orange
    private static final int CROSS = 0xFFFF2B2B;    // impact mark, red
    private static final int MAX_STEPS = 400;

    private static boolean enabled = true;

    // Result of the last frame, read by the HUD.
    private static boolean hudValid;
    private static double hudSeconds, hudDistance;
    private static boolean hudHit;

    // Small top-down view of the landing spot, so the impact is visible even behind a wall.
    private static final int CELLS = 32, CELL_PX = 2;
    private static final int[] mapColors = new int[CELLS * CELLS];
    private static BlockPos mapCenter;
    private static Vec3 hudImpact;
    private static List<Vec3> hudPath = List.of();

    /** Physics of one kind of projectile. */
    private record Shot(double speed, double gravity, double air, double water, float pitchOffset, double yOffset,
                        double divergenceFree) {
        static Shot arrow(double speed) { return new Shot(speed, 0.05, 0.99, 0.6, 0f, 0.1, 0); }
        static Shot thrown(double speed) { return new Shot(speed, 0.03, 0.99, 0.8, 0f, 0.1, 0); }
    }

    private static final Shot TRIDENT = new Shot(2.5, 0.05, 0.99, 0.99, 0f, 0.1, 0);
    private static final Shot POTION = new Shot(0.5, 0.05, 0.99, 0.8, -20f, 0.1, 0);
    private static final Shot ROCKET = new Shot(1.6, 0.0, 1.0, 1.0, 0f, 0.15, 0);

    // ---------------------------------------------------------------- state

    private static Path stateFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("trajectory.txt");
    }

    public static void loadState() {
        try {
            Path p = stateFile();
            if (Files.exists(p)) enabled = !Files.readString(p).trim().equalsIgnoreCase("off");
        } catch (Exception ignored) {
        }
    }

    public static boolean toggle() {
        enabled = !enabled;
        try {
            Files.writeString(stateFile(), enabled ? "on" : "off");
        } catch (Exception ignored) {
        }
        return enabled;
    }

    // ---------------------------------------------------------------- held item

    /** What the player would launch right now, or null. {@code power} is the bow draw (0..1). */
    private static Shot held(LocalPlayer p) {
        ItemStack use = p.isUsingItem() ? p.getUseItem() : ItemStack.EMPTY;
        if (use.is(Items.BOW)) {
            float f = p.getTicksUsingItem() / 20.0f;
            f = (f * f + f * 2.0f) / 3.0f;
            return Shot.arrow(Math.min(f, 1.0f) * 3.0);
        }
        Shot s = fromStack(p.getMainHandItem());
        return s != null ? s : fromStack(p.getOffhandItem());
    }

    private static Shot fromStack(ItemStack st) {
        if (st.isEmpty()) return null;
        Item it = st.getItem();
        if (it == Items.BOW) return Shot.arrow(3.0); // not drawn yet: preview at full draw
        if (it == Items.CROSSBOW) {
            ChargedProjectiles c = st.get(DataComponents.CHARGED_PROJECTILES);
            if (c == null || c.isEmpty()) return null;
            for (ItemStack a : c.getItems()) {
                if (a.is(Items.FIREWORK_ROCKET)) return ROCKET;
            }
            return Shot.arrow(3.15);
        }
        if (it == Items.TRIDENT) return TRIDENT;
        if (it == Items.ENDER_PEARL || it == Items.SNOWBALL || it == Items.EGG) return Shot.thrown(1.5);
        if (it == Items.SPLASH_POTION || it == Items.LINGERING_POTION) return POTION;
        return null;
    }

    /** Physics of a projectile that is already flying, by entity type. */
    private static Shot flying(Entity e) {
        EntityType<?> t = e.getType();
        if (t == EntityType.ARROW || t == EntityType.SPECTRAL_ARROW) return Shot.arrow(0);
        if (t == EntityType.TRIDENT) return TRIDENT;
        if (t == EntityType.SNOWBALL || t == EntityType.EGG || t == EntityType.ENDER_PEARL) return Shot.thrown(0);
        if (t == EntityType.SPLASH_POTION || t == EntityType.LINGERING_POTION) return POTION;
        return null;
    }

    // ---------------------------------------------------------------- simulation

    private static final class Path3 {
        final List<Vec3> pts = new ArrayList<>();
        Vec3 hit;
        Vec3 normal = new Vec3(0, 1, 0);
        boolean entityHit;
        Entity target;
        double ticks;
    }

    private static Path3 simulate(Level level, LocalPlayer player, List<Entity> targets, Entity ignore,
                                  Vec3 start, Vec3 vel, Shot shot, int steps) {
        Path3 out = new Path3();
        Vec3 pos = start;
        out.pts.add(pos);
        for (int i = 0; i < steps; i++) {
            Vec3 to = pos.add(vel);
            Vec3 end = to;
            boolean hit = false;
            BlockHitResult bh = level.clip(new ClipContext(pos, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
            if (bh.getType() != HitResult.Type.MISS) {
                end = bh.getLocation();
                Direction d = bh.getDirection();
                out.normal = new Vec3(d.getStepX(), d.getStepY(), d.getStepZ());
                out.entityHit = false;
                out.target = null;
                hit = true;
            }
            double best = hit ? end.distanceToSqr(pos) : Double.MAX_VALUE;
            for (Entity e : targets) {
                if (e == ignore) continue;
                AABB box = e.getBoundingBox().inflate(0.3);
                Optional<Vec3> c = box.clip(pos, end);
                if (c.isPresent()) {
                    double dd = c.get().distanceToSqr(pos);
                    if (dd < best) {
                        best = dd;
                        end = c.get();
                        out.entityHit = true;
                        out.target = e;
                        Vec3 back = pos.subtract(end);
                        out.normal = back.lengthSqr() < 1e-8 ? new Vec3(0, 1, 0) : back.normalize();
                        hit = true;
                    }
                }
            }
            if (hit) {
                double full = to.distanceTo(pos);
                out.ticks = i + (full < 1e-9 ? 0 : end.distanceTo(pos) / full);
                out.hit = end;
                out.pts.add(end);
                return out;
            }
            pos = to;
            out.pts.add(pos);
            BlockPos bp = BlockPos.containing(pos);
            if (!level.hasChunkAt(bp) || pos.y < level.getMinY() - 32) {
                out.ticks = i + 1;
                return out;
            }
            double inertia = level.getFluidState(bp).is(FluidTags.WATER) ? shot.water : shot.air;
            vel = vel.scale(inertia).add(0, -shot.gravity, 0);
        }
        out.ticks = steps;
        return out;
    }

    // ---------------------------------------------------------------- drawing

    private static void line(Vec3 a, Vec3 b, int rgb, float width, float glow) {
        Gizmos.line(a, b, (Math.round(0x40 * glow) << 24) | (rgb & 0xFFFFFF), width * 3.2f);
        Gizmos.line(a, b, rgb, width);
    }

    private static void drawPath(Path3 p, int rgb, float width) {
        List<Vec3> pts = p.pts;
        for (int i = 0; i + 1 < pts.size(); i++) {
            line(pts.get(i), pts.get(i + 1), rgb, width, 1f);
        }
    }

    private static void drawCross(Vec3 at, Vec3 normal) {
        Vec3 n = normal.normalize();
        Vec3 up = Math.abs(n.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 u = n.cross(up).normalize();
        Vec3 v = n.cross(u).normalize();
        Vec3 c = at.add(n.scale(0.02));
        double r = 0.28;
        Vec3 d1 = u.add(v).normalize().scale(r), d2 = u.subtract(v).normalize().scale(r);
        line(c.subtract(d1), c.add(d1), CROSS, 3.5f, 1f);
        line(c.subtract(d2), c.add(d2), CROSS, 3.5f, 1f);
    }

    /** Red glowing box around an entity the shot will hit. */
    private static void drawBox(Entity e, float partialTick) {
        Vec3 off = e.getPosition(partialTick).subtract(e.position());
        AABB b = e.getBoundingBox().move(off).inflate(0.05);
        double[] xs = {b.minX, b.maxX}, ys = {b.minY, b.maxY}, zs = {b.minZ, b.maxZ};
        for (int a = 0; a < 2; a++) {
            for (int c = 0; c < 2; c++) {
                line(new Vec3(xs[0], ys[a], zs[c]), new Vec3(xs[1], ys[a], zs[c]), CROSS, 3f, 1f);
                line(new Vec3(xs[a], ys[0], zs[c]), new Vec3(xs[a], ys[1], zs[c]), CROSS, 3f, 1f);
                line(new Vec3(xs[a], ys[c], zs[0]), new Vec3(xs[a], ys[c], zs[1]), CROSS, 3f, 1f);
            }
        }
    }

    public static void render(float partialTick) {
        hudValid = false;
        hudImpact = null;
        if (!enabled) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null || player.isSpectator()) return;

        // Entities that can be hit: one query per frame around the player.
        AABB around = player.getBoundingBox().inflate(160);
        List<Entity> targets = new ArrayList<>();
        for (Entity e : level.getEntities(player, around, x -> !x.isSpectator() && x.isPickable())) {
            if (e.getRootVehicle() != player.getRootVehicle()) targets.add(e);
        }

        // Projectiles already flying: orange.
        int count = 0;
        for (Entity e : level.entitiesForRendering()) {
            Shot s = flying(e);
            if (s == null) continue;
            Vec3 v = e.getDeltaMovement();
            if (v.lengthSqr() < 0.02) continue; // stuck in a block or lying still
            if (++count > 24) break;
            Path3 p = simulate(level, player, targets, e, e.getPosition(partialTick), v, s, 200);
            drawPath(p, FLYING, 2.0f);
            if (p.hit != null) drawCross(p.hit, p.normal);
            if (p.target != null) drawBox(p.target, partialTick);
        }

        // What the held item would do: blue.
        Shot shot = held(player);
        if (shot == null || shot.speed <= 0.0) return;
        float xRot = player.getViewXRot(partialTick), yRot = player.getViewYRot(partialTick);
        double xr = Math.toRadians(xRot), yr = Math.toRadians(yRot), pr = Math.toRadians(xRot + shot.pitchOffset);
        Vec3 dir = new Vec3(-Math.sin(yr) * Math.cos(xr), -Math.sin(pr), Math.cos(yr) * Math.cos(xr)).normalize();
        Vec3 vel = dir.scale(shot.speed);
        Vec3 pm = player.getDeltaMovement();
        vel = vel.add(pm.x, player.onGround() ? 0 : pm.y, pm.z);
        Vec3 eye = player.getEyePosition(partialTick);
        Vec3 start = eye.add(0, -shot.yOffset, 0);

        Path3 p = simulate(level, player, targets, null, start, vel, shot, MAX_STEPS);
        drawPath(p, PREDICT, 2.4f);
        if (p.hit != null) drawCross(p.hit, p.normal);
        if (p.target != null) drawBox(p.target, partialTick);

        Vec3 last = p.hit != null ? p.hit : p.pts.get(p.pts.size() - 1);
        hudValid = true;
        hudHit = p.hit != null;
        hudSeconds = p.ticks / 20.0;
        hudDistance = last.distanceTo(eye);
        if (p.hit != null) {
            hudImpact = p.hit;
            hudPath = p.pts;
            BlockPos c = BlockPos.containing(p.hit);
            if (!c.equals(mapCenter)) {
                mapCenter = c;
                buildMap(level, c);
            }
        }
    }

    /** Colours of the floor around the impact: first solid block going down from just above the impact point. */
    private static void buildMap(Level level, BlockPos c) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int j = 0; j < CELLS; j++) {
            for (int i = 0; i < CELLS; i++) {
                int x = c.getX() - CELLS / 2 + i, z = c.getZ() - CELLS / 2 + j;
                int color = 0xFF202020;
                if (level.hasChunkAt(m.set(x, c.getY(), z))) {
                    for (int dy = 2; dy >= -14; dy--) {
                        m.set(x, c.getY() + dy, z);
                        BlockState st = level.getBlockState(m);
                        if (st.isAir()) continue;
                        int col = st.getMapColor(level, m).col;
                        if (col == 0) continue;
                        float shade = 1.0f + Math.max(-4, Math.min(4, dy)) * -0.04f;
                        int r = Math.min(255, (int) (((col >> 16) & 255) * shade));
                        int g = Math.min(255, (int) (((col >> 8) & 255) * shade));
                        int b = Math.min(255, (int) ((col & 255) * shade));
                        color = 0xFF000000 | (r << 16) | (g << 8) | b;
                        break;
                    }
                }
                mapColors[j * CELLS + i] = color;
            }
        }
    }

    // ---------------------------------------------------------------- HUD

    public static void renderHud(GuiGraphics gui) {
        Minecraft mc = Minecraft.getInstance();
        if (!enabled || !hudValid || mc.player == null || mc.screen != null) return;
        String text = String.format(java.util.Locale.ROOT, "%.1f с  ·  %.1f м", hudSeconds, hudDistance);
        if (!hudHit) text = "~ " + text;
        int w = mc.font.width(text);
        int x = gui.guiWidth() / 2 - w / 2;
        int y = gui.guiHeight() / 2 + 14;
        gui.fill(x - 4, y - 2, x + w + 4, y + 10, 0x80000000);
        gui.drawString(mc.font, text, x, y, 0xFFFFFFFF, true);
        renderMap(gui, mc);
    }

    private static void renderMap(GuiGraphics gui, Minecraft mc) {
        if (hudImpact == null || mapCenter == null) return;
        int size = CELLS * CELL_PX;
        int x0 = gui.guiWidth() - size - 8, y0 = gui.guiHeight() / 2 - size / 2;
        gui.fill(x0 - 2, y0 - 2, x0 + size + 2, y0 + size + 2, 0xFF000000);
        for (int j = 0; j < CELLS; j++) {
            for (int i = 0; i < CELLS; i++) {
                int px = x0 + i * CELL_PX, py = y0 + j * CELL_PX;
                gui.fill(px, py, px + CELL_PX, py + CELL_PX, mapColors[j * CELLS + i]);
            }
        }
        double ox = mapCenter.getX() - CELLS / 2.0, oz = mapCenter.getZ() - CELLS / 2.0;
        // Flight path seen from above.
        for (Vec3 v : hudPath) {
            int px = x0 + (int) ((v.x - ox) * CELL_PX), py = y0 + (int) ((v.z - oz) * CELL_PX);
            if (px >= x0 && px < x0 + size && py >= y0 && py < y0 + size) gui.fill(px, py, px + 1, py + 1, PREDICT);
        }
        // Impact: red cross.
        int cx = x0 + (int) ((hudImpact.x - ox) * CELL_PX), cy = y0 + (int) ((hudImpact.z - oz) * CELL_PX);
        for (int k = -3; k <= 3; k++) {
            gui.fill(cx + k, cy + k, cx + k + 1, cy + k + 1, CROSS);
            gui.fill(cx + k, cy - k, cx + k + 1, cy - k + 1, CROSS);
        }
        // Player: white dot, or a yellow dot on the edge when out of the area.
        int px = x0 + (int) ((mc.player.getX() - ox) * CELL_PX), py = y0 + (int) ((mc.player.getZ() - oz) * CELL_PX);
        boolean inside = px >= x0 && px < x0 + size && py >= y0 && py < y0 + size;
        px = Math.max(x0, Math.min(x0 + size - 3, px));
        py = Math.max(y0, Math.min(y0 + size - 3, py));
        gui.fill(px, py, px + 3, py + 3, inside ? 0xFFFFFFFF : 0xFFFFE04A);
        gui.drawString(mc.font, "N", x0 + size / 2 - 2, y0 - 12, 0xFFFFFFFF, true);
    }
}
