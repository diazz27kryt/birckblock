package ru.diazz27kryt.winvisualsai;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** Окно «ИИ-чат» WinVisuals AI: тёмная стеклянная панель с пузырями сообщений и полем ввода. */
public final class AiChatScreen extends Screen {
    private static final String GREETING = "Привет! Я WinVisuals AI. Чем могу помочь?";

    private static final int LINE_STEP = 11;
    private static final int AVATAR = 22;
    private static final int GAP = 8;

    private record Bubble(Conversation.Role role, List<FormattedCharSequence> lines, int width, int height,
                          int lastLineWidth) {
    }

    private EditBox input;
    private final List<Bubble> bubbles = new ArrayList<>();
    private int layoutVersion = -1;
    private int layoutTextWidth = -1;
    private int scroll = 0;
    private boolean stickBottom = true;

    // Геометрия окна (пересчитывается в init()).
    private int px, py, pw, ph;
    private int chatTop, chatBottom;
    private int barX, barY, barW, barH;
    private int sendX, sendY, sendW, sendH;
    private int closeCx, minCx, headerCy;

    public AiChatScreen() {
        super(Component.literal("WinVisuals AI"));
    }

    @Override
    protected void init() {
        pw = Math.min(this.width - 16, 400);
        ph = Math.min(this.height - 16, 250);
        px = (this.width - pw) / 2;
        py = (this.height - ph) / 2;

        headerCy = py + 15;
        closeCx = px + pw - 20;
        minCx = px + pw - 46;

        barH = 26;
        barX = px + 10;
        barW = pw - 20;
        barY = py + ph - barH - 10;
        chatTop = py + 34;
        chatBottom = barY - 6;

        sendW = 34;
        sendH = barH - 4;
        sendX = barX + barW - sendW - 2;
        sendY = barY + 2;

        String old = input != null ? input.getValue() : "";
        int inputX = barX + 34;
        input = new EditBox(this.font, inputX, barY + (barH - 9) / 2, sendX - inputX - 6, 10,
                Component.literal("Сообщение"));
        input.setBordered(false);
        input.setMaxLength(400);
        input.setHint(Component.literal("Написать сообщение...").withStyle(ChatFormatting.DARK_GRAY));
        input.setValue(old);
        this.addWidget(input);
        this.setInitialFocus(input);
        layoutVersion = -1;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---------------------------------------------------------------- раскладка

    private int textWidth() {
        int available = pw - 20 - 2 * (AVATAR + 6);
        return Math.min(available, (int) (pw * 0.70)) - 16;
    }

    private Bubble makeBubble(Conversation.Role role, String text, int textW) {
        List<FormattedCharSequence> lines = this.font.split(Component.literal(text), textW);
        int maxLine = 0;
        for (FormattedCharSequence line : lines) {
            maxLine = Math.max(maxLine, this.font.width(line));
        }
        int lastW = lines.isEmpty() ? 0 : this.font.width(lines.get(lines.size() - 1));
        int content = role == Conversation.Role.AI ? Math.max(maxLine, lastW + 14) : maxLine;
        int w = content + 16;
        int h = Math.max(1, lines.size()) * LINE_STEP - 2 + 12;
        return new Bubble(role, lines, w, h, lastW);
    }

    private void ensureLayout() {
        int textW = textWidth();
        if (layoutVersion == Conversation.version() && layoutTextWidth == textW) {
            return;
        }
        layoutVersion = Conversation.version();
        layoutTextWidth = textW;
        bubbles.clear();
        List<Conversation.Message> messages = Conversation.messages();
        if (messages.isEmpty()) {
            bubbles.add(makeBubble(Conversation.Role.AI, GREETING, textW));
        }
        for (Conversation.Message m : messages) {
            bubbles.add(makeBubble(m.role(), m.text(), textW));
        }
    }

    private int totalHeight() {
        int total = 0;
        for (Bubble b : bubbles) {
            total += b.height() + GAP;
        }
        if (AiClient.isBusy()) {
            total += 24 + GAP;
        }
        return Math.max(0, total - GAP);
    }

    private int maxScroll() {
        return Math.max(0, totalHeight() - (chatBottom - chatTop));
    }

    // ---------------------------------------------------------------- рисование

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        ensureLayout();
        if (stickBottom) {
            scroll = maxScroll();
        }
        scroll = Math.max(0, Math.min(scroll, maxScroll()));

        g.fill(0, 0, this.width, this.height, 0x70000000);
        Draw.panel(g, px, py, pw, ph, 12, 0x55FFFFFF, 0xE2121216);

        renderHeader(g, mouseX, mouseY);
        renderMessages(g);
        renderInputBar(g, mouseX, mouseY, delta);
    }

    private void renderHeader(GuiGraphics g, int mouseX, int mouseY) {
        Draw.logoW(g, px + 14, py + 9, 22, 13, 3, 0xFFFFFFFF);
        g.drawString(this.font, Component.literal("ИИ-чат").withStyle(ChatFormatting.BOLD),
                px + 48, py + 11, 0xFFFFFFFF, false);

        if (hit(mouseX, mouseY, minCx - 10, headerCy - 10, 20, 20)) {
            Draw.rrect(g, minCx - 10, headerCy - 10, 20, 20, 6, 0x30FFFFFF);
        }
        g.fill(minCx - 5, headerCy, minCx + 6, headerCy + 2, 0xFFE8E8E8);

        if (hit(mouseX, mouseY, closeCx - 10, headerCy - 10, 20, 20)) {
            Draw.rrect(g, closeCx - 10, headerCy - 10, 20, 20, 6, 0x30FFFFFF);
        }
        Draw.cross(g, closeCx - 1, headerCy - 1, 4, 0xFFE8E8E8);

        g.fill(px + 1, py + 30, px + pw - 1, py + 31, 0x30FFFFFF);
    }

