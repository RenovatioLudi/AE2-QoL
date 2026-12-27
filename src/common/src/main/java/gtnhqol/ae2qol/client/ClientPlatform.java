package gtnhqol.ae2qol.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.level.material.Fluid;

/** What the client code needs from the loader. */
public interface ClientPlatform {

    /** Whether the server the client is on has this mod. */
    boolean serverHasMod();

    void sendToServer(byte[] data);

    /** The key a mapping is bound to. */
    InputConstants.Key boundKey(KeyMapping mapping);

    /** The fluid of a recipe viewer's ingredient, or null. */
    default Fluid fluidOf(Object ingredient) {
        return null;
    }

    /**
     * Adds "+" to AE2's terminals where AE2 brings none itself (Fabric 1.21.1). The argument is JEI's
     * IRecipeTransferRegistration, which this interface cannot name: it loads without a recipe viewer too.
     */
    default void registerTransfer(Object registration) {
    }
}
