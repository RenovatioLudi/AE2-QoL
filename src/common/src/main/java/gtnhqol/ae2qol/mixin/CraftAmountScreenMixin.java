package gtnhqol.ae2qol.mixin;

import appeng.client.gui.widgets.NumberEntryWidget;
import gtnhqol.ae2qol.client.Client;
import java.util.OptionalInt;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The craft amount screen's next button, for the crafting help's "Request missing items". */
@Pseudo
@Mixin(targets = "appeng.client.gui.me.crafting.CraftAmountScreen", remap = false)
public class CraftAmountScreenMixin {

    @Shadow
    @Final
    private NumberEntryWidget amountToCraft;

    @Inject(method = "confirm", at = @At("HEAD"), cancellable = true, remap = false)
    private void ae2qol$confirm(CallbackInfo ci) {
        OptionalInt amount = amountToCraft.getIntValue();
        if (amount.isPresent() && Client.amountConfirmed(amount.getAsInt())) ci.cancel();
    }
}
