package gtnhqol.ae2qol.client.ae2;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.client.gui.me.common.MEStorageScreen;
import appeng.client.gui.me.items.CraftingTermScreen;
import appeng.client.gui.me.items.PatternEncodingTermScreen;
import appeng.menu.me.common.GridInventoryEntry;
import appeng.menu.me.common.MEStorageMenu;
import codechicken.nei.api.API;
import codechicken.nei.api.IBookmarkContainerHandler;
import codechicken.nei.api.RecipeInfo;
import gtnhqol.ae2qol.AE2QoL;
import gtnhqol.ae2qol.Batches;
import gtnhqol.ae2qol.Net;
import gtnhqol.ae2qol.client.Client;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

/** What NEI Rewrite's own API adds. Only loaded when NEI is there. */
public final class NeiCompat {

    private NeiCompat() {
    }

    /** NEI bookmarks count and pull the network's items (NEINeeConfig, nei/NEETerminalBookmarkContainerHandler). */
    public static void register() {
        IBookmarkContainerHandler handler = new IBookmarkContainerHandler() {
            @Override
            public List<ItemStack> getStorageStacks(AbstractContainerScreen<?> screen) {
                return stored(screen);
            }

            @Override
            public void pullBookmarkItemsFromContainer(AbstractContainerScreen<?> screen, List<ItemStack> wanted) {
                pull(wanted);
            }
        };
        // NEI looks a screen up by its exact class
        API.registerBookmarkContainerHandler(classOf(MEStorageScreen.class), handler);
        API.registerBookmarkContainerHandler(classOf(CraftingTermScreen.class), handler);
        API.registerBookmarkContainerHandler(classOf(PatternEncodingTermScreen.class), handler);
        fluidAmounts();
        NeiMarks.register();
    }

    /** Whether this NEI tells what its recipe window shows: the released 1.4.2 and older don't. */
    private static final boolean RECIPE_WINDOW = Arrays.stream(API.class.getMethods())
            .anyMatch(method -> method.getName().equals("getVisibleRecipes"));

    static boolean recipeWindowOpen() {
        return RECIPE_WINDOW && !API.getVisibleRecipes().isEmpty();
    }

    // getVisibleRecipes, closeRecipes, addTooltipLines and addSlotMarks are newer than the released NEI: they are
    // checked for or called by name, and an older NEI simply goes without.

    /** Closes NEI's recipe window, so that the terminal under it shows. */
    static void closeRecipes() {
        try {
            API.class.getMethod("closeRecipes").invoke(null);
        } catch (NoSuchMethodException olderNei) {
            AE2QoL.LOGGER.debug("This NEI cannot close its recipe window");
        } catch (ReflectiveOperationException e) {
            AE2QoL.LOGGER.debug("Could not close NEI's recipe window", e);
        }
    }

