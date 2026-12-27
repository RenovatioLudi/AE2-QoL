package gtnhqol.ae2qol.mixin;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import appeng.crafting.inv.CraftingSimulationState;
import gtnhqol.ae2qol.server.tree.Recorder;
import gtnhqol.ae2qol.server.tree.TreeCapture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A pattern AE2 runs for a node, and what it puts into the simulated inventory ({@link Recorder}). */
@Pseudo
@Mixin(targets = "appeng.crafting.CraftingTreeProcess", remap = false)
public class CraftingTreeProcessMixin {

    @Shadow(remap = false)
    @Final
    IPatternDetails details;

    @Inject(method = "request", at = @At("HEAD"), remap = false)
    private void ae2qol$crafting(CraftingSimulationState inv, long times, CallbackInfo ci) {
        Recorder recorder = TreeCapture.current();
        if (recorder != null) recorder.crafting(this, details, times);
    }

    @Redirect(method = "request", at = @At(value = "INVOKE",
            target = "Lappeng/crafting/inv/CraftingSimulationState;insert(Lappeng/api/stacks/AEKey;JLappeng/api/config/Actionable;)V"),
            remap = false)
    private void ae2qol$produced(CraftingSimulationState inv, AEKey key, long items, Actionable mode) {
        inv.insert(key, items, mode);
        Recorder recorder = TreeCapture.current();
        if (recorder != null) recorder.produced(key, items);
    }
}
