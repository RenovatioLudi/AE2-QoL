package gtnhqol.ae2qol.client.ae2;

import appeng.client.gui.implementations.InterfaceScreen;
import appeng.client.gui.implementations.PatternProviderScreen;
import appeng.client.gui.me.crafting.CraftConfirmScreen;
import appeng.client.gui.me.items.PatternEncodingTermScreen;
import gtnhqol.ae2qol.client.Draw;
import gtnhqol.ae2qol.client.tree.CraftTreeScreen;
import gtnhqol.ae2qol.client.tree.TreeButton;
import gtnhqol.ae2qol.mixin.ContainerScreenAccessor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;

/** What we add to AE2's screens. */
public final class Ae2Screens {

    private Ae2Screens() {
    }

    /** AE2's screens that hold patterns: GTNH's pattern terminal and interface, which holds them in 1.7.10. */
    public static boolean holdsPatterns(Screen screen) {
        return screen instanceof PatternEncodingTermScreen<?> || screen instanceof InterfaceScreen<?>
                || screen instanceof PatternProviderScreen<?>;
    }

    /** The button to add to a screen that has just been set up, or null. */
    public static AbstractWidget button(Screen screen) {
        if (screen instanceof PatternEncodingTermScreen<?> terminal) return new CombineButton(terminal);
        return screen instanceof CraftConfirmScreen confirm ? treeTab(confirm) : null;
    }

    /** GTNH's tab at the top right of the craft confirmation, which shows the plan as a tree. */
    private static AbstractWidget treeTab(CraftConfirmScreen confirm) {
        ContainerScreenAccessor access = (ContainerScreenAccessor) confirm;
        return TreeButton.tab(access.ae2qol$left() + access.ae2qol$imageWidth() - 25, access.ae2qol$top() - 4,
                () -> Draw.setScreen(new CraftTreeScreen(confirm.getMenu(), confirm)));
    }
}
