package gtnhqol.ae2qol.server.tree;

/** A crafting plan that carries the tree noted while it was calculated (mixin on AE2's CraftingPlan). */
public interface PlanTree {

    void ae2qol$setTree(Recorder.Node root);

    Recorder.Node ae2qol$tree();
}
