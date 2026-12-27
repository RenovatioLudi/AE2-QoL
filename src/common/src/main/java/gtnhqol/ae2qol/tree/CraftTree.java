package gtnhqol.ae2qol.tree;

import appeng.api.implementations.blockentities.PatternContainerGroup;
import appeng.api.stacks.AEKey;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
//#if >=1.21.1
import net.minecraft.network.RegistryFriendlyByteBuf;
//#endif

/** A crafting plan's tree as the server sends it: GTNH's CraftingTreeSerializer, for what modern AE2 calculates. */
public record CraftTree(boolean simulation, Request root) {

    public static final int STORED = 0;
    public static final int CRAFT = 1;
    public static final int EMIT = 2;
    public static final int MISSING = 3;

    /** An amount of something. */
    public record Amount(AEKey what, long count) {
    }

    /** Something asked for: the whole request, or one input of a pattern. */
    public record Request(AEKey what, long amount, boolean substitution, long bytes, List<Task> tasks) {
    }

    /**
     * How part of a request was met. {@code network} and {@code byproducts} are only for STORED, {@code machine} and
     * {@code inputs} only for CRAFT.
     */
    public record Task(int kind, long count, List<Amount> network, List<Amount> byproducts, PatternContainerGroup machine,
            List<Request> inputs) {

        public static Task stored(List<Amount> network, List<Amount> byproducts) {
            long count = 0;
            for (Amount a : network) count += a.count();
            for (Amount a : byproducts) count += a.count();
            return new Task(STORED, count, network, byproducts, null, List.of());
        }

        public static Task craft(long times, PatternContainerGroup machine, List<Request> inputs) {
            return new Task(CRAFT, times, List.of(), List.of(), machine, inputs);
        }

        public static Task of(int kind, long count) {
            return new Task(kind, count, List.of(), List.of(), null, List.of());
        }
    }

    /** Writes the tree, or gives up with null once it passes {@code maxBytes}. */
    public static boolean write(FriendlyByteBuf buf, CraftTree tree, int maxBytes) {
        buf.writeBoolean(tree.simulation);
        return writeRequest(buf, tree.root, maxBytes);
    }

    public static CraftTree read(FriendlyByteBuf buf) {
        boolean simulation = buf.readBoolean();
        return new CraftTree(simulation, readRequest(buf));
    }

    private static boolean writeRequest(FriendlyByteBuf buf, Request request, int maxBytes) {
        writeKey(buf, request.what);
        buf.writeVarLong(request.amount);
        buf.writeBoolean(request.substitution);
        buf.writeVarLong(request.bytes);
        buf.writeVarInt(request.tasks.size());
        for (Task task : request.tasks) {
            buf.writeByte(task.kind);
            buf.writeVarLong(task.count);
            if (task.kind == STORED) {
                writeAmounts(buf, task.network);
                writeAmounts(buf, task.byproducts);
            } else if (task.kind == CRAFT) {
                buf.writeBoolean(task.machine != null);
                if (task.machine != null) writeGroup(buf, task.machine);
                buf.writeVarInt(task.inputs.size());
                for (Request input : task.inputs) {
                    if (!writeRequest(buf, input, maxBytes)) return false;
                }
            }
            if (buf.writerIndex() > maxBytes) return false;
        }
        return buf.writerIndex() <= maxBytes;
    }

    private static Request readRequest(FriendlyByteBuf buf) {
        AEKey what = readKey(buf);
        long amount = buf.readVarLong();
        boolean substitution = buf.readBoolean();
        long bytes = buf.readVarLong();
        int count = buf.readVarInt();
        List<Task> tasks = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int kind = buf.readByte();
            long total = buf.readVarLong();
            if (kind == STORED) {
                List<Amount> network = readAmounts(buf);
                List<Amount> byproducts = readAmounts(buf);
                tasks.add(new Task(kind, total, network, byproducts, null, List.of()));
            } else if (kind == CRAFT) {
                PatternContainerGroup machine = buf.readBoolean() ? readGroup(buf) : null;
                int inputs = buf.readVarInt();
                List<Request> list = new ArrayList<>();
                for (int j = 0; j < inputs; j++) list.add(readRequest(buf));
                tasks.add(new Task(kind, total, List.of(), List.of(), machine, list));
            } else {
                tasks.add(Task.of(kind, total));
            }
        }
        return new Request(what, amount, substitution, bytes, tasks);
    }

    private static void writeAmounts(FriendlyByteBuf buf, List<Amount> amounts) {
        buf.writeVarInt(amounts.size());
        for (Amount a : amounts) {
            writeKey(buf, a.what);
            buf.writeVarLong(a.count);
        }
    }

    private static List<Amount> readAmounts(FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<Amount> amounts = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            AEKey what = readKey(buf);
            amounts.add(new Amount(what, buf.readVarLong()));
        }
        return amounts;
    }

    //#if 1.20.1
    private static void writeKey(FriendlyByteBuf buf, AEKey key) {
        AEKey.writeKey(buf, key);
    }

    private static AEKey readKey(FriendlyByteBuf buf) {
        return AEKey.readKey(buf);
    }

    private static void writeGroup(FriendlyByteBuf buf, PatternContainerGroup group) {
        group.writeToPacket(buf);
    }

    private static PatternContainerGroup readGroup(FriendlyByteBuf buf) {
        return PatternContainerGroup.readFromPacket(buf);
    }
    //#else
    private static void writeKey(FriendlyByteBuf buf, AEKey key) {
        AEKey.writeKey((RegistryFriendlyByteBuf) buf, key);
    }

    private static AEKey readKey(FriendlyByteBuf buf) {
        return AEKey.readKey((RegistryFriendlyByteBuf) buf);
    }

    private static void writeGroup(FriendlyByteBuf buf, PatternContainerGroup group) {
        group.writeToPacket((RegistryFriendlyByteBuf) buf);
    }

    private static PatternContainerGroup readGroup(FriendlyByteBuf buf) {
        return PatternContainerGroup.readFromPacket((RegistryFriendlyByteBuf) buf);
    }
    //#endif
}
