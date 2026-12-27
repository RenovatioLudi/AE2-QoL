package gtnhqol.ae2qol.mixin;

import gtnhqol.ae2qol.server.tree.PlanTree;
import gtnhqol.ae2qol.server.tree.Recorder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;

/** A plan keeps the tree noted while it was calculated. */
@Pseudo
@Mixin(targets = "appeng.crafting.CraftingPlan", remap = false)
public class CraftingPlanMixin implements PlanTree {

    @Unique
    private Recorder.Node ae2qol$tree;

    @Override
    public void ae2qol$setTree(Recorder.Node root) {
        ae2qol$tree = root;
    }

    @Override
    public Recorder.Node ae2qol$tree() {
        return ae2qol$tree;
    }
}
