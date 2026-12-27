package gtnhqol.ae2qol.server.tree;

import appeng.api.crafting.IPatternDetails;
import appeng.api.implementations.blockentities.PatternContainerGroup;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.helpers.patternprovider.PatternProviderLogic;
import appeng.me.service.CraftingService;
import appeng.menu.me.crafting.CraftConfirmMenu;
import gtnhqol.ae2qol.AE2QoL;
import gtnhqol.ae2qol.Config;
import gtnhqol.ae2qol.Net;
import gtnhqol.ae2qol.tree.CraftTree;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/**
 * Ties the {@link Recorder} to AE2's calculation (the mixins call in here) and sends a plan's tree to the player who
 * sees its confirmation screen.
 */
public final class TreeCapture {

    /** Under Minecraft's limit for one message. */
    private static final int CHUNK = 512 * 1024;

    /** A calculation runs on one thread from start to end. */
    private static final ThreadLocal<Recorder> CURRENT = new ThreadLocal<>();

    private TreeCapture() {
    }

    public static void start() {
        CURRENT.set(new Recorder());
    }

    /** The recorder of the calculation running on this thread, or null. */
    public static Recorder current() {
        return CURRENT.get();
    }

    public static void finish(Object plan) {
        Recorder recorder = CURRENT.get();
        CURRENT.remove();
        if (recorder != null && plan instanceof PlanTree holder) holder.ae2qol$setTree(recorder.root());
    }

    /** Clears any active recorder on this thread, e.g. when a calculation is cancelled or throws. */
    public static void clear() {
        CURRENT.remove();
    }

    /** Called when AE2 sums a finished plan up for the confirmation screen, on the server thread. */
    public static void send(IGrid grid, IActionSource source, ICraftingPlan plan) {
        try {
            if (!(source.player().orElse(null) instanceof ServerPlayer player)
                    || !(player.containerMenu instanceof CraftConfirmMenu menu)) return;
            byte[] packed = pack(player, grid, plan);
            int count = packed == null ? 0 : (packed.length + CHUNK - 1) / CHUNK;
            // no chunk at all says there is no tree for this plan, so an older one is not left on screen
            for (int i = 0; i < Math.max(1, count); i++) {
                FriendlyByteBuf out = Net.message(Net.CRAFT_TREE, player.level().registryAccess());
                out.writeVarInt(menu.containerId);
                out.writeVarInt(i);
                out.writeVarInt(count);
                if (count > 0) {
                    int from = i * CHUNK;
                    out.writeBytes(packed, from, Math.min(CHUNK, packed.length - from));
                }
                AE2QoL.platform.sendToPlayer(player, Net.bytes(out));
            }
        } catch (RuntimeException | IOException e) {
            AE2QoL.LOGGER.warn("Could not send a crafting tree", e);
        }
    }

    /** The tree of a plan, written and compressed; null without one or past the size limit. */
    private static byte[] pack(ServerPlayer player, IGrid grid, ICraftingPlan plan) throws IOException {
        if (!(plan instanceof PlanTree holder) || holder.ae2qol$tree() == null) return null;
        Map<Object, PatternContainerGroup> machines = new HashMap<>();
        CraftTree tree = new CraftTree(plan.simulation(), request(holder.ae2qol$tree(), grid, machines));
        FriendlyByteBuf buf = Net.buffer(player.level().registryAccess());
        if (!CraftTree.write(buf, tree, Config.get().tree.maxCraftingTreeVisualizationSize)) return null;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
            gzip.write(Net.bytes(buf));
        }
        return bytes.toByteArray();
    }

    /** The amount as the tree shows it: AE2 counts Fabric fluids in droplets, 81 to the mB. */
    private static long shown(AEKey what, long amount) {
        return amount / Math.max(1, what.getType().getAmountPerUnit() / 1000);
    }

    private static CraftTree.Request request(Recorder.Node node, IGrid grid, Map<Object, PatternContainerGroup> machines) {
        AEKey what = (AEKey) node.what;
        long amount = node.requested * node.unit;
        long bytes = (long) Math.ceil(amount * 8.0 / what.getType().getAmountPerByte());
        List<CraftTree.Task> tasks = new ArrayList<>();
        if (!node.stored.isEmpty() || !node.byproducts.isEmpty()) {
            tasks.add(CraftTree.Task.stored(amounts(node.stored), amounts(node.byproducts)));
        }
        if (node.emitted > 0) tasks.add(CraftTree.Task.of(CraftTree.EMIT, shown(what, node.emitted)));
        for (Recorder.Process process : node.processes) {
            if (process.times <= 0) continue;
            List<CraftTree.Request> inputs = new ArrayList<>();
            for (Recorder.Node input : process.inputs) {
                if (input.requested > 0) inputs.add(request(input, grid, machines));
            }
            PatternContainerGroup machine = machines.computeIfAbsent(process.pattern,
                    p -> machineOf(grid, (IPatternDetails) p));
            tasks.add(CraftTree.Task.craft(process.times, machine, inputs));
        }
        if (node.missing > 0) tasks.add(CraftTree.Task.of(CraftTree.MISSING, shown(what, node.missing)));
        return new CraftTree.Request(what, shown(what, amount), node.substitution, bytes, tasks);
    }

    private static List<CraftTree.Amount> amounts(Map<Object, Long> map) {
        List<CraftTree.Amount> amounts = new ArrayList<>();
        map.forEach((what, count) -> amounts.add(new CraftTree.Amount((AEKey) what, shown((AEKey) what, count))));
        return amounts;
    }

    /** What GTNH calls the crafting machine: the machine a pattern provider of this pattern feeds, or the provider. */
    private static PatternContainerGroup machineOf(IGrid grid, IPatternDetails pattern) {
        if (grid.getCraftingService() instanceof CraftingService crafting) {
            for (ICraftingProvider provider : crafting.getProviders(pattern)) {
                if (provider instanceof PatternProviderLogic logic) return logic.getTerminalGroup();
            }
        }
        return null;
    }
}
