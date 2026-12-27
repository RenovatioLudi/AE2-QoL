package gtnhqol.ae2qol.jei;

import gtnhqol.ae2qol.AE2QoL;
import gtnhqol.ae2qol.client.Client;
import gtnhqol.ae2qol.client.Draw;
import gtnhqol.ae2qol.client.Hover;
import java.util.List;
import java.util.Optional;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.api.runtime.IRecipesGui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;
//#if <=1.21.1
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.resources.ResourceLocation;
//#else
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.resources.Identifier;
//#endif

/**
 * Keeps the viewer's runtime, for the recipe category ids the lists and /nee use, and tells the mod what the viewer
 * shows under the mouse.
 */
@JeiPlugin
public final class Ae2QoLJeiPlugin implements IModPlugin {

    private static IJeiRuntime runtime;
    private static Object lastRecipe;
    private static String lastCategory;

    //#if <=1.21.1
    @Override
    public ResourceLocation getPluginUid() {
        return AE2QoL.id("jei");
    }
    //#else
    @Override
    public Identifier getPluginUid() {
        return AE2QoL.id("jei");
    }
    //#endif

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        if (AE2QoL.ae2Loaded() && Client.platform != null) {
            Client.platform.registerTransfer(TransferProxies.wrap(registration));
        }
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        if (AE2QoL.ae2Loaded()) TreeJeiAreas.register(registration);
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime available) {
        runtime = available;
        Client.hover = hover(available);
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
        lastRecipe = null;
        lastCategory = null;
        Client.hover = null;
    }

    private static Hover hover(IJeiRuntime runtime) {
        return new Hover() {
            @Override
            public ItemStack overlayItem() {
                return overlaid(runtime);
            }

            @Override
            public ItemStack screenItem() {
                return onScreen(runtime).flatMap(ITypedIngredient::getItemStack).orElse(ItemStack.EMPTY);
            }

            @Override
            public Object hoveredIngredient() {
                return ingredient(runtime);
            }

            @Override
            public Object overlayIngredient() {
                return inOverlays(runtime);
            }

            @Override
            public boolean typing() {
                return runtime.getIngredientListOverlay().hasKeyboardFocus();
            }

            @Override
            public Screen recipeParent(Screen screen) {
                if (!(screen instanceof IRecipesGui)) return null;
                return runtime.getRecipesGui().getParentScreen().orElse(null);
            }
        };
    }

    /** What the item list or the bookmarks have under the mouse. */
    private static Optional<ITypedIngredient<?>> listed(IJeiRuntime runtime) {
        Optional<ITypedIngredient<?>> over = runtime.getIngredientListOverlay().getIngredientUnderMouse();
        return over.isPresent() ? over : runtime.getBookmarkOverlay().getIngredientUnderMouse();
    }

    /** What an open screen or a viewer's area on it has under the mouse. */
    private static Optional<ITypedIngredient<?>> onScreen(IJeiRuntime runtime) {
        Minecraft mc = Minecraft.getInstance();
        Screen screen = Draw.screen();
        if (screen == null) return Optional.empty();
        var w = mc.getWindow();
        //#if 26.4
        double mx = mc.mouseHandler.getScaledXPos(w);
        double my = mc.mouseHandler.getScaledYPos(w);
        //#else
        double mx = mc.mouseHandler.xpos() * w.getGuiScaledWidth() / w.getScreenWidth();
        double my = mc.mouseHandler.ypos() * w.getGuiScaledHeight() / w.getScreenHeight();
        //#endif
        return runtime.getScreenHelper().getClickableIngredientUnderMouse(screen, mx, my)
                .<ITypedIngredient<?>>map(c -> c.getTypedIngredient())
                .findFirst();
    }

    private static ItemStack overlaid(IJeiRuntime runtime) {
        Optional<ITypedIngredient<?>> over = listed(runtime);
        if (over.isPresent()) {
            ItemStack stack = over.flatMap(ITypedIngredient::getItemStack).orElse(ItemStack.EMPTY);
            if (!stack.isEmpty()) return stack;
        }
        return runtime.getRecipesGui().getIngredientUnderMouse(VanillaTypes.ITEM_STACK).orElse(ItemStack.EMPTY);
    }

    private static Object ingredient(IJeiRuntime runtime) {
        Object over = inOverlays(runtime);
        if (over != null) return over;
        return onScreen(runtime).map(typed -> (Object) typed.getIngredient()).orElse(null);
    }

    private static Object inOverlays(IJeiRuntime runtime) {
        Optional<ITypedIngredient<?>> over = listed(runtime);
        if (over.isPresent()) return over.get().getIngredient();
        for (IIngredientType<?> type : runtime.getIngredientManager().getRegisteredIngredientTypes()) {
            Optional<?> recipe = runtime.getRecipesGui().getIngredientUnderMouse(type);
            if (recipe.isPresent()) return recipe.get();
        }
        return null;
    }

    /** The id of the category the recipe is shown in, or an empty string. */
    public static String categoryOf(Object recipe) {
        if (runtime == null || recipe == null) return "";
        if (recipe == lastRecipe) return lastCategory;
        lastRecipe = recipe;
        lastCategory = "";
        try {
            IRecipeManager recipes = runtime.getRecipeManager();
            for (IRecipeCategory<?> category : recipes.createRecipeCategoryLookup().get().toList()) {
                var type = category.getRecipeType();
                if (type.getRecipeClass().isInstance(recipe) && holds(recipes, type, recipe)) {
                    lastCategory = String.valueOf(type.getUid());
                    break;
                }
            }
        } catch (RuntimeException | LinkageError e) {
            AE2QoL.LOGGER.warn("Could not look up a recipe's category", e);
        }
        return lastCategory;
    }

    /** Every recipe category id, or none when there is no recipe viewer running. */
    public static List<String> categories() {
        if (runtime == null) return List.of();
        return runtime.getRecipeManager().createRecipeCategoryLookup().get()
                .map(category -> String.valueOf(category.getRecipeType().getUid()))
                .sorted()
                .toList();
    }

    //#if <=1.21.1
    private static <T> boolean holds(IRecipeManager recipes, RecipeType<T> type, Object recipe) {
    //#else
    private static <T> boolean holds(IRecipeManager recipes, IRecipeType<T> type, Object recipe) {
    //#endif
        return recipes.createRecipeLookup(type).get().anyMatch(other -> other == recipe);
    }
}
