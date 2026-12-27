package gtnhqol.ae2qol.mixin;

import gtnhqol.ae2qol.client.Client;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * AE2 rebuilds a terminal's widgets after a change of its style, without the loader's screen events: our button goes
 * back in.
 */
@Pseudo
@Mixin(targets = "appeng.client.gui.me.common.MEStorageScreen", remap = false)
public abstract class MEStorageScreenMixin extends Screen {

    private MEStorageScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "reinitalize", at = @At("TAIL"), remap = false)
    private void ae2qol$buttonAgain(CallbackInfo ci) {
        AbstractWidget button = Client.button(this);
        if (button != null) addRenderableWidget(button);
    }
}
