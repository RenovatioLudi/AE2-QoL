package gtnhqol.ae2qol.client.ae2;

import appeng.api.stacks.GenericStack;
import appeng.client.gui.implementations.AESubScreen;
import appeng.client.gui.me.common.MEStorageScreen;
import appeng.client.gui.me.crafting.CraftAmountScreen;
import appeng.client.gui.me.crafting.CraftConfirmScreen;
import gtnhqol.ae2qol.client.tree.CraftTreeScreen;
import appeng.client.gui.me.crafting.CraftErrorScreen;
import appeng.helpers.InventoryAction;
import appeng.menu.me.common.GridInventoryEntry;
import appeng.menu.me.common.MEStorageMenu;
import appeng.menu.me.crafting.CraftAmountMenu;
import gtnhqol.ae2qol.Net;
import gtnhqol.ae2qol.client.Client;
import gtnhqol.ae2qol.client.Draw;
import gtnhqol.ae2qol.client.Keys;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Ctrl or Alt held on "+": orders the result, or the missing ingredients one confirmation after another
 * (NotEnoughEnergistics nei/NEECraftingPreviewHandler). The orders go through AE2's own craft amount and confirm
 * screens; this follows them from the client tick.
 */
public final class CraftHelp {

    private enum Step {
        IDLE,
        /** The amount screen for the result is open or on its way. */
        ASKING,
        /** Waiting for the terminal to ask for the next missing ingredient. */
        NEXT,
        /** Waiting for that ingredient's amount screen. */
        OPENING,
        /** Waiting for that ingredient's confirm screen to finish. */
        CONFIRMING
    }

    /** How long a screen or the network's list may take to arrive, in ticks. */
    private static final int TIMEOUT = 200;

    private static final Deque<GenericStack> queue = new ArrayDeque<>();
    private static Step step = Step.IDLE;
    private static int ticks;
    private static boolean auto;
    private static boolean seen;
    private static Tracker tracker;
    private static long resultCount;

    private CraftHelp() {
    }

    public static void reset() {
        queue.clear();
        step = Step.IDLE;
        ticks = 0;
        auto = false;
        seen = false;
        tracker = null;
    }

    private static void go(Step next) {
        step = next;
        ticks = 0;
        seen = false;
    }

    /** The recipe's result: what its first output slot shows, or null. */
    static GenericStack result(IRecipeSlotsView slots) {
        return first(slots.getSlotViews(RecipeIngredientRole.OUTPUT));
    }

    private static GenericStack first(List<IRecipeSlotView> views) {
        for (IRecipeSlotView view : views) {
            GenericStack stack = Viewer.shown(view);
            if (stack != null) return stack;
        }
        return null;
    }

    /** Takes over a click on "+" when a crafting help key is held and there is something to order. */
    static boolean handle(MEStorageMenu menu, IRecipeSlotsView slots) {
        boolean now = Keys.down(Keys.nopreview);
        if (!now && !Keys.down(Keys.preview)) return false;
        reset();
        auto = now;
        GenericStack result = result(slots);
        if (result != null) {
            GridInventoryEntry craftable = Repo.craftable(menu, result.what());
            if (craftable != null) {
                if (now) {
                    queue.add(new GenericStack(craftable.getWhat(), result.amount()));
                    go(Step.NEXT);
                } else {
                    menu.handleInteraction(craftable.getSerial(), InventoryAction.AUTO_CRAFT);
                }
                return true;
            }
        }
        Tracker count = new Tracker(menu, slots);
        List<GenericStack> missing = count.toCraft();
        if (missing.isEmpty()) return false;
        if (now) {
            queue.addAll(missing);
            go(Step.NEXT);
            return true;
        }
        GenericStack target = result != null ? result : first(slots.getSlotViews().stream()
                .filter(view -> view.getRole() != RecipeIngredientRole.INPUT
                        && view.getRole() != RecipeIngredientRole.OUTPUT)
                .toList());
        if (target == null) return false;
        ask(menu, target, count, missing);
        return true;
    }

