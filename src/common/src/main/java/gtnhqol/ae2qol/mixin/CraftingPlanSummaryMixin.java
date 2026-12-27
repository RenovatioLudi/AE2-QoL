package gtnhqol.ae2qol.mixin;

import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.security.IActionSource;
import gtnhqol.ae2qol.server.tree.TreeCapture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** AE2 sums a plan up for the confirmation screen; its tree goes to the player with it. */
@Pseudo
@Mixin(targets = "appeng.menu.me.crafting.CraftingPlanSummary", remap = false)
public class CraftingPlanSummaryMixin {

    @Inject(method = "fromJob", at = @At("RETURN"), remap = false)
    private static void ae2qol$sendTree(IGrid grid, IActionSource source, ICraftingPlan plan,
            CallbackInfoReturnable<?> cir) {
        TreeCapture.send(grid, source, plan);
    }
}
