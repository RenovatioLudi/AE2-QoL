package gtnhqol.ae2qol.client;

import gtnhqol.ae2qol.AE2QoL;
import gtnhqol.ae2qol.Net;
import gtnhqol.ae2qol.client.ae2.Ae2Screens;
import gtnhqol.ae2qol.client.ae2.AmountTooltips;
import gtnhqol.ae2qol.client.ae2.Choices;
import gtnhqol.ae2qol.client.ae2.CraftHelp;
import gtnhqol.ae2qol.client.ae2.NeiCompat;
import gtnhqol.ae2qol.client.ae2.NeiMarks;
import gtnhqol.ae2qol.client.ae2.PatternScreen;
import gtnhqol.ae2qol.client.ae2.TerminalSearch;
import gtnhqol.ae2qol.client.tree.CraftTrees;
import gtnhqol.ae2qol.jei.Ae2QoLJeiPlugin;
import gtnhqol.ae2qol.mixin.ContainerScreenAccessor;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The client side, as the loaders drive it. Classes that name AE2 or a recipe viewer are only reached once those are
 * known to be there.
 */
public final class Client {

    public static ClientPlatform platform;
    /** Set by the JEI plugin while a recipe viewer is running. */
    public static Hover hover;

    private static boolean ae2;
    private static boolean viewer;
    private static Screen lastScreen;

    private Client() {
    }

    /** Once, after the common setup. */
    public static void init(ClientPlatform loader) {
        platform = loader;
        ae2 = AE2QoL.ae2Loaded();
        viewer = AE2QoL.neiLoaded() || AE2QoL.platform.isLoaded("jei");
        if (ae2 && AE2QoL.neiLoaded()) NeiCompat.register();
    }

    public static void tick() {
        if (!ae2) return;
        if (viewer) CraftHelp.tick();
        Screen screen = Draw.screen();
        if (screen != lastScreen) {
            lastScreen = screen;
            if (TerminalSearch.isTerminal(screen)) AmountTooltips.terminalOpened();
        }
        TerminalSearch.tick();
        AmountTooltips.flush();
    }

    public static void leftWorld() {
        if (!ae2) return;
        Choices.clear();
        if (viewer) CraftHelp.reset();
        if (AE2QoL.neiLoaded()) NeiMarks.reset();
        TerminalSearch.reset();
        AmountTooltips.reset();
        CraftTrees.clear();
        lastScreen = null;
    }

    /** A message from the server. */
    public static void receive(byte[] data) {
        if (!ae2) return;
        Minecraft mc = Minecraft.getInstance();
        FriendlyByteBuf in = Net.read(data, mc.level == null ? RegistryAccess.EMPTY : mc.level.registryAccess());
        int type = in.readByte();
        if (type == Net.AE_RESULT) AmountTooltips.receive(in);
        else if (type == Net.TOOLTIP_STATE) AmountTooltips.serverAllows(in.readBoolean());
        else if (type == Net.CRAFT_TREE) CraftTrees.receive(in);
    }

    /** The lines we add to an item's tooltip. */
    public static void tooltip(ItemStack stack, List<Component> lines) {
        if (ae2) AmountTooltips.item(stack, lines);
    }

    /** The lines we add to the tooltip of a fluid in the recipe viewer. */
    public static void fluidTooltip(List<Component> lines) {
        if (ae2) AmountTooltips.fluid(lines);
    }

    //#if <=1.21.1
    /** Before a screen sees a key; true when it is used up. */
    public static boolean keyPressed(Screen screen, int key, int scan) {
        return ae2 && Keys.search.matches(key, scan) && !typing(screen) && TerminalSearch.press(screen);
    }

    /** Before a screen sees a mouse button; true when it is used up. */
    public static boolean mousePressed(Screen screen, int button) {
        return ae2 && Keys.search.matchesMouse(button) && !typing(screen) && TerminalSearch.press(screen);
    }
    //#else
    /** Before a screen sees a key; true when it is used up. */
    public static boolean keyPressed(Screen screen, net.minecraft.client.input.KeyEvent event) {
        return ae2 && Keys.search.matches(event) && !typing(screen) && TerminalSearch.press(screen);
    }

    /** Before a screen sees a mouse button; true when it is used up. */
    public static boolean mousePressed(Screen screen, net.minecraft.client.input.MouseButtonEvent event) {
        return ae2 && Keys.search.matchesMouse(event) && !typing(screen) && TerminalSearch.press(screen);
    }
    //#endif

    private static boolean typing(Screen screen) {
        return screen.getFocused() instanceof EditBox box && box.isFocused() || hover != null && hover.typing();
    }

    /** The slot under the mouse on a container screen, or null. */
    public static Slot slotUnderMouse(Screen screen) {
        if (!(screen instanceof AbstractContainerScreen<?> container)) return null;
        //#if <=26.3
        return ((ContainerScreenAccessor) container).ae2qol$hoveredSlot();
        //#else
        var widget = ((ContainerScreenAccessor) container).ae2qol$hoveredSlotWidget();
        return widget == null ? null : widget.slot();
        //#endif
    }

    /** The item under the mouse: the recipe viewer's, or a slot's. */
    public static ItemStack hovered(Screen screen) {
        ItemStack over = hover == null ? ItemStack.EMPTY : hover.overlayItem();
        if (!over.isEmpty()) return over;
        Slot slot = slotUnderMouse(screen);
        if (slot != null && slot.hasItem()) return slot.getItem();
        return hover == null ? ItemStack.EMPTY : hover.screenItem();
    }

    /** A wheel step; true when a pattern slot took it. */
    public static boolean scroll(double x, double y) {
        return ae2 && PatternScreen.scroll(x, y);
    }

    /** The craft amount screen's next button; true when we took it over. */
    public static boolean amountConfirmed(int amount) {
        return ae2 && viewer && CraftHelp.amountConfirmed(amount);
    }

    /** Every recipe category id, or none without a recipe viewer. */
    static List<String> categories() {
        return viewer ? Ae2QoLJeiPlugin.categories() : List.of();
    }

    /** Whether the screen holds patterns, where the wheel is not a way to move items. */
    public static boolean holdsPatterns(Screen screen) {
        return ae2 && Ae2Screens.holdsPatterns(screen);
    }

    /** The button to add to a screen that has just been set up, or null. */
    public static AbstractWidget button(Screen screen) {
        return ae2 ? Ae2Screens.button(screen) : null;
    }
}
