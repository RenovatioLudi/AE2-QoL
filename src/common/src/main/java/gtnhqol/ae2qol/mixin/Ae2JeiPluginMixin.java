package gtnhqol.ae2qol.mixin;

import gtnhqol.ae2qol.jei.TransferProxies;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Wraps the recipe transfer handlers AE2 registers with the viewer (JEI, or NEI Rewrite serving JEI's API). AE2's JEI
 * plugin is in a different place in each AE2 jar, and in a jar of its own on NeoForge 1.21.1.
 */
@Pseudo
@Mixin(targets = {"appeng.integration.modules.jei.JEIPlugin",
        "tamaized.ae2jeiintegration.integration.modules.jei.JEIPlugin",
        "appeng.client.integrations.jei.JEIPlugin"}, remap = false)
public class Ae2JeiPluginMixin {

    @ModifyVariable(method = "registerRecipeTransferHandlers", at = @At("HEAD"), argsOnly = true, remap = false)
    private IRecipeTransferRegistration ae2qol$wrap(IRecipeTransferRegistration registration) {
        return TransferProxies.wrap(registration);
    }
}
