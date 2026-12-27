package gtnhqol.ae2qol.client.ae2;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** An AE2 screen's own lines for an item, on the versions where the container screen has no method for them. */
public interface TooltipLines {

    List<Component> ae2qol$tooltipFor(ItemStack stack);
}
