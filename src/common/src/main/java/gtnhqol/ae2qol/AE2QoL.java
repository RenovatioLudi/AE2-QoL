package gtnhqol.ae2qol;

import com.mojang.logging.LogUtils;
//#if <=1.21.1
import net.minecraft.resources.ResourceLocation;
//#else
import net.minecraft.resources.Identifier;
//#endif
import org.slf4j.Logger;

/**
 * AE2 QoL: what GT New Horizons adds around Applied Energistics 2 (NotEnoughEnergistics, and the ME parts of
 * InventoryBogoSorter). The loader modules (fabric/, neoforge/, and forge/ for 1.20.1) call {@link #init} on both sides.
 */
public final class AE2QoL {

    public static final String MODID = "ae2qol";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static Platform platform;

    private AE2QoL() {
    }

    public static void init(Platform loader) {
        platform = loader;
        Config.load();
    }

    /** AE2 is optional at load time: there is none for Fabric 26.4, and then the mod does nothing. */
    public static boolean ae2Loaded() {
        return platform.isLoaded("ae2");
    }

    public static boolean neiLoaded() {
        return platform.isLoaded("notenoughitems");
    }

    //#if 1.20.1
    public static ResourceLocation id(String path) {
        return new ResourceLocation(MODID, path);
    }
    //#elif 1.21.1
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
    //#else
    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }
    //#endif
}
