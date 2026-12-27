package gtnhqol.ae2qol.server;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.IActionHost;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.storage.ITerminalHost;
import appeng.api.util.DimensionalBlockPos;
import appeng.blockentity.networking.WirelessAccessPointBlockEntity;
//#if >=1.21.1
import appeng.helpers.WirelessTerminalMenuHost;
//#endif
import appeng.items.tools.powered.WirelessTerminalItem;
import appeng.menu.me.common.MEStorageMenu;
import gtnhqol.ae2qol.AE2QoL;
import gtnhqol.ae2qol.Config;
import gtnhqol.ae2qol.Net;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

/**
 * Answers "how much of this does my network hold" (InventoryBogoSorter's Ae2AmountService). Only loaded when AE2 is
 * installed.
 */
final class Amounts {

    private static final int PLAYER_PER_SECOND = 10;
    private static final int PLAYER_BURST = 40;
    private static final int NETWORK_PER_SECOND = 50;
    private static final int DEGRADED_PER_SECOND = 15;
    private static final long CACHE_MS = 3000;
    private static final long ZERO_CACHE_MS = 5000;
    private static final long DEGRADED_CACHE_MS = 10000;
    private static final long RETAIN_MS = 30000;
    private static final int HOT_HITS = 10;
    private static final int MAX_PER_NETWORK = 1024;
    private static final double HIGH_LOAD_TICK_MS = 75;

    /** A token bucket. */
    private static final class Limit {
        private final int perSecond;
        private final int burst;
        private double tokens;
        private long last;

        Limit(int perSecond, int burst, long now) {
            this.perSecond = perSecond;
            this.burst = burst;
            this.tokens = burst;
            this.last = now;
        }

        boolean take(long now, int count) {
            if (now > last) {
                tokens = Math.min(burst, tokens + Math.min(now - last, 60000L) * perSecond / 1000.0);
                last = now;
            }
            if (tokens < count) return false;
            tokens -= count;
            return true;
        }
    }

    private static final class Cached {
        final long amount;
        final long at;
        int hits;

        Cached(long amount, long at) {
            this.amount = amount;
            this.at = at;
        }
    }

