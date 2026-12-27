package gtnhqol.ae2qol;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
//#if >=1.21.1
import net.minecraft.network.RegistryFriendlyByteBuf;
//#endif
import net.minecraft.world.item.ItemStack;

/**
 * The wire format: one payload each way, a type byte and then the fields. Item stacks need the registries, so the
 * buffers are made with them.
 */
public final class Net {

    /** Client to server: NEI bookmarks asking for items from the open ME terminal. */
    public static final int BOOKMARK_PULL = 0;

    /** Client to server: open AE2's craft amount screen for a key the terminal's list does not hold. */
    public static final int OPEN_AMOUNT = 1;

    /** Client to server: how much of these does my network hold. */
    public static final int AE_AMOUNTS = 2;

    /** Server to client: the answers to {@link #AE_AMOUNTS}. */
    public static final int AE_RESULT = 0;

    /** Server to client: whether this server answers amount lookups. */
    public static final int TOOLTIP_STATE = 1;

    /** Server to client: a part of a crafting plan's tree. */
    public static final int CRAFT_TREE = 2;

    /** The most lookups one message carries. */
    public static final int MAX_BATCH = 32;

    /** Statuses of a lookup, as in GTNH's Ae2Status. */
    public static final int OK = 0;
    public static final int NO_SYSTEM = 1;
    public static final int THROTTLED = 2;
    public static final int ERROR = 3;
    public static final int OUT_OF_RANGE = 4;
    public static final int UNSUPPORTED = 5;

    /** The most stacks one bookmark pull can ask for (GTNH sends every bookmarked item of the group). */
    public static final int MAX_PULL = 64;

    /**
     * The most bytes of entries in one message to the server. A client's payload may be 32767 bytes, which books and
     * filled boxes reach.
     */
    public static final int MAX_BYTES = 32_000;

    private Net() {
    }

    public static FriendlyByteBuf message(int type, RegistryAccess registries) {
        FriendlyByteBuf buf = buffer(registries);
        buf.writeByte(type);
        return buf;
    }

    public static FriendlyByteBuf buffer(RegistryAccess registries) {
        return wrap(Unpooled.buffer(), registries);
    }

    public static FriendlyByteBuf read(byte[] data, RegistryAccess registries) {
        return wrap(Unpooled.wrappedBuffer(data), registries);
    }

    private static FriendlyByteBuf wrap(io.netty.buffer.ByteBuf buf, RegistryAccess registries) {
        //#if 1.20.1
        return new FriendlyByteBuf(buf);
        //#else
        return new RegistryFriendlyByteBuf(buf, registries);
        //#endif
    }

    public static byte[] bytes(FriendlyByteBuf buf) {
        byte[] out = new byte[buf.readableBytes()];
        buf.getBytes(buf.readerIndex(), out);
        return out;
    }

    public static void writeStack(FriendlyByteBuf buf, ItemStack stack) {
        //#if 1.20.1
        buf.writeItem(stack);
        //#else
        ItemStack.OPTIONAL_STREAM_CODEC.encode((RegistryFriendlyByteBuf) buf, stack);
        //#endif
    }

    public static ItemStack readStack(FriendlyByteBuf buf) {
        //#if 1.20.1
        return buf.readItem();
        //#else
        return ItemStack.OPTIONAL_STREAM_CODEC.decode((RegistryFriendlyByteBuf) buf);
        //#endif
    }
}
