package gtnhqol.ae2qol.client.tree;

import gtnhqol.ae2qol.client.Draw;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
//#if <=1.21.1
import net.minecraft.client.gui.GuiGraphics;
//#else
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#endif

/** 1.7.10's tooltip as CodeChickenLib's GuiDraw.drawMultilineTip draws it, which GTNH's AE2 screens use. */
final class GtnhTooltip {

    private static final int BACKGROUND = 0xF0100010;
    private static final int BORDER_TOP = 0x505000FF;
    private static final int BORDER_BOTTOM = 0x5028007F;

    private GtnhTooltip() {
    }

    /** At (x + 12, y - 12), kept on the screen. */
    //#if <=1.21.1
    static void draw(GuiGraphics g, List<Component> lines, int x, int y, int screenWidth, int screenHeight) {
    //#else
    static void draw(GuiGraphicsExtractor g, List<Component> lines, int x, int y, int screenWidth, int screenHeight) {
    //#endif
        Font font = Minecraft.getInstance().font;
        int w = 0;
        for (Component line : lines) w = Math.max(w, font.width(line));
        int h = -2 + (lines.size() > 1 ? 12 : 10) + 10 * (lines.size() - 1);
        int tx = x + 12;
        int ty = y - 12;
        if (tx < 8) {
            tx = 8;
        } else if (tx > screenWidth - w - 8) {
            tx = Math.max(tx - 24 - w, 8);
        }
        ty = Math.max(8, Math.min(ty, screenHeight - 8 - h));

        Draw.raise(g);
        box(g, tx - 4, ty - 4, w + 7, h + 7);
        int line = ty;
        for (int i = 0; i < lines.size(); i++) {
            Draw.text(g, font, lines.get(i), tx, line);
            line += i == 0 && lines.size() > 1 ? 12 : 10;
        }
        Draw.lower(g);
    }

    //#if <=1.21.1
    private static void box(GuiGraphics g, int x, int y, int w, int h) {
    //#else
    private static void box(GuiGraphicsExtractor g, int x, int y, int w, int h) {
    //#endif
        Draw.fill(g, x + 1, y, x + w, y + 1, BACKGROUND);
        Draw.fill(g, x + 1, y + h, x + w, y + h + 1, BACKGROUND);
        Draw.fill(g, x + 1, y + 1, x + w, y + h, BACKGROUND);
        Draw.fill(g, x, y + 1, x + 1, y + h, BACKGROUND);
        Draw.fill(g, x + w, y + 1, x + w + 1, y + h, BACKGROUND);
        Draw.gradient(g, x + 1, y + 2, x + 2, y + h - 1, BORDER_TOP, BORDER_BOTTOM);
        Draw.gradient(g, x + w - 1, y + 2, x + w, y + h - 1, BORDER_TOP, BORDER_BOTTOM);
        Draw.fill(g, x + 1, y + 1, x + w, y + 2, BORDER_TOP);
        Draw.fill(g, x + 1, y + h - 1, x + w, y + h, BORDER_BOTTOM);
    }
}
