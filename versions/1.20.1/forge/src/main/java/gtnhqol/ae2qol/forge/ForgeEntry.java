package gtnhqol.ae2qol.forge;

import gtnhqol.ae2qol.AE2QoL;
import gtnhqol.ae2qol.Platform;
import gtnhqol.ae2qol.server.Server;
import java.nio.file.Path;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;

/**
 * The Forge 1.20.1 entry point on both sides. The channel is optional: a client or a server without the mod can still
 * connect, and nothing is sent to a side that lacks it.
 */
@Mod(AE2QoL.MODID)
public final class ForgeEntry implements Platform {

    public ForgeEntry() {
        ModLoadingContext.get().registerExtensionPoint(IExtensionPoint.DisplayTest.class,
                () -> new IExtensionPoint.DisplayTest(() -> IExtensionPoint.DisplayTest.IGNORESERVERONLY,
                        (remote, isServer) -> true));
        AE2QoL.init(this);
        ForgeNet.register();
        serverEvents();
        // the client half is a class of its own so a dedicated server never loads it
        if (FMLEnvironment.dist == Dist.CLIENT) ForgeClient.init(FMLJavaModLoadingContext.get().getModEventBus());
    }

    /** What the server does when players come and go, and its command. */
    private static void serverEvents() {
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) Server.join(player);
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) Server.leave(player);
        });
        MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> Server.stopped());
        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> {
            if (ModList.get().isLoaded("ae2")) Server.registerCommands(e.getDispatcher());
        });
    }

    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public boolean isLoaded(String modid) {
        return ModList.get().isLoaded(modid);
    }

    @Override
    public void sendToPlayer(ServerPlayer player, byte[] data) {
        ForgeNet.sendToPlayer(player, data);
    }
}
