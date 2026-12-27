package gtnhqol.ae2qol.fabric.mixin;

import gtnhqol.ae2qol.client.Client;
import java.util.List;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
//#if <=1.21.1
import net.minecraft.world.item.TooltipFlag;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#else
import java.util.ArrayList;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//#endif

/** JEI's fluid tooltips on Fabric, which no Fabric event sees. */
@Pseudo
@Mixin(targets = "mezz.jei.fabric.platform.FluidHelper", remap = false)
public class JeiFluidHelperMixin {

    //#if <=1.21.1
    @Inject(method = "getTooltip", at = @At("TAIL"), remap = false, require = 0)
    private void ae2qol$amount(List<Component> lines, @Coerce Object ingredient, TooltipFlag flag, CallbackInfo ci) {
        Client.fluidTooltip(lines);
    }
    //#else
    @Inject(method = "getTooltip", at = @At("RETURN"), cancellable = true, remap = false, require = 0)
    private void ae2qol$amount(CallbackInfoReturnable<List<Component>> cir) {
        List<Component> lines = new ArrayList<>(cir.getReturnValue());
        int before = lines.size();
        Client.fluidTooltip(lines);
        if (lines.size() > before) cir.setReturnValue(lines);
    }
    //#endif
}
