package gtnhqol.ae2qol.client.ae2;

import appeng.api.stacks.GenericStack;
import appeng.menu.me.common.MEStorageMenu;
import appeng.menu.me.items.CraftingTermMenu;
import appeng.menu.me.items.PatternEncodingTermMenu;
import gtnhqol.ae2qol.jei.Ae2QoLJeiPlugin;
import java.util.List;
import java.util.function.Supplier;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;

/**
 * Sits around AE2's recipe transfer handlers: the crafting help keys take over a click, AE2's own placing runs with our
 * rules applied from inside it, and the mouse over "+" shows our marks.
 */
public final class Transfer {

    /** The transfer AE2 is running right now, which its encoding helper does not get handed. */
    private record Running(PatternEncodingTermMenu menu, Object recipe, IRecipeSlotsView slots) {
    }

    private static Running running;

    private Transfer() {
    }

    public static IRecipeTransferError transfer(Object container, Object recipe, IRecipeSlotsView slots,
            boolean doTransfer, Supplier<Object> original) {
        if (!(container instanceof PatternEncodingTermMenu) && !(container instanceof CraftingTermMenu)) {
            return (IRecipeTransferError) original.get();
        }
        MEStorageMenu menu = (MEStorageMenu) container;
        if (!doTransfer) return Marks.wrap(menu, slots, (IRecipeTransferError) original.get());
        if (CraftHelp.handle(menu, slots)) return null;
        Running before = running;
        running = menu instanceof PatternEncodingTermMenu pattern ? new Running(pattern, recipe, slots) : null;
        try {
            return (IRecipeTransferError) original.get();
        } finally {
            running = before;
        }
    }

    /**
     * From AE2's encodeProcessingRecipe: fills the pattern by our rules instead and returns true, when this is a
     * transfer we are inside.
     */
    public static boolean processing(Object menu, List<List<GenericStack>> inputs, List<GenericStack> outputs) {
        Running current = running;
        if (current == null || current.menu() != menu) return false;
        Encoder.processing(current.menu(), inputs, outputs, current.slots(),
                () -> Ae2QoLJeiPlugin.categoryOf(current.recipe()));
        return true;
    }

    /** From the end of AE2's encodeCraftingRecipe. */
    public static void crafting() {
        Running current = running;
        if (current != null) Encoder.crafting(current.menu(), current.recipe(), current.slots());
    }
}
