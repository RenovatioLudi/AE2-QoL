package gtnhqol.ae2qol.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** From 26.1 vanilla queues the hovered slot's tooltip before AE2 draws, so ours has to drop that one. */
@Mixin(GuiGraphicsExtractor.class)
public interface DeferredTooltipAccessor {

    @Accessor("deferredTooltip")
    void ae2qol$setDeferredTooltip(Runnable tooltip);
}
