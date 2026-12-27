package gtnhqol.ae2qol.client.ae2;

import appeng.api.stacks.GenericStack;
import appeng.menu.me.common.MEStorageMenu;
import appeng.menu.me.items.CraftingTermMenu;
import gtnhqol.ae2qol.client.Draw;
import gtnhqol.ae2qol.client.Keys;
import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
//#if <=1.21.1
import net.minecraft.client.gui.GuiGraphics;
//#else
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#endif

/**
 * What the mouse over "+" shows on an AE2 terminal, in place of AE2's red and blue slot highlights: NEI's present and
 * missing marks, NotEnoughEnergistics' check and cross for craftable ingredients (nei/NEETerminalOverlayButton), and
 * the crafting help hints while Alt is held.
 */
final class Marks implements IRecipeTransferError {

    private final MEStorageMenu menu;
    private final IRecipeSlotsView slots;
    private final IRecipeTransferError original;
    private final Type type;

    private Marks(MEStorageMenu menu, IRecipeSlotsView slots, IRecipeTransferError original, Type type) {
        this.menu = menu;
        this.slots = slots;
        this.original = original;
        this.type = type;
    }

    static IRecipeTransferError wrap(MEStorageMenu menu, IRecipeSlotsView slots, IRecipeTransferError original) {
        if (original != null && original.getType() == Type.INTERNAL) return original;
        Type type = original == null ? Type.COSMETIC : original.getType();
        // AE2 greys "+" out when it can place nothing, but the result itself can still be ordered
        if (type == Type.USER_FACING && resultCraftable(menu, slots)) type = Type.COSMETIC;
        return new Marks(menu, slots, original, type);
    }

    static boolean resultCraftable(MEStorageMenu menu, IRecipeSlotsView slots) {
        GenericStack result = CraftHelp.result(slots);
        return result != null && Repo.craftable(menu, result.what()) != null;
    }

    @Override
    public Type getType() {
        return type;
    }

    @Override
    public int getButtonHighlightColor() {
        return original == null ? 0 : original.getButtonHighlightColor();
    }

    @Override
    public int getMissingCountHint() {
        return original == null ? -1 : original.getMissingCountHint();
    }

    //#if <=1.21.1
    @Override
    public void showError(GuiGraphics g, int mouseX, int mouseY, IRecipeSlotsView view, int recipeX, int recipeY) {
        draw(g, recipeX, recipeY);
    }
    //#else
    @Override
    public void showError(GuiGraphicsExtractor g, int mouseX, int mouseY, IRecipeSlotsView view, int recipeX,
            int recipeY) {
        draw(g, recipeX, recipeY);
    }
    //#endif

    //#if >=26.4
    @Override
    public void showError(GuiGraphicsExtractor g, IRecipeSlotsView view, int recipeX, int recipeY) {
        draw(g, recipeX, recipeY);
    }
    //#endif

    //#if <=1.21.1
    private void draw(GuiGraphics g, int recipeX, int recipeY) {
    //#else
    private void draw(GuiGraphicsExtractor g, int recipeX, int recipeY) {
    //#endif
        Tracker tracker = new Tracker(menu, slots);
        boolean crafting = menu instanceof CraftingTermMenu;
        boolean helping = Keys.down(Keys.preview) || Keys.down(Keys.nopreview);
        Draw.raise(g);
        for (Tracker.Need need : tracker.needs) {
            if (!(need.slot instanceof IRecipeSlotDrawable drawable)) continue;
            Rect2i area = drawable.getAreaIncludingBackground();
            // the mark takes the bottom right quarter of the 16x16 item
            int x = recipeX + area.getX() + (area.getWidth() - 16) / 2 + 8;
            int y = recipeY + area.getY() + (area.getHeight() - 16) / 2 + 8;
            boolean own = need.craftable != null && (!crafting || helping && !need.present());
            if (own) {
                Draw.texture(g, Draw.gui("states"), x, y, 8, 8, need.present() ? 24 : 16, 36, 8, 8, 256, 256);
            } else {
                Draw.texture(g, Draw.gui("item_status_icon"), x, y, 8, 8, 0, need.present() ? 16 : 0, 16, 16, 16, 32);
            }
        }
        Draw.lower(g);
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip) {
        // AE2's own lines stay; JEI adds "Move Items" only when there is no error at all, and ours is one
        if (original != null) original.getTooltip(tooltip);
        else tooltip.add((FormattedText) Component.translatable("jei.tooltip.transfer"));
        for (Component line : hints()) tooltip.add((FormattedText) line);
    }

    /** NEI's hotkey lines for "+", shown while Alt is held, shortest key first. */
    private List<Component> hints() {
        List<Component> lines = new ArrayList<>();
        if (!Keys.alt()) return lines;
        Tracker tracker = new Tracker(menu, slots);
        for (Tracker.Need need : tracker.needs) {
            if (need.craftable == null && !need.present()) return lines;
        }
        String key = resultCraftable(menu, slots) ? ".result" : "";
        List<String[]> entries = new ArrayList<>();
        add(entries, Keys.preview, "ae2qol.hint.preview" + key);
        add(entries, Keys.nopreview, "ae2qol.hint.nopreview" + key);
        entries.sort((a, b) -> a[0].length() != b[0].length() ? a[0].length() - b[0].length() : a[0].compareTo(b[0]));
        for (String[] entry : entries) lines.add(Draw.hint(entry[0], Component.translatable(entry[1])));
        return lines;
    }

    private static void add(List<String[]> entries, KeyMapping mapping, String text) {
        String key = Keys.name(mapping);
        if (key != null) entries.add(new String[] {key + " + " + Component.translatable("ae2qol.key.lmb").getString(), text});
    }
}
