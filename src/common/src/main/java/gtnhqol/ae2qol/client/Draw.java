package gtnhqol.ae2qol.client;

import gtnhqol.ae2qol.AE2QoL;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
//#if <=1.21.1
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
//#elif <=26.3
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
//#else
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
//#endif

/** The drawing calls that are spelled differently on each version. */
public final class Draw {

    private Draw() {
    }

    public static Screen screen() {
        //#if <=26.1.2
        return Minecraft.getInstance().screen;
        //#else
        return Minecraft.getInstance().gui.screen();
        //#endif
    }

    public static void setScreen(Screen screen) {
        //#if <=26.1.2
        Minecraft.getInstance().setScreen(screen);
        //#else
        Minecraft.getInstance().gui.setScreen(screen);
        //#endif
    }

    //#if <=1.21.1
    public static ResourceLocation gui(String name) {
    //#else
    public static Identifier gui(String name) {
    //#endif
        return AE2QoL.id("textures/gui/" + name + ".png");
    }

    /** A part (u, v, uw, vh) of a texture, stretched to w by h. */
    //#if <=1.21.1
    public static void texture(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h, float u, float v,
            int uw, int vh, int texW, int texH) {
        RenderSystem.enableBlend();
        g.blit(tex, x, y, w, h, u, v, uw, vh, texW, texH);
    }
    //#elif <=26.3
    public static void texture(GuiGraphicsExtractor g, Identifier tex, int x, int y, int w, int h, float u, float v,
            int uw, int vh, int texW, int texH) {
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, u, v, w, h, uw, vh, texW, texH, -1);
    }
    //#else
    public static void texture(GuiGraphicsExtractor g, Identifier tex, int x, int y, int w, int h, float u, float v,
            int uw, int vh, int texW, int texH) {
        g.blit(GuiPipeline.TEXTURED, tex, x, y, u, v, w, h, uw, vh, texW, texH, -1);
    }
    //#endif

    /** NEI's hotkey line: the key in gold, a dark gray dash, then what it does in gray. */
    public static MutableComponent hint(String key, Component what) {
        return Component.literal(key).withStyle(ChatFormatting.GOLD)
                .append(Component.literal(" - ").withStyle(ChatFormatting.DARK_GRAY))
                .append(what.copy().withStyle(ChatFormatting.GRAY));
    }

    //#if <=1.21.1
    public static void text(GuiGraphics g, Font font, Component text, int x, int y) {
        g.drawString(font, text, x, y, 0xFFFFFFFF);
    }

    public static void text(GuiGraphics g, Font font, FormattedCharSequence text, int x, int y) {
        g.drawString(font, text, x, y, 0xFFFFFFFF);
    }

    public static void text(GuiGraphics g, Font font, String text, int x, int y, int color) {
        g.drawString(font, text, x, y, color);
    }

    public static void item(GuiGraphics g, ItemStack stack, int x, int y) {
        g.renderItem(stack, x, y);
    }