    private void renderMessages(GuiGraphics g) {
        g.enableScissor(px + 2, chatTop, px + pw - 2, chatBottom);
        int y = chatTop - scroll;
        for (Bubble b : bubbles) {
            if (y + b.height() >= chatTop && y <= chatBottom) {
                drawBubble(g, b, y);
            }
            y += b.height() + GAP;
        }
        if (AiClient.isBusy()) {
            drawTyping(g, y);
        }
        g.disableScissor();

        int view = chatBottom - chatTop;
        int total = totalHeight();
        if (total > view) {
            int barHeight = Math.max(14, view * view / total);
            int barTop = chatTop + (int) ((long) (view - barHeight) * scroll / Math.max(1, total - view));
            g.fill(px + pw - 6, barTop, px + pw - 4, barTop + barHeight, 0x40FFFFFF);
        }
    }

    private void drawBubble(GuiGraphics g, Bubble b, int y) {
        boolean user = b.role() == Conversation.Role.USER;
        int bx;
        if (user) {
            int avatarX = px + pw - 12 - AVATAR;
            Draw.person(g, avatarX + AVATAR / 2, y + 7, 0xFFF2F2F2);
            bx = avatarX - 6 - b.width();
        } else {
            int avatarX = px + 12;
            Draw.panel(g, avatarX, y, AVATAR, AVATAR, 7, 0x40FFFFFF, 0xFF1C1C21);
            Draw.logoW(g, avatarX + 4, y + 7, 14, 8, 2, 0xFFFFFFFF);
            bx = avatarX + AVATAR + 6;
        }

        int border;
        int fill;
        switch (b.role()) {
            case USER -> {
                border = 0x38FFFFFF;
                fill = 0xFF2C2C33;
            }
            case ERROR -> {
                border = 0x77FF5555;
                fill = 0xFF3A1D20;
            }
            default -> {
                border = 0x38FFFFFF;
                fill = 0xFF222227;
            }
        }
        Draw.panel(g, bx, y, b.width(), b.height(), 9, border, fill);

        int ty = y + 6;
        for (FormattedCharSequence line : b.lines()) {
            g.drawString(this.font, line, bx + 8, ty, 0xFFF0F0F0, false);
            ty += LINE_STEP;
        }
        if (b.role() == Conversation.Role.AI && !b.lines().isEmpty()) {
            int sy = y + 6 + (b.lines().size() - 1) * LINE_STEP + 4;
            Draw.sparkle(g, bx + 8 + b.lastLineWidth() + 8, sy, 4, 0xFFFFFFFF);
        }
    }

    private void drawTyping(GuiGraphics g, int y) {
        int avatarX = px + 12;
        Draw.panel(g, avatarX, y, AVATAR, AVATAR, 7, 0x40FFFFFF, 0xFF1C1C21);
        Draw.logoW(g, avatarX + 4, y + 7, 14, 8, 2, 0xFFFFFFFF);
        int bx = avatarX + AVATAR + 6;
        Draw.panel(g, bx, y, 44, 24, 9, 0x38FFFFFF, 0xFF222227);
        int active = (int) ((System.currentTimeMillis() / 300) % 3);
        for (int i = 0; i < 3; i++) {
            int color = i == active ? 0xFFFFFFFF : 0xFF77777F;
            g.fill(bx + 11 + i * 8, y + 10, bx + 14 + i * 8, y + 13, color);
        }
    }

    private void renderInputBar(GuiGraphics g, int mouseX, int mouseY, float delta) {
        Draw.panel(g, barX, barY, barW, barH, 12, 0x45FFFFFF, 0xFF17171B);
        Draw.sparkle(g, barX + 17, barY + barH / 2, 5, 0xFFF2F2F2);
        input.render(g, mouseX, mouseY, delta);

        boolean busy = AiClient.isBusy();
        boolean hover = hit(mouseX, mouseY, sendX, sendY, sendW, sendH);
        int color = busy ? 0xFF25252A : hover ? 0xFF4A4A55 : 0xFF33333B;
        Draw.rrect(g, sendX, sendY, sendW, sendH, 9, color);
        Draw.send(g, sendX + (sendW - 12) / 2, sendY + (sendH - 10) / 2, 12, 10, busy ? 0xFF77777F : 0xFFFFFFFF);
    }

    // ---------------------------------------------------------------- ввод

    private static boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void sendMessage() {
        String text = input.getValue().trim();
        if (text.isEmpty() || AiClient.isBusy()) {
            return;
        }
        AiClient.ask(text, false);
        input.setValue("");
        stickBottom = true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            double mx = event.x();
            double my = event.y();
            if (hit(mx, my, closeCx - 10, headerCy - 10, 20, 20)) {
                AiClient.clearHistory();
                this.onClose();
                return true;
            }
            if (hit(mx, my, minCx - 10, headerCy - 10, 20, 20)) {
                this.onClose();
                return true;
            }
            if (hit(mx, my, sendX, sendY, sendW, sendH)) {
                sendMessage();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            sendMessage();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.max(0, Math.min(scroll - (int) Math.round(scrollY * 16), maxScroll()));
        stickBottom = scroll >= maxScroll();
        return true;
    }
}
