package gtnhqol.ae2qol.fabric;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.core.localization.ItemModText;
import appeng.integration.modules.itemlists.CraftingHelper;
import appeng.integration.modules.itemlists.EncodingHelper;
import appeng.integration.modules.itemlists.TransferHelper;
import appeng.menu.me.common.GridInventoryEntry;
import appeng.menu.me.items.CraftingTermMenu;
import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.menu.me.items.WirelessCraftingTermMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.fabric.ingredients.fluids.IJeiFluidIngredient;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.transfer.IUniversalRecipeTransferHandler;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.runtime.IIngredientVisibility;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;

/**
 * The "+" of AE2's pattern and crafting terminals. AE2 Fabricated brings no JEI support for Minecraft 1.21.1, so this
 * does what the "AE2 JEI Integration" mod (LGPL-3.0, by Tamaized and mezz) does for NeoForge there, through AE2's own
 * helpers. Our rules, marks and crafting help wrap these handlers as they wrap AE2's elsewhere.
 */
public final class Ae2Transfer {

    /** Where AE2 or an add-on would keep JEI support of its own; ours steps aside for any of them. */
    private static final String[] OTHERS = {
            "appeng/integration/modules/jei/JEIPlugin.class",
            "appeng/client/integrations/jei/JEIPlugin.class",
            "tamaized/ae2jeiintegration/integration/modules/jei/JEIPlugin.class"};

    private Ae2Transfer() {
    }

    static void register(IRecipeTransferRegistration registration) {
        for (String other : OTHERS) {
            if (Ae2Transfer.class.getClassLoader().getResource(other) != null) return;
        }
        IRecipeTransferHandlerHelper helper = registration.getTransferHelper();
        registration.addRecipeTransferHandler(
                new Crafting<>(CraftingTermMenu.class, CraftingTermMenu.TYPE, helper), RecipeTypes.CRAFTING);
        registration.addRecipeTransferHandler(
                new Crafting<>(WirelessCraftingTermMenu.class, WirelessCraftingTermMenu.TYPE, helper),
                RecipeTypes.CRAFTING);
        registration.addUniversalRecipeTransferHandler(
                new Encoding(helper, registration.getJeiHelpers().getIngredientVisibility()));
    }

    /** What the viewer shows, as AE2's stack, or null. Fluid amounts are droplets on both sides. */
    public static GenericStack ingredientToStack(ITypedIngredient<?> ingredient) {
        Object shown = ingredient.getIngredient();
        if (shown instanceof ItemStack item) return GenericStack.fromItemStack(item);
        if (shown instanceof IJeiFluidIngredient fluid) {
            FluidVariant variant = fluid.getFluidVariant();
            return variant.isBlank() ? null : new GenericStack(AEFluidKey.of(variant), fluid.getAmount());
        }
        return null;
    }

    private static Stream<GenericStack> stacks(IRecipeSlotView slot) {
        return slot.getAllIngredients().map(ingredient -> ingredientToStack(ingredient)).filter(Objects::nonNull);
    }

    /** The crafting terminal: AE2 fills its grid from the network and the inventory. */
    private record Crafting<T extends CraftingTermMenu>(Class<T> menu, MenuType<T> type,
            IRecipeTransferHandlerHelper helper) implements IRecipeTransferHandler<T, RecipeHolder<CraftingRecipe>> {

        @Override
        public Class<? extends T> getContainerClass() {
            return menu;
        }

        @Override
        public Optional<MenuType<T>> getMenuType() {
            return Optional.of(type);
        }

        @Override
        public RecipeType<RecipeHolder<CraftingRecipe>> getRecipeType() {
            return RecipeTypes.CRAFTING;
        }

        @Override
        public IRecipeTransferError transferRecipe(T container, RecipeHolder<CraftingRecipe> holder,
                IRecipeSlotsView slots, Player player, boolean maxTransfer, boolean doTransfer) {
            CraftingRecipe recipe = holder.value();
            if (recipe.getType() != net.minecraft.world.item.crafting.RecipeType.CRAFTING) {
                return helper.createInternalError();
            }
            if (recipe.getIngredients().isEmpty()) {
                return helper.createUserErrorWithTooltip(ItemModText.INCOMPATIBLE_RECIPE.text());
            }
            if (!recipe.canCraftInDimensions(3, 3)) {
                return helper.createUserErrorWithTooltip(ItemModText.RECIPE_TOO_LARGE.text());
            }
            boolean craftMissing = Screen.hasControlDown();
            var ingredients = helper.getGuiSlotIndexToIngredientMap(holder);
            CraftingTermMenu.MissingIngredientSlots missing = container.findMissingIngredients(ingredients);
            if (missing.missingSlots().size() == ingredients.size()) {
                List<IRecipeSlotView> inputs = slots.getSlotViews(RecipeIngredientRole.INPUT);
                return helper.createUserErrorForMissingSlots(ItemModText.NO_ITEMS.text(),
                        missing.missingSlots().stream().filter(i -> i < inputs.size()).map(inputs::get).toList());
            }
            if (doTransfer) {
                CraftingHelper.performTransfer(container, holder.id(), recipe, craftMissing);
                return null;
            }
            return missing.totalSize() == 0 ? null : new Missing(missing, craftMissing);
        }
    }

