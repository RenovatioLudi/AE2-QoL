package gtnhqol.ae2qol.client.tree;

import appeng.client.gui.widgets.ITooltip;
import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.ae2qol.client.Draw;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
//#if <=1.21.1
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
//#else
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.resources.Identifier;
//#endif

/**
 * The buttons of the tree view, drawn as GTNH's: a 1.7.10 vanilla button, one with an arrow, AE2's 16 pixel icon
 * buttons, and the tab that switches between list and tree. Either mouse button presses them, as in GTNH.
 */
public final class TreeButton extends AbstractWidget implements ITooltip {

    private enum Look {
        TEXT, UP, DOWN, ICON, TAB
    }

    /** The arrows of GTNH's "↑" and "↓", as its font draws them inside a 10 pixel button: x, y. */
    private static final int[][] UP_ARROW = {{4, 1}, {3, 2}, {4, 2}, {5, 2}, {2, 3}, {3, 3}, {4, 3}, {5, 3}, {6, 3},
            {4, 4}, {4, 5}, {4, 6}, {4, 7}};

    private final Look look;
    private final Runnable action;
    private int iconU;
    private int iconV;
    private Supplier<List<Component>> tooltip = List::of;

    private TreeButton(Look look, int x, int y, int w, int h, Component label, Runnable action) {
        super(x, y, w, h, label);
        this.look = look;
        this.action = action;
    }

    static TreeButton text(int x, int y, int w, int h, Component label, Runnable action) {
        return new TreeButton(Look.TEXT, x, y, w, h, label, action);
    }

    static TreeButton arrow(boolean up, int x, int y, Component tooltip, Runnable action) {
        TreeButton button = new TreeButton(up ? Look.UP : Look.DOWN, x, y, 10, 10, tooltip, action);
        button.tooltip = () -> List.of(tooltip);
        return button;
    }

    static TreeButton icon(int x, int y, int u, int v, List<Component> tooltip, Runnable action) {
        TreeButton button = new TreeButton(Look.ICON, x, y, 16, 16, tooltip.get(0), action);
        button.iconU = u;
        button.iconV = v;
        button.tooltip = () -> tooltip;
        return button;
    }

    /** The tab at the top right of both views. */
    public static TreeButton tab(int x, int y, Runnable action) {
        Component label = Component.translatable("ae2qol.tree.switch");
        TreeButton button = new TreeButton(Look.TAB, x, y, 22, 22, label, action);
        button.tooltip = () -> List.of(label);
        return button;
    }

    /** Whether the mouse is over it for a tooltip; GTNH leaves out the first column and row. */
    boolean tooltipAt(int mouseX, int mouseY) {
        return visible && mouseX > getX() && mouseX < getX() + getWidth() && mouseY > getY()
                && mouseY < getY() + getHeight() && !tooltip.get().isEmpty();
    }