    /** Opens AE2's amount screen for the result, so the missing ingredients can be ordered for that many crafts. */
    private static void ask(MEStorageMenu menu, GenericStack target, Tracker count, List<GenericStack> missing) {
        tracker = count;
        resultCount = Math.max(1, target.amount());
        GridInventoryEntry entry = Repo.entry(menu, target.what());
        byte[] open = entry == null && Client.platform.serverHasMod() ? openAmount(target) : null;
        if (entry != null) {
            menu.handleInteraction(entry.getSerial(), InventoryAction.AUTO_CRAFT);
            go(Step.ASKING);
        } else if (open != null && open.length <= Net.MAX_BYTES) {
            // AE2 only opens the screen for something its list holds, so our server side opens it
            Client.platform.sendToServer(open);
            go(Step.ASKING);
        } else {
            // no way to ask for an amount: order what one craft is missing
            queue.addAll(missing);
            go(Step.NEXT);
        }
    }

    private static byte[] openAmount(GenericStack target) {
        FriendlyByteBuf buf = Net.message(Net.OPEN_AMOUNT, Minecraft.getInstance().level.registryAccess());
        Net.writeStack(buf, GenericStack.wrapInItemStack(target.what(), 1));
        return Net.bytes(buf);
    }

    /**
     * The amount screen's next button. Returns true when the missing ingredients are ordered instead, for as many crafts
     * as the amount needs.
     */
    public static boolean amountConfirmed(int amount) {
        if (step != Step.ASKING || tracker == null || amount <= 0) return false;
        long crafts = amount / resultCount + (amount % resultCount == 0 ? 0 : 1);
        if (!tracker.setCrafts(crafts)) {
            reset();
            return true;
        }
        List<GenericStack> missing = tracker.toCraft();
        if (missing.isEmpty()) {
            reset();
            return false;
        }
        auto |= Keys.shift();
        tracker = null;
        queue.addAll(missing);
        go(Step.NEXT);
        AESubScreen.goBack();
        return true;
    }

    public static void tick() {
        if (step == Step.IDLE) return;
        Screen screen = Draw.screen();
        Minecraft mc = Minecraft.getInstance();
        if (screen == null || mc.player == null) {
            reset();
            return;
        }
        ticks++;
        switch (step) {
            case ASKING -> {
                if (screen instanceof CraftAmountScreen) seen = true;
                else if (seen || ticks > TIMEOUT) reset();
            }
            case NEXT -> next(screen, mc);
            case OPENING -> {
                if (screen instanceof CraftAmountScreen && mc.player.containerMenu instanceof CraftAmountMenu menu) {
                    GenericStack request = queue.poll();
                    menu.confirm((int) Math.min(request.amount(), Integer.MAX_VALUE), false, auto);
                    go(Step.CONFIRMING);
                } else if (ticks > TIMEOUT) {
                    reset();
                }
            }
            case CONFIRMING -> {
                if (screen instanceof CraftConfirmScreen || screen instanceof CraftErrorScreen
                        || CraftTreeScreen.isView(screen)) {
                    seen = true;
                    ticks = 0;
                } else if ((seen || auto) && screen instanceof MEStorageScreen<?>) {
                    // a job that starts by itself may open and close the confirm screen between two ticks
                    if (queue.isEmpty()) reset();
                    else go(Step.NEXT);
                } else if (seen && screen instanceof CraftAmountScreen || ticks > TIMEOUT) {
                    // the confirm screen's back button: the rest is dropped
                    reset();
                }
            }
            default -> {
            }
        }
    }

    private static void next(Screen screen, Minecraft mc) {
        GenericStack request = queue.peek();
        if (request == null || ticks > TIMEOUT) {
            reset();
            return;
        }
        if (!(screen instanceof MEStorageScreen<?>) || !(mc.player.containerMenu instanceof MEStorageMenu menu)) return;
        // the list arrives a few ticks after the terminal reopens
        GridInventoryEntry entry = Repo.craftable(menu, request.what());
        if (entry == null) return;
        menu.handleInteraction(entry.getSerial(), InventoryAction.AUTO_CRAFT);
        go(Step.OPENING);
    }
}