    /** "Amount in System" for the fluids in NEI's own tooltips; items get it from the game's tooltip. */
    private static void fluidAmounts() {
        try {
            Class<?> type = Class.forName("codechicken.nei.api.TooltipLines", false, API.class.getClassLoader());
            Object provider = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
                if (method.getDeclaringClass() == Object.class) {
                    return switch (method.getName()) {
                        case "equals" -> proxy == args[0];
                        case "hashCode" -> System.identityHashCode(proxy);
                        default -> "ae2qol fluid amounts";
                    };
                }
                if (args[1] instanceof Fluid fluid) {
                    List<Component> lines = new ArrayList<>();
                    AmountTooltips.neiFluid(fluid, lines);
                    @SuppressWarnings("unchecked")
                    Consumer<Component> out = (Consumer<Component>) args[2];
                    lines.forEach(out);
                }
                return null;
            });
            API.class.getMethod("addTooltipLines", type).invoke(null, provider);
        } catch (ClassNotFoundException | NoSuchMethodException olderNei) {
            AE2QoL.LOGGER.debug("This NEI takes no tooltip lines");
        } catch (ReflectiveOperationException e) {
            AE2QoL.LOGGER.debug("Could not add lines to NEI's tooltips", e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Class<? extends AbstractContainerScreen<?>> classOf(Class<?> screen) {
        return (Class<? extends AbstractContainerScreen<?>>) screen;
    }

    private static List<ItemStack> stored(AbstractContainerScreen<?> screen) {
        List<ItemStack> stacks = new ArrayList<>();
        if (!(screen.getMenu() instanceof MEStorageMenu menu)) return stacks;
        for (GridInventoryEntry entry : Repo.entries(menu)) {
            if (entry.getStoredAmount() > 0 && entry.getWhat() instanceof AEItemKey key) {
                stacks.add(key.toStack((int) Math.min(entry.getStoredAmount(), Integer.MAX_VALUE)));
            }
        }
        return stacks;
    }

    private static void pull(List<ItemStack> wanted) {
        if (wanted.isEmpty() || !Client.platform.serverHasMod()) return;
        RegistryAccess registries = Minecraft.getInstance().level.registryAccess();
        List<byte[]> entries = new ArrayList<>();
        for (ItemStack stack : wanted.subList(0, Math.min(wanted.size(), Net.MAX_PULL))) {
            FriendlyByteBuf entry = Net.buffer(registries);
            Net.writeStack(entry, stack.copyWithCount(1));
            entry.writeVarInt(stack.getCount());
            entries.add(Net.bytes(entry));
        }
        for (List<byte[]> batch : Batches.split(entries, Net.MAX_BYTES)) {
            FriendlyByteBuf buf = Net.message(Net.BOOKMARK_PULL, registries);
            buf.writeVarInt(batch.size());
            batch.forEach(buf::writeBytes);
            Client.platform.sendToServer(Net.bytes(buf));
        }
    }

    /** NEI's facts about the recipe it is showing with these inputs and outputs. */
    static Encoder.Facts facts(List<List<GenericStack>> inputs, List<GenericStack> outputs) {
        if (!RECIPE_WINDOW) return Encoder.Facts.NONE;
        for (RecipeInfo info : API.getVisibleRecipes()) {
            List<Integer> used = new ArrayList<>();
            for (int i = 0; i < inputs.size(); i++) {
                if (!inputs.get(i).isEmpty()) used.add(i);
            }
            if (!fits(info, inputs, used, outputs)) continue;
            Set<Integer> unused = new HashSet<>();
            for (int i = 0; i < Math.min(used.size(), info.inputFacts().size()); i++) {
                if (!info.inputFacts().get(i).consumed()) unused.add(used.get(i));
            }
            Set<Integer> chance = new HashSet<>();
            for (int i = 0; i < Math.min(outputs.size(), info.outputFacts().size()); i++) {
                if (info.outputFacts().get(i).chanced()) chance.add(i);
            }
            return new Encoder.Facts(unused, chance);
        }
        return Encoder.Facts.NONE;
    }

    private static boolean fits(RecipeInfo info, List<List<GenericStack>> inputs, List<Integer> used,
            List<GenericStack> outputs) {
        if (info.inputs().size() != used.size() || info.outputs().size() != outputs.size()) return false;
        for (int i = 0; i < used.size(); i++) {
            if (!holds(info.inputs().get(i), inputs.get(used.get(i)))) return false;
        }
        for (int i = 0; i < outputs.size(); i++) {
            if (!holds(List.of(info.outputs().get(i)), List.of(outputs.get(i)))) return false;
        }
        return true;
    }

    /** Whether NEI's stacks for a slot share an item with ours; a fluid has no item to compare. */
    private static boolean holds(List<ItemStack> shown, List<GenericStack> ours) {
        boolean items = false;
        for (GenericStack stack : ours) {
            if (!(stack.what() instanceof AEItemKey key)) continue;
            items = true;
            for (ItemStack other : shown) {
                if (Repo.same(key.toStack(), other)) return true;
            }
        }
        return !items;
    }
}
