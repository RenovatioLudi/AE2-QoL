package gtnhqol.ae2qol.mixin;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.crafting.execution.CraftingCpuHelper;
import appeng.crafting.execution.InputTemplate;
import appeng.crafting.inv.ChildCraftingSimulationState;
import appeng.crafting.inv.CraftingSimulationState;
import appeng.crafting.inv.ICraftingInventory;
import gtnhqol.ae2qol.server.tree.Recorder;
import gtnhqol.ae2qol.server.tree.TreeCapture;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** One node of AE2's calculation: what it was asked for and how it got it ({@link Recorder}). */
@Pseudo
@Mixin(targets = "appeng.crafting.CraftingTreeNode", remap = false)
public class CraftingTreeNodeMixin {

    @Shadow(remap = false)
    @Final
    private AEKey what;

    @Shadow(remap = false)
    @Final
    private long amount;

    @Shadow(remap = false)
    @Final
    IPatternDetails.IInput parentInput;

    @Inject(method = "request", at = @At("HEAD"), remap = false)
    private void ae2qol$enter(CraftingSimulationState inv, long requested, KeyCounter containers, CallbackInfo ci) {
        Recorder recorder = TreeCapture.current();
        if (recorder != null) {
            recorder.enter(this, what, amount, parentInput != null && parentInput.getPossibleInputs().length > 1,
                    requested);
        }
    }

    @Inject(method = "request", at = @At("RETURN"), remap = false)
    private void ae2qol$exit(CraftingSimulationState inv, long requested, KeyCounter containers, CallbackInfo ci) {
        Recorder recorder = TreeCapture.current();
        if (recorder != null) recorder.exit();
    }

    @Redirect(method = "request", at = @At(value = "INVOKE",
            target = "Lappeng/crafting/execution/CraftingCpuHelper;extractTemplates(Lappeng/crafting/inv/ICraftingInventory;Lappeng/crafting/execution/InputTemplate;J)J"),
            remap = false)
    private long ae2qol$fromStock(ICraftingInventory inv, InputTemplate template, long multiplier) {
        long got = CraftingCpuHelper.extractTemplates(inv, template, multiplier);
        Recorder recorder = TreeCapture.current();
        if (recorder != null && got > 0) recorder.stored(template.key(), got * template.amount());
        return got;
    }

    @Redirect(method = "request", at = @At(value = "INVOKE",
            target = "Lappeng/crafting/inv/CraftingSimulationState;emitItems(Lappeng/api/stacks/AEKey;J)V"), remap = false)
    private void ae2qol$emitted(CraftingSimulationState inv, AEKey key, long items) {
        inv.emitItems(key, items);
        Recorder recorder = TreeCapture.current();
        if (recorder != null) recorder.emitted(items);
    }

    @Redirect(method = "request", at = @At(value = "INVOKE",
            target = "Lappeng/crafting/inv/CraftingSimulationState;extract(Lappeng/api/stacks/AEKey;JLappeng/api/config/Actionable;)J"),
            remap = false)
    private long ae2qol$takeCrafted(CraftingSimulationState inv, AEKey key, long items, Actionable mode) {
        long got = inv.extract(key, items, mode);
        Recorder recorder = TreeCapture.current();
        if (recorder != null && got > 0) recorder.taken(key, got);
        return got;
    }

    // With several patterns for one thing, AE2 tries each on a copy of the inventory and keeps it only if it helped.

    @Inject(method = "request", at = @At(value = "INVOKE",
            target = "Lappeng/crafting/CraftingTreeProcess;request(Lappeng/crafting/inv/CraftingSimulationState;J)V",
            ordinal = 1), remap = false)
    private void ae2qol$attempt(CraftingSimulationState inv, long requested, KeyCounter containers, CallbackInfo ci) {
        Recorder recorder = TreeCapture.current();
        if (recorder != null) recorder.attempt();
    }

    @Redirect(method = "request", at = @At(value = "INVOKE",
            target = "Lappeng/crafting/inv/ChildCraftingSimulationState;extract(Lappeng/api/stacks/AEKey;JLappeng/api/config/Actionable;)J"),
            remap = false)
    private long ae2qol$takeFromAttempt(ChildCraftingSimulationState child, AEKey key, long items, Actionable mode) {
        long got = child.extract(key, items, mode);
        Recorder recorder = TreeCapture.current();
        if (recorder != null) {
            if (got > 0) recorder.taken(key, got);
            else recorder.discarded();
        }
        return got;
    }

    @Inject(method = "request", at = @At(value = "INVOKE",
            target = "Lappeng/crafting/inv/ChildCraftingSimulationState;applyDiff(Lappeng/crafting/inv/CraftingSimulationState;)V"),
            remap = false)
    private void ae2qol$applied(CraftingSimulationState inv, long requested, KeyCounter containers, CallbackInfo ci) {
        Recorder recorder = TreeCapture.current();
        if (recorder != null) recorder.applied();
    }

    /** The catch block of an attempt that failed. */
    @Inject(method = "request", at = @At(value = "FIELD", target = "Lappeng/crafting/CraftingTreeProcess;possible:Z",
            opcode = Opcodes.PUTFIELD, ordinal = 1), remap = false)
    private void ae2qol$failed(CraftingSimulationState inv, long requested, KeyCounter containers, CallbackInfo ci) {
        Recorder recorder = TreeCapture.current();
        if (recorder != null) recorder.discarded();
    }
}
