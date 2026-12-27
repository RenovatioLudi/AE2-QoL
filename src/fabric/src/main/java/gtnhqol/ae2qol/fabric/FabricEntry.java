package gtnhqol.ae2qol.fabric;

import gtnhqol.ae2qol.AE2QoL;
import gtnhqol.ae2qol.Platform;
import gtnhqol.ae2qol.server.Server;
import java.nio.file.Path;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
//#if >=1.21.1
import gtnhqol.ae2qol.Payloads;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
//#else
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
//#endif
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;

/**
 * The entry point on both sides. The channel is optional: a server without the mod is never sent to and a client
 * without it gets nothing.
 */
public final class FabricEntry implements ModInitializer, Platform {

    //#if 1.20.1
    static final ResourceLocation TO_SERVER = AE2QoL.id("c2s");
    static final ResourceLocation TO_CLIENT = AE2QoL.id("s2c");
    static final int MAX_BYTES = 1 << 20;
    //#endif

    @Override
    public void onInitialize() {
        AE2QoL.init(this);
        serverEvents();
        //#if >=26.1.2
        PayloadTypeRegistry.serverboundPlay().register(Payloads.ToServer.TYPE, Payloads.ToServer.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Payloads.ToClient.TYPE, Payloads.ToClient.CODEC);
        //#elif 1.21.1
        PayloadTypeRegistry.playC2S().register(Payloads.ToServer.TYPE, Payloads.ToServer.CODEC);
        PayloadTypeRegistry.playS2C().register(Payloads.ToClient.TYPE, Payloads.ToClient.CODEC);
        //#endif
        //#if >=1.21.1
        ServerPlayNetworking.registerGlobalReceiver(Payloads.ToServer.TYPE,
                (payload, context) -> Server.handle(context.player(), payload.data()));
        //#else
        ServerPlayNetworking.registerGlobalReceiver(TO_SERVER, (server, player, handler, buf, sender) -> {
            byte[] data = buf.readByteArray(MAX_BYTES); // read now: the buffer is released after this call
            server.execute(() -> Server.handle(player, data));
        });
        //#endif
    }

    /** What the server does when players come and go, and its command. */
    private static void serverEvents() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> Server.join(handler.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> server.execute(() -> Server.leave(handler.getPlayer())));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> Server.stopped());
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> {
            if (FabricLoader.getInstance().isModLoaded("ae2")) Server.registerCommands(dispatcher);
        });
    }

    @Override
    public Path configDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    public boolean isLoaded(String modid) {
        return FabricLoader.getInstance().isModLoaded(modid);
    }

    @Override
    public void sendToPlayer(ServerPlayer player, byte[] data) {
        //#if >=1.21.1
        if (ServerPlayNetworking.canSend(player, Payloads.ToClient.TYPE)) {
            ServerPlayNetworking.send(player, new Payloads.ToClient(data));
        }
        //#else
        if (!ServerPlayNetworking.canSend(player, TO_CLIENT)) return;
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeByteArray(data);
        ServerPlayNetworking.send(player, TO_CLIENT, buf);
        //#endif
    }
}
