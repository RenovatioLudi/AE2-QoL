package gtnhqol.ae2qol.server;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.menu.me.common.MEStorageMenu;
import appeng.menu.me.crafting.CraftAmountMenu;
import gtnhqol.ae2qol.Net;
import gtnhqol.ae2qol.mixin.MEStorageMenuAccessor;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/**
 * The craft amount screen for a recipe's result that the network neither holds nor makes, which AE2 would not open on
 * its own (NotEnoughEnergistics sets it as the terminal's target stack). Its amount only sets how many missing
 * ingredients are ordered.
 */
final class OpenAmount {

    private OpenAmount() {
    }

    static void handle(ServerPlayer player, FriendlyByteBuf buf) {
        GenericStack wanted = GenericStack.fromItemStack(Net.readStack(buf));
        if (wanted == null || !(player.containerMenu instanceof MEStorageMenu menu)) return;
        if (!((MEStorageMenuAccessor) menu).ae2qol$canInteractWithGrid() || menu.getLocator() == null) return;
        AEKey key = wanted.what();
        CraftAmountMenu.open(player, menu.getLocator(), key, key.getAmountPerUnit());
    }
}
