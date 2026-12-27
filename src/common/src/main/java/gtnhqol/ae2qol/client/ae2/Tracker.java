package gtnhqol.ae2qol.client.ae2;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.menu.me.common.GridInventoryEntry;
import appeng.menu.me.common.MEStorageMenu;
import gtnhqol.ae2qol.Config;
import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Which ingredients of a recipe are on hand, which the network can craft and how many are missing
 * (NotEnoughEnergistics utils/IngredientTracker and utils/Ingredient). Network storage is counted before the player's
 * slots.
 */
final class Tracker {

    /** One input slot of the recipe. */
    static final class Need {
        final IRecipeSlotView slot;
        final List<GenericStack> alternatives;
        private final boolean item;
        private final long defaultCount;
        private long required;
        private long current;
        /** The craftable network key that stands for this input, or null. */
        AEKey craftable;

        private Need(IRecipeSlotView slot, List<GenericStack> alternatives, long count) {
            this.slot = slot;
            this.alternatives = alternatives;
            this.item = alternatives.stream().allMatch(stack -> stack.what() instanceof AEItemKey);
            this.defaultCount = count;
            this.required = count;
        }

        long missing() {
            return required - current;
        }

        boolean present() {
            return missing() <= 0;
        }

        private boolean matches(AEKey key) {
            for (GenericStack alternative : alternatives) {
                if (Repo.same(alternative.what(), key)) return true;
            }
            return false;
        }

        private void add(long count) {
            current = Math.min(required, current + count);
        }
    }

    /** What the network holds of one key, counted down as inputs take from it. */
    private static final class Stock {
        final AEKey key;
        long amount;

        Stock(AEKey key, long amount) {
            this.key = key;
            this.amount = amount;
        }
    }

    final List<Need> needs = new ArrayList<>();
    private final MEStorageMenu menu;

    Tracker(MEStorageMenu menu, IRecipeSlotsView slots) {
        this.menu = menu;
        for (IRecipeSlotView slot : Viewer.inputs(slots)) {
            List<GenericStack> alternatives = Viewer.alternatives(slot);
            if (alternatives.isEmpty()) continue;
            GenericStack shown = Viewer.shown(slot);
            long count = shown != null ? shown.amount() : alternatives.get(0).amount();
            needs.add(new Need(slot, alternatives, count));
        }
        match();
    }

    /**
     * For a recipe NEI shows: one entry per input slot, the stacks it accepts. The needs keep the slots' order, with no
     * recipe viewer slot of their own.
     */
    Tracker(MEStorageMenu menu, List<List<GenericStack>> inputs) {
        this.menu = menu;
        for (List<GenericStack> alternatives : inputs) {
            needs.add(new Need(null, alternatives, alternatives.isEmpty() ? 0 : alternatives.get(0).amount()));
        }
        match();
    }

    private void match() {
        for (GridInventoryEntry entry : Repo.entries(menu)) {
            if (!entry.isCraftable()) continue;
            for (Need need : needs) {
                if (need.matches(entry.getWhat())) need.craftable = entry.getWhat();
            }
        }
        calculate();
    }

    /** Asks for this many crafts of the recipe at once and counts again. False when the amounts overflow. */
    boolean setCrafts(long crafts) {
        for (Need need : needs) {
            if (need.defaultCount != 0 && crafts > Long.MAX_VALUE / need.defaultCount) return false;
            need.required = need.defaultCount * crafts;
        }
        calculate();
        return true;
    }

    private void calculate() {
        boolean others = Config.get().helper.matchOnCraftableItems;
        List<Stock> storage = new ArrayList<>();
        for (GridInventoryEntry entry : Repo.entries(menu)) {
            boolean counts = !(entry.getWhat() instanceof AEItemKey) || others || entry.isCraftable();
            if (entry.getStoredAmount() > 0 && counts) storage.add(new Stock(entry.getWhat(), entry.getStoredAmount()));
        }
        for (Need need : needs) {
            need.current = 0;
            for (Stock stock : storage) {
                if (need.present()) break;
                if (stock.amount > 0 && need.matches(stock.key)) {
                    long used = Math.min(stock.amount, need.missing());
                    need.add(used);
                    stock.amount -= used;
                }
            }
        }
        List<ItemStack> inventory = inventory();
        for (int i = 0; i < needs.size(); i++) {
            for (ItemStack stack : inventory) take(stack, others);
        }
    }

    /** Copies of what the player can take out of the terminal's slots. */
    private List<ItemStack> inventory() {
        Player player = Minecraft.getInstance().player;
        List<ItemStack> stacks = new ArrayList<>();
        for (Slot slot : menu.slots) {
            if (slot.hasItem() && slot.mayPlace(slot.getItem()) && slot.mayPickup(player)) {
                stacks.add(slot.getItem().copy());
            }
        }
        return stacks;
    }

    private void take(ItemStack stack, boolean others) {
        for (Need need : needs) {
            if (!need.item || need.present() || stack.isEmpty()) continue;
            boolean found = others ? matches(need, stack)
                    : need.craftable instanceof AEItemKey key && key.matches(stack);
            if (found) {
                long used = Math.min(stack.getCount(), need.missing());
                need.add(used);
                stack.shrink((int) used);
                return;
            }
        }
    }

    private static boolean matches(Need need, ItemStack stack) {
        for (GenericStack alternative : need.alternatives) {
            if (alternative.what() instanceof AEItemKey key && Repo.same(key.toStack(), stack)) return true;
        }
        return false;
    }

    /** What has to be crafted: each craftable network key with the summed number missing. */
    List<GenericStack> toCraft() {
        List<GenericStack> out = new ArrayList<>();
        for (Need need : needs) {
            if (need.craftable == null || need.present()) continue;
            int at = 0;
            while (at < out.size() && !out.get(at).what().equals(need.craftable)) at++;
            if (at < out.size()) {
                out.set(at, new GenericStack(need.craftable, out.get(at).amount() + need.missing()));
            } else {
                out.add(new GenericStack(need.craftable, need.missing()));
            }
        }
        return out;
    }
}
