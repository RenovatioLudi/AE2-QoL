package gtnhqol.ae2qol.client.tree;

import appeng.api.implementations.blockentities.PatternContainerGroup;
import appeng.api.stacks.AEKey;
import gtnhqol.ae2qol.client.Draw;
import gtnhqol.ae2qol.tree.CraftTree;
import gtnhqol.ae2qol.tree.TreeModel;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
//#if <=1.21.1
import appeng.api.client.AEKeyRendering;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
//#else
import appeng.client.api.AEKeyRendering;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
//#endif

/**
 * The tree itself, in tree pixels, as GTNH's GuiCraftingTree draws it. The caller sets the position, zoom and clip.
 * Colors are GTNH's ColorUtils.
 */
final class TreePainter {

    private static final int REQUEST = 0xAAAAAA;
    private static final int STEP = 0x777777;
    private static final int MISSING = 0xE34444;
    private static final int BLOCKED = 0xFFD54A;
    private static final int LINE = 0xDDDDDD;
    private static final int MATCH = 0xFFFF55;
    private static final int CURRENT = 0xFFAA00;

    /** A small offset for scaled parts of the sheet, so every version picks the same texels as GTNH. */
    private static final float NUDGE = -0.01f;

    //#if <=1.21.1
    private final GuiGraphics g;
    //#else
    private final GuiGraphicsExtractor g;
    //#endif
    private final Font font = Minecraft.getInstance().font;
    private final TreeModel model;
    /** The part of the tree that can be seen. */
    private final float left;
    private final float top;
    private final float right;
    private final float bottom;

