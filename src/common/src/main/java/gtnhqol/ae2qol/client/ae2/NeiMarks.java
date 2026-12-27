package gtnhqol.ae2qol.client.ae2;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.GenericStack;
import appeng.menu.me.common.MEStorageMenu;
import appeng.menu.me.items.CraftingTermMenu;
import appeng.menu.me.items.PatternEncodingTermMenu;
import codechicken.nei.api.API;
import codechicken.nei.api.RecipeInfo;
import gtnhqol.ae2qol.AE2QoL;
import gtnhqol.ae2qol.client.Draw;
import gtnhqol.ae2qol.client.Keys;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
//#if <=1.21.1
import net.minecraft.client.gui.GuiGraphics;
//#else
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#endif

/**
 * The marks of {@link Marks} in NEI Rewrite's recipe window, which NEI takes through its own API while the mouse is on
 * "+". Over an AE2 terminal NEI draws none of its own, so every input gets one here. The API is newer than the NEI this
 * is built against: it is reached by name, and an older NEI simply goes without.
 */
public final class NeiMarks {

    /** What the last frame marked, one "item kind" per slot; the test driver reads it. */
    public static final List<String> lastMarks = new ArrayList<>();

    /** One input slot as NEI describes it (codechicken.nei.api.SlotMarks.Slot). */
    private record Spot(RecipeInfo recipe, int input, ItemStack stack, int x, int y, boolean background, int iconX,
            int iconY, boolean showPresent) {
    }

    private static RecipeInfo recipe;
    private static int lastInput;
    private static Tracker tracker;
    private static Method fluidOf;

    private NeiMarks() {
    }

    /** Leaving the world: the tracker holds its terminal's menu. */
    public static void reset() {
        recipe = null;
        lastInput = 0;
        tracker = null;
        lastMarks.clear();
    }

    static void register() {
        try {
            ClassLoader loader = API.class.getClassLoader();
            Class<?> type = Class.forName("codechicken.nei.api.SlotMarks", false, loader);
            Class<?> slot = Class.forName("codechicken.nei.api.SlotMarks$Slot", false, loader);
            Method[] parts = new Method[9];
            String[] names = {"recipe", "input", "stack", "x", "y", "style", "iconX", "iconY", "showPresent"};
            for (int i = 0; i < names.length; i++) parts[i] = slot.getMethod(names[i]);
            Object marks = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
                if (method.getDeclaringClass() == Object.class) {
                    return switch (method.getName()) {
                        case "equals" -> proxy == args[0];
                        case "hashCode" -> System.identityHashCode(proxy);
                        default -> "ae2qol slot marks";
                    };
                }
                Object[] value = new Object[parts.length];
                for (int i = 0; i < parts.length; i++) value[i] = parts[i].invoke(args[1]);
                Spot spot = new Spot((RecipeInfo) value[0], (int) value[1], (ItemStack) value[2], (int) value[3],
                        (int) value[4], ((Enum<?>) value[5]).name().equals("BACKGROUND"), (int) value[6], (int) value[7],
                        (boolean) value[8]);
                //#if <=1.21.1
                return draw((GuiGraphics) args[0], spot);
                //#else
                return draw((GuiGraphicsExtractor) args[0], spot);
                //#endif
            });
            API.class.getMethod("addSlotMarks", type).invoke(null, marks);
        } catch (ClassNotFoundException | NoSuchMethodException olderNei) {
            AE2QoL.LOGGER.debug("This NEI takes no marks on its recipes");
        } catch (ReflectiveOperationException e) {
            AE2QoL.LOGGER.debug("Could not add marks to NEI's recipes", e);
        }
    }

    //#if <=1.21.1
    private static boolean draw(GuiGraphics g, Spot spot) {
    //#else
    private static boolean draw(GuiGraphicsExtractor g, Spot spot) {
    //#endif
        Player player = Minecraft.getInstance().player;
        if (player == null || !(player.containerMenu instanceof MEStorageMenu menu)) return false;
        if (!(menu instanceof PatternEncodingTermMenu) && !(menu instanceof CraftingTermMenu)) return false;
        // NEI goes through the inputs in order every frame: a number that does not rise starts a new one
        if (tracker == null || spot.recipe() != recipe || spot.input() <= lastInput) {
            recipe = spot.recipe();
            tracker = new Tracker(menu, inputs(recipe));
            lastMarks.clear();
        }
        lastInput = spot.input();
        if (spot.input() >= tracker.needs.size()) return false;
        Tracker.Need need = tracker.needs.get(spot.input());
        if (need.alternatives.isEmpty()) return false;

        boolean present = need.present();
        boolean helping = Keys.down(Keys.preview) || Keys.down(Keys.nopreview);
        // NotEnoughEnergistics' own mark for what the network can craft (nei/NEETerminalOverlayButton)
        boolean own = need.craftable != null && (!(menu instanceof CraftingTermMenu) || helping && !present);
        if (!own && present && !spot.showPresent()) return false;
        String kind;
        if (spot.background()) {
            // the box is NotEnoughEnergistics'; green and red are NEI's own, as it draws them over a crafting table
            int color = own ? 0x660000AA : present ? 0x8000AA00 : 0x80AA0000;
            g.fill(spot.x(), spot.y(), spot.x() + 16, spot.y() + 16, color);
            kind = own ? "box" : present ? "green" : "red";
        } else if (own) {
            Draw.texture(g, Draw.gui("states"), spot.x() + 8, spot.y() + 8, 8, 8, present ? 24 : 16, 36, 8, 8, 256, 256);
            kind = present ? "check" : "cross";
        } else {
            Draw.texture(g, Draw.gui("item_status_icon"), spot.iconX(), spot.iconY(), 8, 8, 0, present ? 16 : 0, 16, 16,
                    16, 32);
            kind = present ? "present" : "missing";
        }
        lastMarks.add(BuiltInRegistries.ITEM.getKey(spot.stack().getItem()) + " " + kind);
        return true;
    }

    /** The stacks each input accepts, as AE2 keys; NEI shows a fluid as an item of its own, counted in mB. */
    private static List<List<GenericStack>> inputs(RecipeInfo info) {
        List<List<GenericStack>> inputs = new ArrayList<>();
        for (List<ItemStack> options : info.inputs()) {
            List<GenericStack> stacks = new ArrayList<>();
            for (ItemStack option : options) {
                if (option.isEmpty()) continue;
                Fluid fluid = fluid(option);
                GenericStack stack = fluid != null
                        ? new GenericStack(AEFluidKey.of(fluid),
                                Math.max(1, option.getCount()) * (long) AEFluidKey.AMOUNT_BUCKET / 1000)
                        : GenericStack.fromItemStack(option);
                if (stack != null) stacks.add(stack);
            }
            inputs.add(stacks);
        }
        return inputs;
    }

    private static Fluid fluid(ItemStack shown) {
        try {
            if (fluidOf == null) {
                fluidOf = Class.forName("codechicken.nei.item.FluidDisplay", false, API.class.getClassLoader())
                        .getMethod("fluidOf", ItemStack.class);
            }
            return (Fluid) fluidOf.invoke(null, shown);
        } catch (ReflectiveOperationException e) {
            AE2QoL.LOGGER.debug("Could not ask NEI for the fluid of {}", shown, e);
            return null;
        }
    }
}
