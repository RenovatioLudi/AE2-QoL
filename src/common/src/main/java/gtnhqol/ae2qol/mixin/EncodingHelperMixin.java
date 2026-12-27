package gtnhqol.ae2qol.mixin;

import appeng.api.stacks.GenericStack;
import gtnhqol.ae2qol.client.ae2.Transfer;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * AE2's placing of a recipe into a pattern, which its JEI handlers call: processing patterns are filled by our rules,
 * crafting patterns are adjusted after AE2 has filled them. The class moved packages after 1.20.1.
 */
@Pseudo
@Mixin(targets = {"appeng.integration.modules.jeirei.EncodingHelper",
        "appeng.integration.modules.itemlists.EncodingHelper"}, remap = false)
public class EncodingHelperMixin {

    @Inject(method = "encodeProcessingRecipe", at = @At("HEAD"), cancellable = true, remap = false)
    private static void ae2qol$processing(@Coerce Object menu, List<List<GenericStack>> inputs,
            List<GenericStack> outputs, CallbackInfo ci) {
        if (Transfer.processing(menu, inputs, outputs)) ci.cancel();
    }

    @Inject(method = "encodeCraftingRecipe", at = @At("RETURN"), remap = false)
    private static void ae2qol$crafting(CallbackInfo ci) {
        Transfer.crafting();
    }
}
