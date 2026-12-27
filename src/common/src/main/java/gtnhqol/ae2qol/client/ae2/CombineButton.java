package gtnhqol.ae2qol.client.ae2;

import appeng.client.gui.me.items.PatternEncodingTermScreen;
import appeng.client.gui.widgets.ITooltip;
import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.parts.encoding.EncodingMode;
import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.ae2qol.Config;
import gtnhqol.ae2qol.client.Draw;
import gtnhqol.ae2qol.mixin.ContainerScreenAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
//#if <=1.21.1
import net.minecraft.client.gui.GuiGraphics;
//#else
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
//#endif

/**
 * The button that switches how identical processing inputs are merged (NotEnoughEnergistics
 * client/gui/widgets/GuiImgButtonEnableCombination, placed as client/GuiEventHandler places it). It stays in the screen
 * in every mode and only shows itself in processing mode.
 */
final class CombineButton extends AbstractWidget implements ITooltip {

    private static final int SIZE = 8;

    private final PatternEncodingTermScreen<?> screen;

    CombineButton(PatternEncodingTermScreen<?> screen) {
        super(0, 0, SIZE, SIZE, Component.translatable("ae2qol.combine"));
        this.screen = screen;
        place();
    }

    private boolean shown() {
        return ((PatternEncodingTermMenu) screen.getMenu()).getMode() == EncodingMode.PROCESSING;
    }

    /** Next to the lowest of AE2's small buttons beside the input grid. */
    private void place() {
        ContainerScreenAccessor access = (ContainerScreenAccessor) screen;
        int left = access.ae2qol$left() + 70;
        int top = access.ae2qol$top() + access.ae2qol$imageHeight() - 165;
        List<Button> near = new ArrayList<>();
        for (GuiEventListener child : screen.children()) {
            if (child instanceof Button button && visible(button) && button.getX() >= left && button.getX() < left + 38
                    && button.getY() >= top && button.getY() < top + 68) {
                near.add(button);
            }
        }
        if (near.isEmpty()) {
            setX(access.ae2qol$left() + 79);
            setY(access.ae2qol$top() + access.ae2qol$imageHeight() - 149);
            return;
        }
        int leftX = near.stream().mapToInt(Button::getX).min().getAsInt();
        int rightX = near.stream().mapToInt(Button::getX).max().getAsInt();
        int leftBottom = bottom(near, leftX);
        int rightBottom = bottom(near, rightX);
        setX(rightBottom < leftBottom ? rightX : leftX);
        setY(rightBottom < leftBottom ? leftBottom - SIZE
                : rightBottom == leftBottom ? leftBottom + 2 : rightBottom - SIZE);
    }

    private static boolean visible(Button button) {
        //#if <=26.3
        return button.visible;
        //#else
        return button.isVisible();
        //#endif
    }

    private static int bottom(List<Button> buttons, int x) {
        return buttons.stream().filter(button -> button.getX() == x).mapToInt(b -> b.getY() + b.getHeight()).max()
                .orElse(0);
    }

    //#if <=1.21.1
    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        draw(g);
    }

    private void draw(GuiGraphics g) {
    //#elif <=26.2
    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        draw(g);
    }

    private void draw(GuiGraphicsExtractor g) {
    //#elif 26.3
    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        draw(g);
        if (isMouseOver(mouseX, mouseY)) {
            g.setTooltipForNextFrame(Minecraft.getInstance().font, titled(), Optional.empty(), mouseX, mouseY, null, true);
        }
    }

    private void draw(GuiGraphicsExtractor g) {
    //#else
    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
        draw(g);
        Minecraft mc = Minecraft.getInstance();
        int mouseX = (int) mc.mouseHandler.getScaledXPos(mc.getWindow());
        int mouseY = (int) mc.mouseHandler.getScaledYPos(mc.getWindow());
        if (isMouseOver(mouseX, mouseY)) {
            g.setTooltipForNextFrame(mc.font, titled().stream().map(Component::getVisualOrderText).toList(),
                    Optional.empty(), DefaultTooltipPositioner.INSTANCE, mouseX, mouseY, false, null, 1);
        }
    }

    private void draw(GuiGraphicsExtractor g) {
    //#endif
        if (!shown()) return;
        place();
        Config.Combination mode = Config.get().transfer.itemCombinationMode;
        int u = mode == Config.Combination.WHITELIST ? 0 : 16;
        int v = mode == Config.Combination.DISABLED ? 0 : 16;
        half(g, 0, 0);
        half(g, u, v);
    }

    /**
     * A 16 texel square drawn 8 wide. At GUI scale 3 some screen pixels fall exactly between two texels, and GTNH takes
     * the lower one, except in the bottom rows where it takes the next one down. The two quads and the small offsets
     * pick the same texels on every version and graphics card.
     */
    //#if <=1.21.1
    private void half(GuiGraphics g, int u, int v) {
    //#else
    private void half(GuiGraphicsExtractor g, int u, int v) {
    //#endif
        Draw.texture(g, Draw.gui("states"), getX(), getY(), SIZE, 5, u - 0.01f, v - 0.01f, 16, 10, 256, 256);
        Draw.texture(g, Draw.gui("states"), getX(), getY() + 5, SIZE, 3, u - 0.01f, v + 10.01f, 16, 6, 256, 256);
    }

    /** A left click goes on, any other button back. */
    private boolean click(double mouseX, double mouseY, int button) {
        if (!shown() || !isMouseOver(mouseX, mouseY)) return false;
        boolean back = button != InputConstants.MOUSE_BUTTON_LEFT || screen.isHandlingRightClick();
        Config.Combination[] modes = Config.Combination.values();
        Config.Transfer transfer = Config.get().transfer;
        transfer.itemCombinationMode = modes[Math.floorMod(transfer.itemCombinationMode.ordinal() + (back ? -1 : 1),
                modes.length)];
        Config.save();
        playDownSound(Minecraft.getInstance().getSoundManager());
        return true;
    }

    //#if <=1.21.1
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return click(mouseX, mouseY, button);
    }
    //#else
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return click(event.x(), event.y(), event.button());
    }
    //#endif

    @Override
    public boolean isMouseOver(double mouseX, double mouseY) {
        return shown() && mouseX >= getX() && mouseY >= getY() && mouseX < getX() + SIZE && mouseY < getY() + SIZE;
    }

    private static List<Component> lines() {
        String mode = Config.get().transfer.itemCombinationMode.name().toLowerCase(Locale.ROOT);
        return List.of(Component.translatable("ae2qol.combine"),
                Component.translatable("ae2qol.combine.mode",
                        Component.translatable("ae2qol.combine." + mode)));
    }

    /** The lines in AE2's colors, for 26.3 and later, where this button draws its own tooltip. */
    private static List<Component> titled() {
        List<Component> lines = lines();
        return List.of(lines.get(0).copy().withStyle(ChatFormatting.WHITE),
                lines.get(1).copy().withStyle(ChatFormatting.GRAY));
    }

    @Override
    public List<Component> getTooltipMessage() {
        //#if <=26.2
        return lines();
        //#else
        // AE2's tooltips lose GTNH's gap under the title here, so AE2 draws nothing and the button draws its own
        return List.of();
        //#endif
    }

    @Override
    public Rect2i getTooltipArea() {
        return new Rect2i(getX(), getY(), SIZE, SIZE);
    }

    @Override
    public boolean isTooltipAreaVisible() {
        return shown();
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
