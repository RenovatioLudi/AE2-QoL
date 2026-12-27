package gtnhqol.ae2qol.jei;

import gtnhqol.ae2qol.client.tree.CraftTreeScreen;
import java.util.List;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import net.minecraft.client.renderer.Rect2i;

/** Keeps the recipe viewer off the tree view's buttons beside the window. Only loaded when AE2 is there. */
final class TreeJeiAreas {

    private TreeJeiAreas() {
    }

    static void register(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(CraftTreeScreen.class, new IGuiContainerHandler<CraftTreeScreen>() {
            @Override
            public List<Rect2i> getGuiExtraAreas(CraftTreeScreen screen) {
                return screen.extraAreas();
            }
        });
    }
}