    /** Some of the grid is missing or can be crafted: AE2's button colour and tooltip. */
    private record Missing(CraftingTermMenu.MissingIngredientSlots slots, boolean craftMissing)
            implements IRecipeTransferError {

        @Override
        public Type getType() {
            return Type.COSMETIC;
        }

        @Override
        public int getButtonHighlightColor() {
            return slots.anyMissing() ? 0x80FFA500 : 0x804545FF;
        }

        @Override
        public int getMissingCountHint() {
            return slots.missingSlots().size();
        }

        @Override
        public void getTooltip(ITooltipBuilder tooltip) {
            tooltip.addAll(TransferHelper.createCraftingTooltip(slots, craftMissing, true));
        }
    }

    /** The pattern encoding terminal: any recipe of the viewer becomes a pattern. */
    private record Encoding(IRecipeTransferHandlerHelper helper, IIngredientVisibility visibility)
            implements IUniversalRecipeTransferHandler<PatternEncodingTermMenu> {

        @Override
        public Class<? extends PatternEncodingTermMenu> getContainerClass() {
            return PatternEncodingTermMenu.class;
        }

        @Override
        public Optional<MenuType<PatternEncodingTermMenu>> getMenuType() {
            return Optional.of(PatternEncodingTermMenu.TYPE);
        }

        @Override
        public IRecipeTransferError transferRecipe(PatternEncodingTermMenu menu, Object shown, IRecipeSlotsView slots,
                Player player, boolean maxTransfer, boolean doTransfer) {
            RecipeHolder<?> holder = shown instanceof RecipeHolder<?> found ? found : null;
            Recipe<?> recipe = holder == null ? null : holder.value();
            boolean crafting = EncodingHelper.isSupportedCraftingRecipe(recipe);
            if (crafting && !recipe.canCraftInDimensions(3, 3)) {
                return helper.createUserErrorWithTooltip(ItemModText.RECIPE_TOO_LARGE.text());
            }
            if (!doTransfer) return new Craftable(craftable(menu, slots));
            if (crafting) {
                List<IRecipeSlotView> views = slots.getSlotViews();
                List<List<GenericStack>> grid = new ArrayList<>(9);
                for (int i = 0; i < 9; i++) {
                    grid.add(i >= views.size() ? List.of() : views.get(i).getIngredients(VanillaTypes.ITEM_STACK)
                            .map(GenericStack::fromItemStack).filter(Objects::nonNull).toList());
                }
                EncodingHelper.encodeCraftingRecipe(menu, holder, grid,
                        stack -> visibility.isIngredientVisible(VanillaTypes.ITEM_STACK, stack));
            } else {
                EncodingHelper.encodeProcessingRecipe(menu,
                        slots.getSlotViews(RecipeIngredientRole.INPUT).stream()
                                .map(view -> stacks(view).toList()).toList(),
                        slots.getSlotViews(RecipeIngredientRole.OUTPUT).stream()
                                .flatMap(view -> stacks(view).limit(1)).toList());
            }
            return null;
        }

        private static boolean craftable(PatternEncodingTermMenu menu, IRecipeSlotsView slots) {
            var repo = menu.getClientRepo();
            if (repo == null) return false;
            Set<AEKey> keys = repo.getAllEntries().stream().filter(GridInventoryEntry::isCraftable)
                    .map(GridInventoryEntry::getWhat).collect(Collectors.toSet());
            return slots.getSlotViews(RecipeIngredientRole.INPUT).stream()
                    .anyMatch(view -> stacks(view).anyMatch(stack -> keys.contains(stack.what())));
        }
    }

    /** AE2's tooltip on a pattern terminal's "+". */
    private record Craftable(boolean any) implements IRecipeTransferError {

        @Override
        public Type getType() {
            return Type.COSMETIC;
        }

        @Override
        public void getTooltip(ITooltipBuilder tooltip) {
            tooltip.addAll(TransferHelper.createEncodingTooltip(any, true));
        }
    }
}
