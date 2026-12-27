package gtnhqol.ae2qol.mixin;

import gtnhqol.ae2qol.client.Client;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** NotEnoughEnergistics turns NEI's wheel transfer off where patterns are (NEINeeConfig, transferBlacklist). */
@Pseudo
@Mixin(targets = "codechicken.nei.client.FastTransfer", remap = false)
public class NeiFastTransferMixin {

    // an NEI without this method keeps its wheel, hence no required match
    @Inject(method = "wheel", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void ae2qol$notOnPatterns(AbstractContainerScreen<?> screen, double dy,
            CallbackInfoReturnable<Boolean> cir) {
        if (Client.holdsPatterns(screen)) cir.setReturnValue(false);
    }
}
