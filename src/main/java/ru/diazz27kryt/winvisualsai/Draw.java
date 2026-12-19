package ru.diazz27kryt.winvisualsai;

import net.minecraft.client.gui.GuiGraphics;

/** Мелкие помощники для рисования скруглённых прямоугольников и иконок обычными fill(). */
final class Draw {
    private Draw() {
    }

    static void rrect(GuiGraphics g, int x, int y, int w, int h, int r, int color) {
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        if (r == 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        g.fill(x, y + r, x + w, y + h - r, color);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = r - (int) Math.round(Math.sqrt((double) r * r - dy * dy));
            g.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            g.fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, color);
        }
    }

    /** Скруглённая рамка + заливка. */
    static void panel(GuiGraphics g, int x, int y, int w, int h, int r, int border, int fill) {
        rrect(g, x, y, w, h, r, border);
        rrect(g, x + 1, y + 1, w - 2, h - 2, Math.max(0, r - 1), fill);
    }

    static void thickLine(GuiGraphics g, double x0, double y0, double x1, double y1, int t, int color) {
        double dx = x1 - x0;
        double dy = y1 - y0;
        int n = (int) Math.max(Math.abs(dx), Math.abs(dy));
        if (n == 0) {
            g.fill((int) x0, (int) y0, (int) x0 + t, (int) y0 + t, color);
            return;
        }
        for (int k = 0; k <= n; k++) {
            int px = (int) Math.round(x0 + dx * k / n);
            int py = (int) Math.round(y0 + dy * k / n);
            g.fill(px, py, px + t, py + t, color);
        }
    }

    /** Логотип «W» из двух «V». */
    static void logoW(GuiGraphics g, int x, int y, int w, int h, int t, int color) {
        thickLine(g, x, y, x + w * 0.25, y + h - t, t, color);
        thickLine(g, x + w * 0.25, y + h - t, x + w * 0.5, y + h * 0.3, t, color);
        thickLine(g, x + w * 0.5, y + h * 0.3, x + w * 0.75, y + h - t, t, color);
        thickLine(g, x + w * 0.75, y + h - t, x + w - t, y, t, color);
    }

    /** Четырёхконечная звёздочка (искра). */
    static void sparkle(GuiGraphics g, int cx, int cy, int r, int color) {
        double limit = Math.pow(r, 0.6667);
        for (int dy = -r; dy <= r; dy++) {
            for (int dx = -r; dx <= r; dx++) {
                if (Math.pow(Math.abs(dx), 0.6667) + Math.pow(Math.abs(dy), 0.6667) <= limit) {
                    g.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
                }
            }
        }
    }

    /** Силуэт человечка (аватар игрока). */
    static void person(GuiGraphics g, int cx, int cy, int color) {
        int headR = 3;
        for (int dy = -headR; dy <= headR; dy++) {
            for (int dx = -headR; dx <= headR; dx++) {
                if (dx * dx + dy * dy <= headR * headR + 1) {
                    g.fill(cx + dx, cy - 4 + dy, cx + dx + 1, cy - 4 + dy + 1, color);
                }
            }
        }
        for (int dy = 0; dy <= 5; dy++) {
            for (int dx = -6; dx <= 6; dx++) {
                if (dx * dx + dy * dy <= 36) {
                    g.fill(cx + dx, cy + 7 - dy, cx + dx + 1, cy + 8 - dy, color);
                }
            }
        }
    }

    /** Стрелка-самолётик «отправить» (треугольник вправо). */
    static void send(GuiGraphics g, int x, int y, int w, int h, int color) {
        for (int c = 0; c < w; c++) {
            double half = (w - c) / (double) w * (h / 2.0);
            int top = (int) Math.round(y + h / 2.0 - half);
            int bottom = (int) Math.round(y + h / 2.0 + half);
            g.fill(x + c, top, x + c + 1, Math.max(bottom, top + 1), color);
        }
    }

    static void cross(GuiGraphics g, int cx, int cy, int r, int color) {
        thickLine(g, cx - r, cy - r, cx + r, cy + r, 1, color);
        thickLine(g, cx - r, cy + r, cx + r, cy - r, 1, color);
    }
}
