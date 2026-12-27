package gtnhqol.ae2qol.mixin;

import appeng.client.gui.AEBaseScreen;
import gtnhqol.ae2qol.client.ae2.PatternScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if <=1.21.1
import net.minecraft.client.gui.GuiGraphics;
//#else
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#endif
//#if >26.3
import gtnhqol.ae2qol.client.ae2.TooltipLines;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Shadow;
//#endif

/** Our tooltip for a filled pattern slot, in place of AE2's. */
@Pseudo
@Mixin(targets = "appeng.client.gui.AEBaseScreen", remap = false)
//#if <=26.3
public class AEBaseScreenMixin {
//#else
public abstract class AEBaseScreenMixin implements TooltipLines {

    @Shadow(remap = false)
    protected abstract List<Component> getTooltipFromContainerItem(ItemStack stack);

    @Override
    public List<Component> ae2qol$tooltipFor(ItemStack stack) {
        return getTooltipFromContainerItem(stack);
    }
//#endif

    @Inject(method = "renderTooltips", at = @At("HEAD"), cancellable = true, remap = false)
    //#if <=1.21.1
    private void ae2qol$tooltip(GuiGraphics g, int mouseX, int mouseY, CallbackInfo ci) {
    //#else
    private void ae2qol$tooltip(GuiGraphicsExtractor g, int mouseX, int mouseY, CallbackInfo ci) {
    //#endif
        if (PatternScreen.tooltip((AEBaseScreen<?>) (Object) this, g, mouseX, mouseY)) ci.cancel();
    }
}