    //#if <=1.21.1
    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        draw(g, mouseX, mouseY);
    }

    private void draw(GuiGraphics g, int mouseX, int mouseY) {
    //#elif <=26.3
    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        draw(g, mouseX, mouseY);
    }

    private void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
    //#else
    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        draw(g, (int) mc.mouseHandler.getScaledXPos(mc.getWindow()), (int) mc.mouseHandler.getScaledYPos(mc.getWindow()));
    }

    private void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
    //#endif
        boolean hover = mouseX >= getX() && mouseY >= getY() && mouseX < getX() + getWidth()
                && mouseY < getY() + getHeight();
        switch (look) {
            case ICON -> {
                Draw.texture(g, TreePainter.sheet(), getX(), getY(), 16, 16, 240, 240, 16, 16, 256, 256);
                Draw.texture(g, TreePainter.sheet(), getX(), getY(), 16, 16, iconU, iconV, 16, 16, 256, 256);
            }
            case TAB -> {
                Draw.texture(g, TreePainter.sheet(), getX(), getY(), 25, 22, 176, 0, 25, 22, 256, 256);
                Draw.texture(g, TreePainter.sheet(), getX() + 4, getY() + 3, 16, 16, 48, 208, 16, 16, 256, 256);
            }
            default -> {
                rows(g, hover, 0, 0, getHeight());
                int color = !active ? 0xA0A0A0 : hover ? 0xFFFFA0 : 0xE0E0E0;
                if (look == Look.TEXT) {
                    Font font = Minecraft.getInstance().font;
                    Draw.text(g, font, getMessage().getString(),
                            getX() + getWidth() / 2 - font.width(getMessage()) / 2, getY() + (getHeight() - 8) / 2,
                            color | 0xFF000000);
                } else {
                    arrowGlyph(g, color);
                }
                // GTNH's GuiAeButton puts the bottom border back on a low button, over the label
                if (getHeight() < 20) rows(g, hover, getHeight() - 2, 18, 2);
            }
        }
    }

    /**
     * 1.7.10's button: its texture's left and right halves. Draws {@code h} rows of the 20 from {@code fromRow} at
     * {@code dy} below the button's top.
     */
    //#if <=1.21.1
    private void rows(GuiGraphics g, boolean hover, int dy, int fromRow, int h) {
    //#else
    private void rows(GuiGraphicsExtractor g, boolean hover, int dy, int fromRow, int h) {
    //#endif
        int half = getWidth() / 2;
        //#if 1.20.1
        ResourceLocation tex = new ResourceLocation("textures/gui/widgets.png");
        int v = 46 + (!active ? 0 : hover ? 2 : 1) * 20;
        int texW = 256;
        int texH = 256;
        //#elif 1.21.1
        ResourceLocation tex = ResourceLocation.withDefaultNamespace(sprite(hover));
        int v = 0;
        int texW = 200;
        int texH = 20;
        //#else
        Identifier tex = Identifier.withDefaultNamespace(sprite(hover));
        int v = 0;
        int texW = 200;
        int texH = 20;
        //#endif
        Draw.texture(g, tex, getX(), getY() + dy, half, h, 0, v + fromRow, half, h, texW, texH);
        Draw.texture(g, tex, getX() + half, getY() + dy, half, h, 200 - half, v + fromRow, half, h, texW, texH);
    }

    private String sprite(boolean hover) {
        String name = !active ? "button_disabled" : hover ? "button_highlighted" : "button";
        return "textures/gui/sprites/widget/" + name + ".png";
    }

    //#if <=1.21.1
    private void arrowGlyph(GuiGraphics g, int color) {
    //#else
    private void arrowGlyph(GuiGraphicsExtractor g, int color) {
    //#endif
        int shadow = 0xFF000000 | (color & 0xFCFCFC) >> 2;
        for (int offset = 1; offset >= 0; offset--) {
            for (int[] p : UP_ARROW) {
                int x = getX() + p[0] + offset;
                int y = getY() + (look == Look.UP ? p[1] : 8 - p[1]) + offset;
                Draw.fill(g, x, y, x + 1, y + 1, offset == 1 ? shadow : 0xFF000000 | color);
            }
        }
    }

    private boolean press(double mouseX, double mouseY, int button) {
        // by name: the numbers differ from 26.3 on
        if (button != InputConstants.MOUSE_BUTTON_LEFT && button != InputConstants.MOUSE_BUTTON_RIGHT) return false;
        if (!active || !visible || !isMouseOver(mouseX, mouseY)) return false;
        playDownSound(Minecraft.getInstance().getSoundManager());
        action.run();
        return true;
    }

    //#if <=1.21.1
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return press(mouseX, mouseY, button);
    }
    //#else
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return press(event.x(), event.y(), event.button());
    }
    //#endif

    @Override
    public List<Component> getTooltipMessage() {
        return tooltip.get();
    }

    @Override
    public Rect2i getTooltipArea() {
        return new Rect2i(getX(), getY(), getWidth(), getHeight());
    }

    @Override
    public boolean isTooltipAreaVisible() {
        return visible;
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
