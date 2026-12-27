package gtnhqol.ae2qol.client.tree;

import gtnhqol.ae2qol.AE2QoL;
import gtnhqol.ae2qol.Net;
import gtnhqol.ae2qol.tree.CraftTree;
import gtnhqol.ae2qol.tree.TreeModel;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.GZIPInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;

/** The crafting tree the server sent for the open confirmation, put together from its parts. */
public final class CraftTrees {

    /** A confirmation menu's tree; {@code tree} and {@code model} are null when the server had none for the plan. */
    public record View(int containerId, CraftTree tree, TreeModel model) {
    }

    private static final ByteArrayOutputStream PARTS = new ByteArrayOutputStream();
    private static int partsFor = -1;
    private static View latest;

    private CraftTrees() {
    }

    public static void receive(FriendlyByteBuf in) {
        int containerId = in.readVarInt();
        int index = in.readVarInt();
        int count = in.readVarInt();
        if (count == 0) {
            PARTS.reset();
            latest = new View(containerId, null, null);
            return;
        }
        if (index == 0) {
            PARTS.reset();
            partsFor = containerId;
        } else if (containerId != partsFor) {
            return;
        }
        byte[] part = new byte[in.readableBytes()];
        in.readBytes(part);
        PARTS.writeBytes(part);
        if (index == count - 1) {
            latest = decode(containerId, PARTS.toByteArray());
            PARTS.reset();
        }
    }

    private static View decode(int containerId, byte[] packed) {
        Minecraft mc = Minecraft.getInstance();
        RegistryAccess registries = mc.level == null ? RegistryAccess.EMPTY : mc.level.registryAccess();
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(packed))) {
            CraftTree tree = CraftTree.read(Net.read(gzip.readAllBytes(), registries));
            return new View(containerId, tree, TreeTiles.model(tree));
        } catch (IOException | RuntimeException e) {
            AE2QoL.LOGGER.warn("Could not read a crafting tree", e);
            return new View(containerId, null, null);
        }
    }

    /** The tree for this menu, or null before one has arrived. */
    public static View of(int containerId) {
        return latest != null && latest.containerId == containerId ? latest : null;
    }

    public static void clear() {
        latest = null;
        partsFor = -1;
        PARTS.reset();
    }
}
