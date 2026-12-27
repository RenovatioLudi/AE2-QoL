package gtnhqol.ae2qol;

import java.nio.file.Path;
import net.minecraft.server.level.ServerPlayer;

/** What the shared code needs from the loader, on both sides. */
public interface Platform {

    Path configDir();

    boolean isLoaded(String modid);

    /** Sends to one player; does nothing when their client does not have this mod. */
    void sendToPlayer(ServerPlayer player, byte[] data);
}
