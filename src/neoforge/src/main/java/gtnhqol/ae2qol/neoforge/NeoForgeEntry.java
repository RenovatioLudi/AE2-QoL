package gtnhqol.ae2qol.neoforge;

import gtnhqol.ae2qol.AE2QoL;
import gtnhqol.ae2qol.Payloads;
import gtnhqol.ae2qol.Platform;
import gtnhqol.ae2qol.server.Server;
import java.nio.file.Path;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The entry point on both sides. The channel is optional: a client or a server without the mod can still connect, and
 * nothing is sent to a side that lacks it.
 */
@Mod(AE2QoL.MODID)
public final class NeoForgeEntry implements Platform {

    public NeoForgeEntry(IEventBus modBus) {
        AE2QoL.init(this);
        modBus.addListener(NeoForgeEntry::registerPayloads);
        serverEvents();
    }

    /** What the server does when players come and go, and its command. */
    private static void serverEvents() {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) Server.join(player);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) Server.leave(player);
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> Server.stopped());
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> {
            if (AE2QoL.ae2Loaded()) Server.registerCommands(e.getDispatcher());
        });
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1").optional();
        registrar.playToServer(Payloads.ToServer.TYPE, Payloads.ToServer.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) Server.handle(player, payload.data());
        });
        registrar.playToClient(Payloads.ToClient.TYPE, Payloads.ToClient.CODEC,
                (payload, context) -> ClientHandlers.receive(payload.data()));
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
        //#if >=26.1.2
        if (!player.connection.hasChannel(Payloads.ToClient.TYPE)) return;
        //#else
        if (!player.connection.hasChannel(Payloads.ToClient.TYPE.id())) return;
        //#endif
        PacketDistributor.sendToPlayer(player, new Payloads.ToClient(data));
    }
}
