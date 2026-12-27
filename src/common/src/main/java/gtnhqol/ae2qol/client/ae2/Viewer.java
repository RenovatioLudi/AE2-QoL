package gtnhqol.ae2qol.client.ae2;

import appeng.api.stacks.GenericStack;
import gtnhqol.ae2qol.AE2QoL;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.world.item.ItemStack;

/** Turns what the recipe viewer shows into AE2's stacks. */
final class Viewer {

    /** AE2's own converter, which lives in a different package in each AE2 jar; last, ours for an AE2 without one. */
    private static final String[] HELPERS = {
            "appeng.integration.modules.jei.GenericEntryStackHelper",
            "tamaized.ae2jeiintegration.integration.modules.jei.GenericEntryStackHelper",
            "appeng.client.integrations.jei.GenericEntryStackHelper",
            "gtnhqol.ae2qol.fabric.Ae2Transfer"};

    private static Method converter;
    private static boolean searched;

    private Viewer() {
    }

    static List<IRecipeSlotView> inputs(IRecipeSlotsView slots) {
        return slots.getSlotViews(RecipeIngredientRole.INPUT);
    }

    static List<GenericStack> alternatives(IRecipeSlotView slot) {
        return slot.getAllIngredients().map(ingredient -> stack(ingredient)).filter(Objects::nonNull).toList();
    }

    /** The alternative the viewer is showing right now, or null. */
    static GenericStack shown(IRecipeSlotView slot) {
        Optional<ITypedIngredient<?>> shown = slot.getDisplayedIngredient();
        return shown.isPresent() ? stack(shown.get()) : null;
    }

    static GenericStack stack(ITypedIngredient<?> ingredient) {
        Optional<ItemStack> item = ingredient.getItemStack();
        if (item.isPresent()) return GenericStack.fromItemStack(item.get());
        Method method = converter();
        if (method == null) return null;
        try {
            return (GenericStack) method.invoke(null, ingredient);
        } catch (ReflectiveOperationException e) {
            AE2QoL.LOGGER.warn("Could not convert a recipe ingredient", e);
            return null;
        }
    }

    private static Method converter() {
        if (!searched) {
            searched = true;
            for (String name : HELPERS) {
                try {
                    converter = Class.forName(name).getMethod("ingredientToStack", ITypedIngredient.class);
                    break;
                } catch (ReflectiveOperationException | LinkageError absent) {
                    // the next jar's name
                }
            }
        }
        return converter;
    }
}
