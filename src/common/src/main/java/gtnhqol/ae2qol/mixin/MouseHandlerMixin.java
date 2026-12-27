package gtnhqol.ae2qol.mixin;

import gtnhqol.ae2qol.client.Client;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Takes the wheel over a pattern slot before any screen or recipe viewer sees it. */
@Mixin(value = MouseHandler.class, priority = 1100)
public class MouseHandlerMixin {

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void ae2qol$scroll(long window, double x, double y, CallbackInfo ci) {
        if (Client.scroll(x, y)) ci.cancel();
    }
}