    /** One network's recent answers and its own rate limit. */
    private static final class Network {
        final Map<AEKey, Cached> answers = new LinkedHashMap<>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<AEKey, Cached> eldest) {
                return size() > MAX_PER_NETWORK;
            }
        };
        Limit normal;
        Limit degraded;
    }

    /** What a lookup reads from: a status, and for OK the grid or the portable terminal's own storage. */
    private record Source(int status, IGrid grid, ITerminalHost host) {
        Object owner() {
            return grid != null ? grid : host;
        }
    }

    private static final Map<UUID, Limit> PLAYERS = new HashMap<>();
    private static final Map<Object, Network> NETWORKS = new WeakHashMap<>();

    private Amounts() {
    }

    static void forget(UUID player) {
        PLAYERS.remove(player);
    }

    static void clear() {
        PLAYERS.clear();
        NETWORKS.clear();
    }

    static void lookup(ServerPlayer player, FriendlyByteBuf in) {
        int count = in.readVarInt();
        if (count <= 0 || count > Net.MAX_BATCH) return;
        int[] ids = new int[count];
        AEKey[] keys = new AEKey[count];
        for (int i = 0; i < count; i++) {
            ids[i] = in.readInt();
            if (in.readBoolean()) {
                Fluid fluid = BuiltInRegistries.FLUID.byId(in.readVarInt());
                keys[i] = fluid == null ? null : AEFluidKey.of(fluid);
            } else {
                ItemStack stack = Net.readStack(in);
                keys[i] = stack.isEmpty() ? null : AEItemKey.of(stack);
            }
        }

        if (!Config.get().ae2Integration.enableAmountTooltips) {
            reply(player, Net.NO_SYSTEM, ids, Net.NO_SYSTEM, 1500);
            return;
        }
        Set<AEKey> distinct = new HashSet<>();
        for (AEKey key : keys) {
            if (key != null) distinct.add(key);
        }
        if (distinct.isEmpty()) {
            reply(player, Net.ERROR, ids, Net.ERROR, 5000);
            return;
        }
        long now = System.currentTimeMillis();
        Limit limit = PLAYERS.computeIfAbsent(player.getUUID(), id -> new Limit(PLAYER_PER_SECOND, PLAYER_BURST, now));
        if (!limit.take(now, distinct.size())) {
            reply(player, Net.THROTTLED, ids, Net.THROTTLED, 1000);
            return;
        }
        Source source = source(player);
        if (source.status != Net.OK) {
            reply(player, source.status, ids, source.status, 1500);
            return;
        }

        boolean loaded = underLoad(((ServerLevel) player.level()).getServer());
        Network network = NETWORKS.computeIfAbsent(source.owner(), owner -> new Network());
        FriendlyByteBuf out = header(player, Net.OK, count);
        Map<AEKey, long[]> answered = new HashMap<>();
        for (int i = 0; i < count; i++) {
            long[] answer = keys[i] == null ? new long[] {Net.ERROR, 0, 5000}
                    : answered.computeIfAbsent(keys[i], key -> amount(network, source, key, loaded, now));
            entry(out, ids[i], (int) answer[0], answer[1], (int) answer[2]);
        }
        AE2QoL.platform.sendToPlayer(player, Net.bytes(out));
    }

    /** {status, amount, retry after ms}. */
    private static long[] amount(Network network, Source source, AEKey key, boolean loaded, long now) {
        Cached cached = network.answers.get(key);
        if (cached != null) {
            long age = now - cached.at;
            long ttl = loaded ? DEGRADED_CACHE_MS
                    : cached.hits >= HOT_HITS ? CACHE_MS * 2 : cached.amount <= 0 ? ZERO_CACHE_MS : CACHE_MS;
            if (age <= ttl || loaded && age <= RETAIN_MS) {
                cached.hits++;
                return new long[] {Net.OK, cached.amount, 0};
            }
        }
        if (loaded && network.degraded == null) network.degraded = new Limit(DEGRADED_PER_SECOND, DEGRADED_PER_SECOND, now);
        if (!loaded && network.normal == null) network.normal = new Limit(NETWORK_PER_SECOND, NETWORK_PER_SECOND, now);
        boolean allowed = (loaded ? network.degraded : network.normal).take(now, 1);
        // A busy server does no new lookups, only refreshes of what it already answered
        if (!allowed || loaded && cached == null) {
            return cached == null ? new long[] {Net.THROTTLED, 0, 1000} : new long[] {Net.OK, cached.amount, 0};
        }
        long amount = source.grid != null
                ? source.grid.getStorageService().getCachedInventory().get(key)
                : source.host.getInventory().getAvailableStacks().get(key);
        // AE2 counts Fabric fluids in droplets, 81 to the mB
        if (key instanceof AEFluidKey) amount /= Math.max(1, key.getType().getAmountPerUnit() / 1000);
        network.answers.put(key, new Cached(amount, now));
        return new long[] {Net.OK, amount, 0};
    }

    private static boolean underLoad(MinecraftServer server) {
        //#if 1.20.1
        return server.getAverageTickTime() >= HIGH_LOAD_TICK_MS;
        //#else
        return server.getAverageTickTimeNanos() / 1e6 >= HIGH_LOAD_TICK_MS;
        //#endif
    }

    /** The open terminal's network, or the one a wireless terminal the player carries is linked to. */
    private static Source source(ServerPlayer player) {
        if (player.containerMenu instanceof MEStorageMenu menu && !lostLink(menu.getHost())) {
            ITerminalHost host = menu.getHost();
            if (host instanceof IActionHost action) {
                IGridNode node = action.getActionableNode();
                if (node != null) return new Source(Net.OK, node.getGrid(), null);
            }
            if (host != null) return new Source(Net.OK, null, host);
        }
        List<ItemStack> carried = new ArrayList<>();
        curios(player).ifPresent(carried::add);
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            carried.add(player.getInventory().getItem(i));
        }
        boolean outOfRange = false;
        for (ItemStack stack : carried) {
            if (!(stack.getItem() instanceof WirelessTerminalItem terminal)) continue;
            IGrid grid = linkedGrid(terminal, stack, player);
            if (grid == null) continue;
            if (!inRange(player, grid)) {
                outOfRange = true;
                continue;
            }
            if (terminal.hasPower(player, 1, stack)) return new Source(Net.OK, grid, null);
        }
        return new Source(outOfRange ? Net.OUT_OF_RANGE : Net.NO_SYSTEM, null, null);
    }

    /** From 1.21 AE2 keeps a wireless terminal open after it loses its network: the carried lookup then says why. */
    private static boolean lostLink(ITerminalHost host) {
        //#if >=1.21.1
        return host instanceof WirelessTerminalMenuHost<?> wireless && !wireless.getLinkStatus().connected();
        //#else
        return false;
        //#endif
    }

    private static IGrid linkedGrid(WirelessTerminalItem terminal, ItemStack stack, ServerPlayer player) {
        //#if 1.20.1
        return terminal.getLinkedGrid(stack, player.level(), null);
        //#else
        return terminal.getLinkedGrid(stack, player.level(), message -> {
        });
        //#endif
    }

    private static boolean inRange(ServerPlayer player, IGrid grid) {
        for (WirelessAccessPointBlockEntity point : grid.getMachines(WirelessAccessPointBlockEntity.class)) {
            if (!point.isActive()) continue;
            DimensionalBlockPos at = point.getLocation();
            if (at.getLevel() != player.level()) continue;
            double dx = at.getPos().getX() - player.getX();
            double dy = at.getPos().getY() - player.getY();
            double dz = at.getPos().getZ() - player.getZ();
            if (dx * dx + dy * dy + dz * dz <= point.getRange() * point.getRange()) return true;
        }
        return false;
    }

    /** The first wireless terminal worn in a Curios slot, where Curios is installed. */
    private static Optional<ItemStack> curios(ServerPlayer player) {
        if (!AE2QoL.platform.isLoaded("curios")) return Optional.empty();
        try {
            Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi");
            Object found = api.getMethod("getCuriosInventory", LivingEntity.class).invoke(null, player);
            // Optional, except on 1.20.1 where it is a LazyOptional with resolve()
            Optional<?> handler = found instanceof Optional<?> optional ? optional
                    : (Optional<?>) found.getClass().getMethod("resolve").invoke(found);
            if (handler.isEmpty()) return Optional.empty();
            Predicate<ItemStack> wireless = stack -> stack.getItem() instanceof WirelessTerminalItem;
            Class<?> type = Class.forName("top.theillusivec4.curios.api.type.capability.ICuriosItemHandler");
            Optional<?> slot = (Optional<?>) type.getMethod("findFirstCurio", Predicate.class).invoke(handler.get(), wireless);
            if (slot.isEmpty()) return Optional.empty();
            return Optional.of((ItemStack) slot.get().getClass().getMethod("stack").invoke(slot.get()));
        } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
            AE2QoL.LOGGER.debug("Could not read the Curios slots", e);
            return Optional.empty();
        }
    }

    private static FriendlyByteBuf header(ServerPlayer player, int context, int count) {
        FriendlyByteBuf out = Net.message(Net.AE_RESULT, player.level().registryAccess());
        out.writeByte(context);
        out.writeVarInt(count);
        return out;
    }

    private static void entry(FriendlyByteBuf out, int id, int status, long amount, int retry) {
        out.writeInt(id);
        out.writeByte(status);
        out.writeLong(amount);
        out.writeVarInt(retry);
    }

    private static void reply(ServerPlayer player, int context, int[] ids, int status, int retry) {
        FriendlyByteBuf out = header(player, context, ids.length);
        for (int id : ids) entry(out, id, status, 0, retry);
        AE2QoL.platform.sendToPlayer(player, Net.bytes(out));
    }
}
