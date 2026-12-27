package gtnhqol.ae2qol.client.ae2;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.menu.me.common.GridInventoryEntry;
import appeng.menu.me.common.IClientRepo;
import appeng.menu.me.common.MEStorageMenu;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/** What the client knows about the network behind an open terminal. */
final class Repo {

    private Repo() {
    }

    /** The network's entries; none when the terminal has no network or no power. */
    static List<GridInventoryEntry> entries(MEStorageMenu menu) {
        IClientRepo repo = menu.getClientRepo();
        if (repo == null || !connected(menu)) return List.of();
        return repo.getAllEntries().stream().filter(entry -> entry.getWhat() != null).toList();
    }

    private static boolean connected(MEStorageMenu menu) {
        //#if 1.20.1
        return menu.isPowered();
        //#else
        return menu.getLinkStatus().connected();
        //#endif
    }

    /** The craftable entry of exactly this key, data included as in GTNH's isSameType, or null. */
    static GridInventoryEntry craftable(MEStorageMenu menu, AEKey key) {
        for (GridInventoryEntry entry : entries(menu)) {
            if (entry.isCraftable() && entry.getWhat().equals(key)) return entry;
        }
        return null;
    }

    /** The entry of exactly this key, stored or craftable, or null. */
    static GridInventoryEntry entry(MEStorageMenu menu, AEKey key) {
        GridInventoryEntry craftable = craftable(menu, key);
        if (craftable != null) return craftable;
        for (GridInventoryEntry entry : entries(menu)) {
            if (entry.getWhat().equals(key)) return entry;
        }
        return null;
    }

    /** NEI's comparison: the same item with the same damage, whatever else is on the stack. */
    static boolean same(AEKey a, AEKey b) {
        if (a instanceof AEItemKey x && b instanceof AEItemKey y) return same(x.toStack(), y.toStack());
        return a != null && a.equals(b);
    }

    static boolean same(ItemStack a, ItemStack b) {
        return a.getItem() == b.getItem() && a.getDamageValue() == b.getDamageValue();
    }

    /**
     * The stricter comparison for a slot's choices: the item and its data (potions and enchanted books differ), a
     * tool's wear aside (NEI's areStacksSameTypeWithNBT, which NotEnoughEnergistics uses for them).
     */
    static boolean sameData(AEKey a, AEKey b) {
        if (!(a instanceof AEItemKey x && b instanceof AEItemKey y)) return a != null && a.equals(b);
        ItemStack first = x.toStack();
        ItemStack second = y.toStack();
        if (first.isDamageableItem() && second.isDamageableItem()) {
            first.setDamageValue(0);
            second.setDamageValue(0);
        }
        //#if 1.20.1
        return ItemStack.isSameItemSameTags(first, second);
        //#else
        return ItemStack.isSameItemSameComponents(first, second);
        //#endif
    }
}
