package gtnhqol.ae2qol.client.ae2;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.menu.me.common.GridInventoryEntry;
import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.menu.slot.FakeSlot;
import appeng.parts.encoding.EncodingMode;
import appeng.util.CraftingRecipeUtil;
import gtnhqol.ae2qol.AE2QoL;
import gtnhqol.ae2qol.Config;
import gtnhqol.ae2qol.client.Keys;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
//#if >=1.21.1
import net.minecraft.world.item.crafting.RecipeHolder;
//#endif

/**
 * GTNH's rules for what a recipe puts into a pattern (NotEnoughEnergistics nei/NEEPatternTerminalHandler). AE2 still
 * picks the default: what the network can craft, then what is not damaged, then what it stores most of.
 */
public final class Encoder {

    /** Mods whose chance outputs GTNH leaves out of patterns. */
    private static final Set<String> NO_CHANCE_OUTPUTS = Set.of("enderio", "thermal");

    /** What the viewer knows about a recipe beyond its stacks, as indices into the input and output lists. */
    record Facts(Set<Integer> unused, Set<Integer> chance) {
        static final Facts NONE = new Facts(Set.of(), Set.of());
    }

    /** One processing input, possibly several recipe slots merged. */
    private static final class Group {
        final List<GenericStack> alternatives;
        final IRecipeSlotView slot;

        Group(List<GenericStack> alternatives, IRecipeSlotView slot) {
            this.alternatives = new ArrayList<>(alternatives);
            this.slot = slot;
        }
    }

    private Encoder() {
    }

    /** Fills the processing pattern. */
    static void processing(PatternEncodingTermMenu menu, List<List<GenericStack>> inputs, List<GenericStack> outputs,
            IRecipeSlotsView slots, Supplier<String> category) {
        menu.setMode(EncodingMode.PROCESSING);
        Choices.clear();
        Config.Transfer config = Config.get().transfer;
        List<IRecipeSlotView> views = Viewer.inputs(slots);
        Facts facts = AE2QoL.neiLoaded() ? NeiCompat.facts(inputs, outputs) : Facts.NONE;

        List<Group> groups = new ArrayList<>();
        boolean merge = config.itemCombinationMode == Config.Combination.ENABLED
                || config.itemCombinationMode == Config.Combination.WHITELIST
                        && config.itemCombinationWhitelist.contains(category.get());
        for (int i = 0; i < inputs.size(); i++) {
            List<GenericStack> alternatives = inputs.get(i);
            if (alternatives.isEmpty()) continue;
            if (facts.unused().contains(i)) {
                if (!config.includeNonConsumableIngredients) continue;
                alternatives = alternatives.stream().map(stack -> new GenericStack(stack.what(), 1)).toList();
            }
            IRecipeSlotView view = i < views.size() ? views.get(i) : null;
            if (!merge || !join(groups, alternatives)) groups.add(new Group(alternatives, view));
        }

        Map<AEKey, Integer> priorities = priorities(menu);
        boolean shift = Keys.shift();
        List<GenericStack> encoded = new ArrayList<>();
        List<List<GenericStack>> choices = new ArrayList<>();
        for (Group group : groups) {
            GenericStack chosen = best(priorities, group.alternatives);
            if (shift) chosen = shown(group.slot, group.alternatives, chosen);
            chosen = fromPriorityMod(group.alternatives, chosen);
            GenericStack listed = firstListed(group.alternatives, category);
            if (listed != null) chosen = listed;
            if (blacklisted(chosen.what(), category)) continue;
            encoded.add(chosen);
            choices.add(group.alternatives);
        }
        fill(menu.getProcessingInputSlots(), encoded, choices);

        List<GenericStack> results = outputs;
        if (!facts.chance().isEmpty() && NO_CHANCE_OUTPUTS.contains(namespace(category.get()))) {
            results = new ArrayList<>();
            for (int i = 0; i < outputs.size(); i++) {
                if (!facts.chance().contains(i)) results.add(outputs.get(i));
            }
        }
        fill(menu.getProcessingOutputSlots(), results, null);
    }

