package gtnhqol.ae2qol.mixin;

import java.util.List;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
//#if <=26.3
import net.minecraft.world.inventory.Slot;
//#else
import net.minecraft.client.gui.components.inventory.SlotWidget;
//#endif

/** Where a container screen sits, its slot under the mouse, and the lines it shows for an item. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccessor {

    @Accessor("leftPos")
    int ae2qol$left();

    @Accessor("topPos")
    int ae2qol$top();

    @Accessor("imageWidth")
    int ae2qol$imageWidth();

    @Accessor("imageHeight")
    int ae2qol$imageHeight();

    //#if <=26.3
    @Invoker("getTooltipFromContainerItem")
    List<Component> ae2qol$tooltipFor(ItemStack stack);

    @Accessor("hoveredSlot")
    Slot ae2qol$hoveredSlot();
    //#else
    @Invoker("getHoveredSlot")
    SlotWidget ae2qol$hoveredSlotWidget();
    //#endif
}
