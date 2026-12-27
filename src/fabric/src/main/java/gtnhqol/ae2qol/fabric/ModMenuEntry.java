package gtnhqol.ae2qol.fabric;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import gtnhqol.ae2qol.client.ConfigScreen;

/** The settings button in Mod Menu's list (only loaded when Mod Menu is there). */
public final class ModMenuEntry implements ModMenuApi {

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return ConfigScreen::new;
    }
}