    //#if <=1.21.1
    TreePainter(GuiGraphics g, TreeModel model, float left, float top, float right, float bottom) {
    //#else
    TreePainter(GuiGraphicsExtractor g, TreeModel model, float left, float top, float right, float bottom) {
    //#endif
        this.g = g;
        this.model = model;
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }

    void paint() {
        // plain lines first, then blocked ones, then missing ones on top
        for (int layer = 0; layer < 3; layer++) {
            for (List<TreeModel.Node> row : model.rows().values()) {
                for (TreeModel.Node node : row) {
                    if (node.parent() != null && (node.missing ? 2 : node.hasMissing ? 1 : 0) == layer) line(node);
                }
            }
        }
        long frame = System.currentTimeMillis() / 500;
        for (List<TreeModel.Node> row : model.rows().values()) {
            for (TreeModel.Node node : row) {
                if (node.x + 24 < left || node.x - 8 > right || node.y + 24 < top || node.y - 8 > bottom) continue;
                if (node.request) request(node, frame);
                else step(node);
            }
        }
    }

    private static int status(TreeModel.Node node, int plain) {
        return node.missing ? MISSING : node.hasMissing ? BLOCKED : plain;
    }

    private void outline(TreeModel.Node node) {
        int color = status(node, node.request ? REQUEST : STEP);
        if (model.isMatch(node)) color = model.isCurrent(node) ? CURRENT : MATCH;
        Draw.tinted(g, sheet(), node.x - 3, node.y - 3, 24, 24, 192, node.request ? 56 : 32, 24, 24, 256, 256,
                color);
    }

    /** From just above a tile to just below its parent: down, across, down. */
    private void line(TreeModel.Node node) {
        TreeModel.Node parent = node.parent();
        int x0 = node.x + 8;
        int y0 = node.y - 3;
        int x1 = parent.x + 8;
        int y1 = parent.y + 18;
        if (Math.max(x0, x1) < left - 1 || Math.min(x0, x1) > right + 1 || y1 > bottom + 1 || y0 < top - 1) return;
        int color = 0xFF000000 | status(node, LINE);
        if (x0 != x1) {
            int mid = (y0 + y1) / 2;
            vertical(x0, y0, mid, color);
            horizontal(x0, x1, mid, color);
            vertical(x1, mid, y1, color);
        } else {
            vertical(x0, y0, y1, color);
        }
    }

    /** Vanilla 1.7.10's line: without its two end pixels. */
    private void vertical(int x, int from, int to, int color) {
        Draw.fill(g, x, Math.min(from, to) + 1, x + 1, Math.max(from, to), color);
    }

    /** Vanilla 1.7.10's line: with both end pixels. */
    private void horizontal(int from, int to, int y, int color) {
        Draw.fill(g, Math.min(from, to), y, Math.max(from, to) + 1, y + 1, color);
    }

    private void request(TreeModel.Node node, long frame) {
        TreeTiles.Tile tile = (TreeTiles.Tile) node.data;
        outline(node);
        // several sources: the request shows each in turn
        AEKey shown = tile.what();
        List<CraftTree.Task> tasks = tile.request().tasks();
        if (!tasks.isEmpty()) {
            int count = 0;
            for (CraftTree.Task task : tasks) count += sources(task);
            int pick = (int) (frame % Math.max(1, count));
            for (CraftTree.Task task : tasks) {
                if (pick < sources(task)) {
                    if (task.kind() == CraftTree.STORED) {
                        shown = pick < task.byproducts().size() ? task.byproducts().get(pick).what()
                                : task.network().get(pick - task.byproducts().size()).what();
                    } else {
                        shown = tile.request().what();
                    }
                    break;
                }
                pick -= sources(task);
            }
        }
        key(shown, node.x, node.y);
        count(node.x, node.y, tile.count());
        if (node.collapsed) {
            Draw.push(g);
            Draw.depth(g, 200);
            Draw.texture(g, sheet(), node.x + 3, node.y + 19, 4, 4, 224 + NUDGE, 224 + NUDGE, 16, 16, 256, 256);
            Draw.pop(g);
        }
    }

    /** How many step tiles a task has. */
    private static int sources(CraftTree.Task task) {
        return task.kind() == CraftTree.STORED ? task.network().size() + task.byproducts().size() : 1;
    }

    private void step(TreeModel.Node node) {
        TreeTiles.Tile tile = (TreeTiles.Tile) node.data;
        outline(node);
        switch (tile.task().kind()) {
            case CraftTree.STORED -> icon(node.x, node.y, tile.network() ? 16 : 32, 16);
            case CraftTree.CRAFT -> {
                PatternContainerGroup machine = tile.task().machine();
                if (machine != null && machine.icon() != null) {
                    key(machine.icon(), node.x, node.y);
                    Draw.push(g);
                    Draw.depth(g, 200);
                    Draw.texture(g, sheet(), node.x - 2, node.y - 2, 8, 8, 48 + NUDGE, 16 + NUDGE, 16, 16, 256, 256);
                    Draw.pop(g);
                } else {
                    icon(node.x, node.y, 48, 16);
                }
            }
            case CraftTree.EMIT -> icon(node.x, node.y, 16, 0);
            default -> icon(node.x, node.y, 0, 128);
        }
        count(node.x, node.y, tile.count());
    }

    private void icon(int x, int y, int u, int v) {
        Draw.push(g);
        Draw.depth(g, 100);
        Draw.texture(g, sheet(), x, y, 16, 16, u, v, 16, 16, 256, 256);
        Draw.pop(g);
    }

    private void key(AEKey what, int x, int y) {
        AEKeyRendering.drawInGui(Minecraft.getInstance(), g, x, y, what);
    }

    /** The count at half size, right aligned over the tile's bottom. */
    private void count(int x, int y, long amount) {
        String text = TreeModel.shortCount(amount);
        Draw.push(g);
        Draw.depth(g, 200);
        Draw.scale(g, 0.5f);
        Draw.text(g, font, text, x * 2 + 32 - font.width(text), y * 2 + 22, 0xFFFFFF | 0xFF000000);
        Draw.pop(g);
    }

    //#if <=1.21.1
    static ResourceLocation sheet() {
    //#else
    static Identifier sheet() {
    //#endif
        return Draw.gui("tree/states");
    }
}