    private static void fill(FakeSlot[] targets, List<GenericStack> stacks, List<List<GenericStack>> choices) {
        for (int i = 0; i < targets.length; i++) {
            boolean used = i < stacks.size();
            targets[i].setFilterTo(used ? GenericStack.wrapInItemStack(stacks.get(i)) : ItemStack.EMPTY);
            if (used && choices != null) Choices.put(targets[i], choices.get(i));
        }
    }

    /** Adds the counts to an input with the same choices in the same order, if no choice would pass a full stack. */
    private static boolean join(List<Group> groups, List<GenericStack> alternatives) {
        for (Group group : groups) {
            if (group.alternatives.size() != alternatives.size()) continue;
            boolean fits = true;
            for (int i = 0; i < alternatives.size() && fits; i++) {
                GenericStack held = group.alternatives.get(i);
                GenericStack added = alternatives.get(i);
                fits = held.what().equals(added.what()) && (!(held.what() instanceof AEItemKey key)
                        || held.amount() + added.amount() <= key.toStack().getMaxStackSize());
            }
            if (!fits) continue;
            for (int i = 0; i < alternatives.size(); i++) {
                GenericStack held = group.alternatives.get(i);
                group.alternatives.set(i, new GenericStack(held.what(), held.amount() + alternatives.get(i).amount()));
            }
            return true;
        }
        return false;
    }

