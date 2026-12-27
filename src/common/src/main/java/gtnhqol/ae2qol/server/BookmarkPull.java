package gtnhqol.ae2qol.server;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.StorageHelper;
import appeng.menu.me.common.MEStorageMenu;
import gtnhqol.ae2qol.Net;
import gtnhqol.ae2qol.mixin.MEStorageMenuAccessor;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * NEI bookmarks pulling items out of an ME terminal (NotEnoughEnergistics network/packet/PacketNEIBookmark): per item at
 * most what fits in the inventory, extracted with power; what does not fit goes back into the network, or is dropped at
 * the player if the network refuses it.
 */
final class BookmarkPull {

    private BookmarkPull() {
    }

    static void handle(ServerPlayer player, FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > Net.MAX_PULL || !(player.containerMenu instanceof MEStorageMenu menu)) return;
        MEStorageMenuAccessor access = (MEStorageMenuAccessor) menu;
        for (int i = 0; i < count; i++) {
            ItemStack wanted = Net.readStack(buf);
            int amount = buf.readVarInt();
            if (wanted.isEmpty() || amount <= 0 || !access.ae2qol$canInteractWithGrid()) continue;
            AEItemKey key = AEItemKey.of(wanted);
            if (key == null) continue;
            long request = Math.min(amount, room(player.getInventory(), wanted));
            if (request <= 0) continue;
            IActionSource source = IActionSource.ofPlayer(player);
            long got = StorageHelper.poweredExtraction(access.ae2qol$energy(), access.ae2qol$storage(), key,
                    request, source);
            if (got > 0) give(player, access, key, got, source);
        }
        player.containerMenu.broadcastChanges();
    }

    /** How many of this item the player's 36 inventory slots can still take. */
    private static long room(Inventory inventory, ItemStack stack) {
        long room = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack held = inventory.getItem(slot);
            if (held.isEmpty()) {
                room += stack.getMaxStackSize();
            //#if 1.20.1
            } else if (ItemStack.isSameItemSameTags(held, stack)) {
            //#else
            } else if (ItemStack.isSameItemSameComponents(held, stack)) {
            //#endif
                room += Math.max(0, held.getMaxStackSize() - held.getCount());
            }
        }
        return room;
    }

    private static void give(ServerPlayer player, MEStorageMenuAccessor access, AEItemKey key, long amount,
            IActionSource source) {
        long left = amount;
        while (left > 0) {
            ItemStack stack = key.toStack((int) Math.min(left, key.toStack().getMaxStackSize()));
            int size = stack.getCount();
            player.getInventory().add(stack);
            int rest = stack.getCount();
            left -= size - rest;
            if (rest > 0) break;
        }
        if (left <= 0) return;
        long stored = StorageHelper.poweredInsert(access.ae2qol$energy(), access.ae2qol$storage(), key, left,
                source, Actionable.MODULATE);
        left -= stored;
        while (left > 0) {
            ItemStack stack = key.toStack((int) Math.min(left, key.toStack().getMaxStackSize()));
            left -= stack.getCount();
            //#if <=26.2
            player.drop(stack, false);
            //#else
            player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
            //#endif
        }
    }
}
