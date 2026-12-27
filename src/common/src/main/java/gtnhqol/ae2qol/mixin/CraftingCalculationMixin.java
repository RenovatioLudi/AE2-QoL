package gtnhqol.ae2qol.mixin;

import appeng.api.stacks.AEKey;
import gtnhqol.ae2qol.server.tree.Recorder;
import gtnhqol.ae2qol.server.tree.TreeCapture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Notes a crafting tree for every attempt; the plan that comes out of it carries it. */
@Pseudo
@Mixin(targets = "appeng.crafting.CraftingCalculation", remap = false)
public class CraftingCalculationMixin {

    @Inject(method = "runCraftAttempt", at = @At("HEAD"), remap = false)
    private void ae2qol$start(boolean simulate, long amount, CallbackInfoReturnable<?> cir) {
        TreeCapture.start();
    }

    @Inject(method = "runCraftAttempt", at = @At("RETURN"), remap = false)
    private void ae2qol$finish(boolean simulate, long amount, CallbackInfoReturnable<?> cir) {
        TreeCapture.finish(cir.getReturnValue());
    }

    @Inject(method = "finish", at = @At("HEAD"), remap = false)
    private void ae2qol$clear(CallbackInfo ci) {
        TreeCapture.clear();
    }

    @Inject(method = "addMissing", at = @At("HEAD"), remap = false)
    private void ae2qol$missing(AEKey what, long amount, CallbackInfo ci) {
        Recorder recorder = TreeCapture.current();
        if (recorder != null) recorder.missing(amount);
    }
}