    /** AE2's own order of preference, with the player's inventory behind everything in the network. */
    private static Map<AEKey, Integer> priorities(PatternEncodingTermMenu menu) {
        List<GridInventoryEntry> entries = new ArrayList<>(Repo.entries(menu));
        entries.sort(Comparator.comparing(GridInventoryEntry::isCraftable)
                .thenComparing(entry -> !(entry.getWhat() instanceof AEItemKey key) || !key.isDamaged())
                .thenComparing(GridInventoryEntry::getStoredAmount));
        Map<AEKey, Integer> priorities = new HashMap<>();
        for (int i = 0; i < entries.size(); i++) priorities.put(entries.get(i).getWhat(), i);
        //#if <=1.21.1
        for (ItemStack stack : Minecraft.getInstance().player.getInventory().items) {
        //#else
        for (ItemStack stack : Minecraft.getInstance().player.getInventory().getNonEquipmentItems()) {
        //#endif
            AEItemKey key = AEItemKey.of(stack);
            if (key != null) priorities.putIfAbsent(key, -1);
        }
        return priorities;
    }

    private static GenericStack best(Map<AEKey, Integer> priorities, List<GenericStack> alternatives) {
        GenericStack best = alternatives.get(0);
        int score = priorities.getOrDefault(best.what(), Integer.MIN_VALUE);
        for (GenericStack stack : alternatives) {
            int next = priorities.getOrDefault(stack.what(), Integer.MIN_VALUE);
            if (next > score) {
                best = stack;
                score = next;
            }
        }
        return best;
    }

    private static GenericStack shown(IRecipeSlotView slot, List<GenericStack> alternatives, GenericStack otherwise) {
        GenericStack shown = slot == null ? null : Viewer.shown(slot);
        if (shown == null) return otherwise;
        int at = Choices.indexOf(alternatives, shown);
        return at < 0 ? otherwise : alternatives.get(at);
    }

    private static GenericStack fromPriorityMod(List<GenericStack> alternatives, GenericStack otherwise) {
        for (String mod : Config.get().transfer.transformPriorityModList) {
            for (GenericStack stack : alternatives) {
                if (namespace(id(stack.what())).equals(mod)) return stack;
            }
        }
        return otherwise;
    }

    private static GenericStack firstListed(List<GenericStack> alternatives, Supplier<String> category) {
        for (GenericStack stack : alternatives) {
            for (Config.Entry entry : Config.get().transfer.transformItemPriorityList) {
                if (entry.matches(id(stack.what()), entry.category == null ? null : category.get())) return stack;
            }
        }
        return null;
    }

    private static boolean blacklisted(AEKey key, Supplier<String> category) {
        for (Config.Entry entry : Config.get().transfer.transformItemBlacklist) {
            if (entry.matches(id(key), entry.category == null ? null : category.get())) return true;
        }
        return false;
    }

    private static String id(AEKey key) {
        return String.valueOf(key.getId());
    }

    private static String namespace(String id) {
        int colon = id == null ? -1 : id.indexOf(':');
        return colon < 0 ? "" : id.substring(0, colon);
    }

    /**
     * After AE2 has filled the crafting grid, puts the ingredients the rules prefer in their place and remembers every
     * slot's choices. Smithing and stonecutting are AE2's alone.
     */
    static void crafting(PatternEncodingTermMenu menu, Object recipeBase, IRecipeSlotsView slots) {
        Choices.clear();
        // not menu.getMode(): on the client setMode only asks the server, so it still says the old mode here
        Recipe<?> recipe = recipe(recipeBase);
        if (recipe != null && (recipe.getType() == RecipeType.STONECUTTING || recipe.getType() == RecipeType.SMITHING)) {
            return;
        }
        FakeSlot[] grid = menu.getCraftingGridSlots();
        List<IRecipeSlotView> views = new ArrayList<>();
        List<Integer> positions = positions(recipeBase);
        if (positions == null) {
            List<IRecipeSlotView> all = slots.getSlotViews();
            positions = new ArrayList<>();
            for (int i = 0; i < Math.min(all.size(), grid.length); i++) {
                positions.add(i);
                views.add(all.get(i));
            }
        } else {
            for (IRecipeSlotView view : Viewer.inputs(slots)) {
                if (!view.isEmpty()) views.add(view);
            }
        }
        boolean shift = Keys.shift();
        for (int i = 0; i < Math.min(positions.size(), views.size()); i++) {
            int position = positions.get(i);
            List<GenericStack> alternatives = Viewer.alternatives(views.get(i)).stream()
                    .filter(stack -> stack.what() instanceof AEItemKey)
                    .map(stack -> new GenericStack(stack.what(), 1))
                    .toList();
            if (alternatives.isEmpty() || position >= grid.length) continue;
            GenericStack chosen = shift ? shown(views.get(i), alternatives, null) : null;
            chosen = fromPriorityMod(alternatives, chosen);
            GenericStack listed = lastListed(alternatives);
            if (listed != null) chosen = listed;
            if (chosen != null && chosen.what() instanceof AEItemKey key) grid[position].setFilterTo(key.toStack());
            Choices.put(grid[position], alternatives);
        }
    }

    private static GenericStack lastListed(List<GenericStack> alternatives) {
        GenericStack listed = null;
        for (GenericStack stack : alternatives) {
            for (Config.Entry entry : Config.get().transfer.transformItemPriorityList) {
                if (id(stack.what()).equals(entry.modid + ":" + entry.name)) listed = stack;
            }
        }
        return listed;
    }

    private static Recipe<?> recipe(Object base) {
        //#if 1.20.1
        return base instanceof Recipe<?> recipe ? recipe : null;
        //#else
        return base instanceof RecipeHolder<?> holder ? holder.value() : null;
        //#endif
    }

    /** The grid positions AE2 puts the recipe's ingredients in, or null when there is no crafting recipe to ask. */
    private static List<Integer> positions(Object recipeBase) {
        Recipe<?> recipe = recipe(recipeBase);
        if (recipe == null) return null;
        var matrix = CraftingRecipeUtil.ensure3by3CraftingMatrix(recipe);
        List<Integer> positions = new ArrayList<>();
        for (int i = 0; i < matrix.size(); i++) {
            //#if <=1.21.1
            Ingredient ingredient = matrix.get(i);
            if (!ingredient.isEmpty()) positions.add(i);
            //#else
            if (matrix.get(i).isPresent()) positions.add(i);
            //#endif
        }
        return positions;
    }
}
