package com.joplayx.client.config;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;

/** Shared look of the mod's screens: one dark panel, a title bar, and one highlighted main action. */
final class Ui {
    static final int GOLD = 0xFFFFC857, TEXT = 0xFFF2F2F2, MUTED = 0xFFA8B0BA, GREEN = 0xFF7EE08A, RED = 0xFFFF7B72;
    static final int TITLE_HEIGHT = 18;
    private static final int PANEL = 0xF014181D, BAR = 0xFF232A32, EDGE = 0xFF3C4652, CARD = 0xFF1D232A;
    private Ui() {}

    /** Draw before the widgets, so text never sits on the blurred world. */
    static void frame(GuiGraphicsExtractor g, Font font, Component title, int width, int height) { frame(g, font, title, 2, 2, width - 4, height - 4); }
    static void frame(GuiGraphicsExtractor g, Font font, Component title, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, PANEL);
        g.fill(x, y, x + w, y + TITLE_HEIGHT - 2, BAR);
        g.outline(x, y, w, h, EDGE);
        g.text(font, title, x + 6, y + 4, GOLD);
    }
    static void card(GuiGraphicsExtractor g, int x, int y, int w, int h) { g.fill(x, y, x + w, y + h, CARD); g.outline(x, y, w, h, EDGE); }
    /** Green outline on the one button that moves the player forward. */
    static void primary(GuiGraphicsExtractor g, AbstractWidget button) {
        if (button != null && button.isVisible() && button.active)
            g.outline(button.getX() - 1, button.getY() - 1, button.getWidth() + 2, button.getHeight() + 2, GREEN);
    }
    static void text(GuiGraphicsExtractor g, Font font, String text, int x, int y, int maxWidth, int color) { g.text(font, fit(font, text, maxWidth), x, y, color); }
    static String fit(Font font, String text, int maxWidth) {
        return font.width(text) <= maxWidth ? text : font.plainSubstrByWidth(text, Math.max(0, maxWidth - font.width("..."))) + "...";
    }
}
