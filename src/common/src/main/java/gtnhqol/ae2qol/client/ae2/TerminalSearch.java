package gtnhqol.ae2qol.client.ae2;

import gtnhqol.ae2qol.AE2QoL;
import gtnhqol.ae2qol.Config;
import gtnhqol.ae2qol.client.Client;
import gtnhqol.ae2qol.client.Draw;
import java.lang.reflect.Field;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

/**
 * The key that puts the hovered item's name into an ME terminal's search box (InventoryBogoSorter's
 * Ae2TerminalSearchAdapter), also from a recipe screen opened from the terminal.
 */
public final class TerminalSearch {

    private static final String TERMINAL = "appeng.client.gui.me.common.MEStorageScreen";

    private static Screen pendingScreen;
    private static String pendingText;

    private TerminalSearch() {
    }

    public static boolean isTerminal(Screen screen) {
        if (screen == null) return false;
        for (Class<?> type = screen.getClass(); type != null; type = type.getSuperclass()) {
            if (type.getName().equals(TERMINAL)) return true;
        }
        return false;
    }

    /** The terminal itself, or the terminal the recipe screen was opened from. */
    private static Screen terminalOf(Screen screen) {
        if (isTerminal(screen)) return screen;
        Screen parent = Client.hover == null || screen == null ? null : Client.hover.recipeParent(screen);
        return isTerminal(parent) ? parent : null;
    }

    static boolean isTerminalContext(Screen screen) {
        return terminalOf(screen) != null;
    }

    private static EditBox searchBox(Screen terminal) {
        for (Class<?> type = terminal.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField("searchField");
                field.setAccessible(true);
                return field.get(terminal) instanceof EditBox box ? box : null;
            } catch (NoSuchFieldException ignored) {
                // declared further up
            } catch (ReflectiveOperationException | RuntimeException e) {
                AE2QoL.LOGGER.debug("Could not reach the terminal's search box", e);
                return null;
            }
        }
        return null;
    }

    public static boolean press(Screen screen) {
        if (!Config.get().ae2Integration.enableTerminalHoverSearch) return false;
        Screen terminal = terminalOf(screen);
        if (terminal == null) return false;
        EditBox box = searchBox(terminal);
        if (box == null || box.isFocused()) return false;
        ItemStack hovered = Client.hovered(screen);
        if (hovered.isEmpty()) return false;
        // AE2 reads these first characters as search kinds, and | as "or"
        String text = hovered.getHoverName().getString().replace('|', ' ').replaceFirst("^[@$#*\\s]+", "").trim();
        if (text.isEmpty()) return false;
        if (screen == terminal) {
            box.setValue(text);
            // NEI's recipe window lies over the terminal: leave it, as the key does in GTNH
            if (AE2QoL.neiLoaded()) NeiCompat.closeRecipes();
        } else {
            pendingScreen = terminal;
            pendingText = text;
            open(terminal);
        }
        return true;
    }

    private static void open(Screen screen) {
        //#if <=26.1.2
        Minecraft.getInstance().setScreen(screen);
        //#else
        Minecraft.getInstance().gui.setScreen(screen);
        //#endif
    }

    /** The tick after the terminal came back. */
    public static void tick() {
        if (pendingScreen == null) return;
        if (Draw.screen() == pendingScreen) {
            EditBox box = searchBox(pendingScreen);
            if (box != null) box.setValue(pendingText);
        }
        reset();
    }

    public static void reset() {
        pendingScreen = null;
        pendingText = null;
    }
}
