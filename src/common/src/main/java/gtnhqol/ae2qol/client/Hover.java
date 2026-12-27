package gtnhqol.ae2qol.client;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

/**
 * What the recipe viewer shows under the mouse (JEI's API, which NEI Rewrite serves too), filled in by the JEI plugin
 * when a viewer is installed.
 */
public interface Hover {

    /**
     * The item under the mouse in the item list, the bookmarks or a recipe view; empty when there is none. These are
     * drawn over the screen (NEI Rewrite's recipe window covers slots), so they come before the slot under the mouse.
     */
    ItemStack overlayItem();

    /** The item an open screen shows under the mouse, outside its slots; empty when there is none. */
    ItemStack screenItem();

    /** The viewer's own ingredient object under the mouse (a fluid, for one), or null. */
    Object hoveredIngredient();

    /** As {@link #hoveredIngredient}, from the item list, the bookmarks and recipe views only. */
    Object overlayIngredient();

    /** True while the viewer's search box has the keyboard. */
    boolean typing();

    /** The screen a recipe screen was opened from, or null when {@code screen} is not a recipe screen. */
    Screen recipeParent(Screen screen);
}
