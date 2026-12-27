package gtnhqol.ae2qol.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import gtnhqol.ae2qol.AE2QoL;
import gtnhqol.ae2qol.Config;
import gtnhqol.ae2qol.Net;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** What the server does with the client's messages and events. Runs on the server thread. */
public final class Server {

    private Server() {
    }

    public static void handle(ServerPlayer player, byte[] data) {
        try {
            //#if 1.20.1
            FriendlyByteBuf buf = Net.read(data, player.level().registryAccess());
            //#else
            FriendlyByteBuf buf = Net.read(data, player.registryAccess());
            //#endif
            int type = buf.readByte();
            if (!AE2QoL.ae2Loaded()) return;
            if (type == Net.BOOKMARK_PULL) BookmarkPull.handle(player, buf);
            else if (type == Net.OPEN_AMOUNT) OpenAmount.handle(player, buf);
            else if (type == Net.AE_AMOUNTS) Amounts.lookup(player, buf);
        } catch (RuntimeException e) {
            AE2QoL.LOGGER.debug("Bad message from {}", player.getGameProfile(), e);
        }
    }

    private static void sendTooltipState(ServerPlayer player) {
        FriendlyByteBuf out = Net.message(Net.TOOLTIP_STATE, player.level().registryAccess());
        out.writeBoolean(Config.get().ae2Integration.enableAmountTooltips);
        AE2QoL.platform.sendToPlayer(player, Net.bytes(out));
    }

    public static void join(ServerPlayer player) {
        sendTooltipState(player);
    }

    /** The host's settings screen changed the switch: as /ae2qol tooltip does, tell everyone. */
    public static void tooltipsChanged(MinecraftServer server) {
        server.execute(() -> {
            Amounts.clear();
            server.getPlayerList().getPlayers().forEach(Server::sendTooltipState);
        });
    }

    public static void leave(ServerPlayer player) {
        if (AE2QoL.ae2Loaded()) Amounts.forget(player.getUUID());
    }

    public static void stopped() {
        if (AE2QoL.ae2Loaded()) Amounts.clear();
    }

    /** /ae2qol tooltip on|off: the ME amount lines for everyone (GTNH's /bogosorter tooltip). */
    public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> tooltip = Commands.literal("tooltip");
        for (boolean on : new boolean[] {true, false}) {
            tooltip.then(Commands.literal(on ? "on" : "off").executes(context -> {
                Config.get().ae2Integration.enableAmountTooltips = on;
                Config.save();
                Amounts.clear();
                for (ServerPlayer player : context.getSource().getServer().getPlayerList().getPlayers()) {
                    sendTooltipState(player);
                }
                context.getSource().sendSuccess(() -> Component.translatableWithFallback(
                        "ae2qol.command.tooltip." + (on ? "enabled" : "disabled"),
                        "ME amount tooltips are now " + (on ? "enabled." : "disabled.")), true);
                return 1;
            }));
        }
        dispatcher.register(Commands.literal(AE2QoL.MODID)
                //#if <=1.21.1
                .requires(source -> source.hasPermission(2))
                //#elif <=26.3
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                //#else
                .requires(Commands.hasPermission(net.minecraft.commands.CommandPermissionLevels.LEVEL_GAMEMASTERS))
                //#endif
                .then(tooltip));
    }
}
