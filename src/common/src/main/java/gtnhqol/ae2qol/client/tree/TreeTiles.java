package gtnhqol.ae2qol.client.tree;

import appeng.api.implementations.blockentities.PatternContainerGroup;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import gtnhqol.ae2qol.tree.CraftTree;
import gtnhqol.ae2qol.tree.TreeModel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** What each tile of the tree stands for, and what it says (GTNH's resolver tooltips). */
final class TreeTiles {

    /**
     * A tile: a request (only {@code request} set), or one step of meeting it. A step taken from stock is one stack:
     * {@code network} is whether any of that stock was the network's own, which GTNH's icon shows.
     */
    record Tile(CraftTree.Request request, CraftTree.Task task, AEKey what, long count, boolean network) {
    }

    private TreeTiles() {
    }

    static TreeModel model(CraftTree tree) {
        return new TreeModel(request(tree.root()));
    }

    private static TreeModel.Node request(CraftTree.Request request) {
        TreeModel.Node node = new TreeModel.Node(true,
                new Tile(request, null, request.what(), request.amount(), false),
                request.what().getDisplayName().getString(), false);
        for (CraftTree.Task task : request.tasks()) {
            switch (task.kind()) {
                case CraftTree.STORED -> {
                    boolean network = !task.network().isEmpty();
                    // leftovers of this plan are used first, as GTNH does
                    for (CraftTree.Amount a : task.byproducts()) {
                        node.add(step(task, a.what(), a.count(), network, "ae2qol.tree.stored", false));
                    }
                    for (CraftTree.Amount a : task.network()) {
                        node.add(step(task, a.what(), a.count(), network, "ae2qol.tree.stored", false));
                    }
                }
                case CraftTree.CRAFT -> {
                    TreeModel.Node step = step(task, request.what(), task.count(), false, "ae2qol.tree.crafting",
                            false);
                    for (CraftTree.Request input : task.inputs()) step.add(request(input));
                    node.add(step);
                }
                case CraftTree.EMIT -> node.add(step(task, request.what(), task.count(), false, "ae2qol.tree.emitter",
                        false));
                default -> node.add(step(task, request.what(), task.count(), false, "ae2qol.tree.missing", true));
            }
        }
        return node;
    }

    private static TreeModel.Node step(CraftTree.Task task, AEKey what, long count, boolean network, String kind,
            boolean missing) {
        return new TreeModel.Node(false, new Tile(null, task, what, count, network),
                Component.translatable(kind).getString(), missing);
    }

    /** The tooltip of a tile: the title in white, the other lines in gray behind a space. */
    static List<Component> tooltip(TreeModel.Node node) {
        Tile tile = (Tile) node.data;
        List<Component> lines = new ArrayList<>();
        if (tile.request() != null) {
            CraftTree.Request request = tile.request();
            lines.add(title(Component.translatable("ae2qol.tree.requested").append(": ")
                    .append(request.what().getDisplayName())));
            lines.add(line(Component.translatable("ae2qol.tree.substitutions").append(" ")
                    .append(yesNo(request.substitution()))));
            lines.add(line(Component.translatable("ae2qol.tree.bytes").append(": " + request.bytes())));
            lines.add(line(Component.translatable("ae2qol.tree.simulation").append(": ")
                    .append(yesNo(node.missing || node.hasMissing))));
            // modern AE2 has no partial calculation
            lines.add(line(Component.translatable("ae2qol.tree.incomplete").append(": ").append(yesNo(false))));
            return lines;
        }
        CraftTree.Task task = tile.task();
        switch (task.kind()) {
            case CraftTree.STORED -> {
                lines.add(title(Component.translatable("ae2qol.tree.stored").append(": " + task.count())));
                lines.add(line(Component.translatable("ae2qol.tree.stacks")
                        .append(": " + (task.network().size() + task.byproducts().size()))));
                List<CraftTree.Amount> all = new ArrayList<>(task.network());
                all.addAll(task.byproducts());
                for (CraftTree.Amount a : all) {
                    lines.add(line(Component.literal(a.count() + "x" + descriptionId(a.what()) + " (")
                            .append(a.what().getDisplayName()).append(")")));
                }
            }
            case CraftTree.CRAFT -> {
                lines.add(title(Component.translatable("ae2qol.tree.crafting")));
                lines.add(line(Component.translatable("ae2qol.tree.crafts").append(": " + task.count())));
                PatternContainerGroup machine = task.machine();
                lines.add(line(Component.translatable("ae2qol.tree.provider").append(": ")
                        .append(machine == null ? Component.empty() : machine.name())));
            }
            case CraftTree.EMIT -> lines.add(title(Component.translatable("ae2qol.tree.emitter")
                    .append(": " + task.count())));
            default -> {
                lines.add(title(Component.translatable("ae2qol.tree.simulation")));
                lines.add(line(Component.translatable("ae2qol.tree.missing").append(": " + task.count())));
            }
        }
        return lines;
    }

    private static Component title(MutableComponent text) {
        return text.withStyle(ChatFormatting.WHITE);
    }

    private static Component line(MutableComponent text) {
        return Component.literal(" ").append(text).withStyle(ChatFormatting.GRAY);
    }

    private static Component yesNo(boolean yes) {
        return Component.translatable(yes ? "ae2qol.tree.yes" : "ae2qol.tree.no");
    }

    private static String descriptionId(AEKey key) {
        if (key instanceof AEItemKey item) return item.getItem().getDescriptionId();
        return key.getId().toString();
    }
}