    /** Draws over everything already drawn, as a tooltip does; call {@link #lower} afterwards. */
    public static void raise(GuiGraphics g) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
    }

    public static void lower(GuiGraphics g) {
        g.pose().popPose();
    }

    public static void tooltipBackground(GuiGraphics g, int x, int y, int w, int h) {
        TooltipRenderUtil.renderTooltipBackground(g, x, y, w, h, 0);
    }

    /** {@link #texture} with every texel multiplied by an 0xRRGGBB color. */
    public static void tinted(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h, float u, float v,
            int uw, int vh, int texW, int texH, int rgb) {
        g.setColor((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, 1);
        texture(g, tex, x, y, w, h, u, v, uw, vh, texW, texH);
        g.setColor(1, 1, 1, 1);
    }

    public static void fill(GuiGraphics g, int x1, int y1, int x2, int y2, int argb) {
        g.fill(x1, y1, x2, y2, argb);
    }

    /** A rectangle shading from the top color to the bottom one. */
    public static void gradient(GuiGraphics g, int x1, int y1, int x2, int y2, int top, int bottom) {
        g.fillGradient(x1, y1, x2, y2, top, bottom);
    }

    /** Text without a shadow. */
    public static void plain(GuiGraphics g, Font font, String text, int x, int y, int rgb) {
        g.drawString(font, text, x, y, rgb | 0xFF000000, false);
    }

    public static void push(GuiGraphics g) {
        g.pose().pushPose();
    }

    public static void pop(GuiGraphics g) {
        g.pose().popPose();
    }

    public static void translate(GuiGraphics g, float x, float y) {
        g.pose().translate(x, y, 0);
    }

    public static void scale(GuiGraphics g, float scale) {
        g.pose().scale(scale, scale, 1);
    }

    /** What is drawn next goes this much further to the front; newer versions draw in the order asked. */
    public static void depth(GuiGraphics g, float z) {
        g.pose().translate(0, 0, z);
    }

    /** Draws only inside this rectangle of the screen until {@link #endScissor}; call before moving the drawing. */
    public static void scissor(GuiGraphics g, int x1, int y1, int x2, int y2) {
        g.enableScissor(x1, y1, x2, y2);
    }

    public static void endScissor(GuiGraphics g) {
        g.disableScissor();
    }
    //#else
    public static void text(GuiGraphicsExtractor g, Font font, Component text, int x, int y) {
        g.text(font, text, x, y, 0xFFFFFFFF);
    }

    public static void text(GuiGraphicsExtractor g, Font font, FormattedCharSequence text, int x, int y) {
        g.text(font, text, x, y, 0xFFFFFFFF);
    }

    public static void text(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
        g.text(font, text, x, y, color | 0xFF000000);
    }

    public static void item(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        g.item(stack, x, y);
    }

    /** Draws over everything already drawn, as a tooltip does; call {@link #lower} afterwards. */
    public static void raise(GuiGraphicsExtractor g) {
        g.nextStratum();
    }

    public static void lower(GuiGraphicsExtractor g) {
    }

    public static void tooltipBackground(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        TooltipRenderUtil.extractTooltipBackground(g, x, y, w, h, null);
    }

    public static void fill(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int argb) {
        g.fill(x1, y1, x2, y2, argb);
    }

    /** A rectangle shading from the top color to the bottom one. */
    public static void gradient(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int top, int bottom) {
        g.fillGradient(x1, y1, x2, y2, top, bottom);
    }

    /** Text without a shadow. */
    public static void plain(GuiGraphicsExtractor g, Font font, String text, int x, int y, int rgb) {
        g.text(font, text, x, y, rgb | 0xFF000000, false);
    }

    public static void push(GuiGraphicsExtractor g) {
        g.pose().pushMatrix();
    }

    public static void pop(GuiGraphicsExtractor g) {
        g.pose().popMatrix();
    }

    public static void translate(GuiGraphicsExtractor g, float x, float y) {
        g.pose().translate(x, y);
    }

    public static void scale(GuiGraphicsExtractor g, float scale) {
        g.pose().scale(scale, scale);
    }

    /** What is drawn next goes this much further to the front; newer versions draw in the order asked. */
    public static void depth(GuiGraphicsExtractor g, float z) {
    }

    /** Draws only inside this rectangle of the screen until {@link #endScissor}; call before moving the drawing. */
    public static void scissor(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2) {
        g.enableScissor(x1, y1, x2, y2);
    }

    public static void endScissor(GuiGraphicsExtractor g) {
        g.disableScissor();
    }
    //#endif

    //#if <=1.21.1
    //#elif <=26.3
    /** {@link #texture} with every texel multiplied by an 0xRRGGBB color. */
    public static void tinted(GuiGraphicsExtractor g, Identifier tex, int x, int y, int w, int h, float u, float v,
            int uw, int vh, int texW, int texH, int rgb) {
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, u, v, w, h, uw, vh, texW, texH, rgb | 0xFF000000);
    }
    //#else
    /** {@link #texture} with every texel multiplied by an 0xRRGGBB color. */
    public static void tinted(GuiGraphicsExtractor g, Identifier tex, int x, int y, int w, int h, float u, float v,
            int uw, int vh, int texW, int texH, int rgb) {
        g.blit(GuiPipeline.TEXTURED, tex, x, y, u, v, w, h, uw, vh, texW, texH, rgb | 0xFF000000);
    }
    //#endif
}
