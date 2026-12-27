package gtnhqol.ae2qol.client.ae2;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.implementations.InterfaceScreen;
import appeng.client.gui.me.items.PatternEncodingTermScreen;
import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.menu.slot.FakeSlot;
import appeng.parts.encoding.EncodingMode;
import gtnhqol.ae2qol.AE2QoL;
import gtnhqol.ae2qol.Config;
import gtnhqol.ae2qol.client.Draw;
import gtnhqol.ae2qol.client.Keys;
import gtnhqol.ae2qol.mixin.ContainerScreenAccessor;
//#if >1.21.1
import gtnhqol.ae2qol.mixin.DeferredTooltipAccessor;
//#endif
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
//#if <=1.21.1
import net.minecraft.client.gui.GuiGraphics;
//#else
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#endif

/**
 * Editing a filled pattern with the wheel, and the tooltip that lists a slot's other ingredients
 * (NotEnoughEnergistics client/GuiEventHandler; the grid is NEI's ItemsTooltipLineHandler).
 */
public final class PatternScreen {

    private static final int CELL = 18;
    private static final int COLUMNS = 11;
    private static final int ROWS = 4;

    /** The lines of the last tooltip drawn here, which the test driver reads. */
    public static List<Component> lastLines = List.of();

    private static double wheel;

    private PatternScreen() {
    }

    /** One wheel step over a screen. True when it changed, or was meant for, a pattern slot. */
    public static boolean scroll(double x, double y) {
        if (!(Draw.screen() instanceof PatternEncodingTermScreen<?> screen)) return false;
        // NEI's recipe window lies over the terminal and takes the wheel; GTNH's is a screen of its own
        if (AE2QoL.neiLoaded() && NeiCompat.recipeWindowOpen()) return false;
        PatternEncodingTermMenu menu = (PatternEncodingTermMenu) screen.getMenu();
        if (!(screen.getSlotUnderMouse() instanceof FakeSlot slot) || !patternSlot(menu, slot)) return false;
        boolean ingredient = Keys.down(Keys.ingredient);
        if (!ingredient && !Keys.down(Keys.count)) return false;
        // Shift turns the wheel sideways on some systems
        double turn = y != 0 ? y : x;
        if (wheel * turn < 0) wheel = 0;
        wheel += turn;
        int steps = (int) wheel;
        wheel -= steps;
        if (steps == 0) return true;
        if (ingredient) choose(menu, slot, steps);
        else if (menu.getMode() == EncodingMode.PROCESSING) count(slot, steps);
        return true;
    }

    private static boolean patternSlot(PatternEncodingTermMenu menu, FakeSlot slot) {
        return Arrays.asList(menu.getProcessingInputSlots()).contains(slot)
                || Arrays.asList(menu.getProcessingOutputSlots()).contains(slot)
                || Arrays.asList(menu.getCraftingGridSlots()).contains(slot);
    }

    private static void count(FakeSlot slot, int steps) {
        GenericStack held = GenericStack.fromItemStack(slot.getItem());
        if (held == null) return;
        // one step is one item or one mB: AE2 on Fabric keeps fluids in droplets, 81 to the mB
        long step = Math.max(1, held.what().getType().getAmountPerUnit() / 1000);
        put(slot, GenericStack.wrapInItemStack(held.what(), Math.max(step, held.amount() + steps * step)));
    }

    /** Wheel up takes the previous ingredient, down the next, in every slot that holds the same one. */
    private static void choose(PatternEncodingTermMenu menu, FakeSlot slot, int steps) {
        List<GenericStack> choices = Choices.of(slot);
        if (choices == null || choices.size() < 2) return;
        GenericStack current = GenericStack.fromItemStack(slot.getItem());
        int at = Choices.indexOf(choices, current);
        GenericStack base = choices.get(at);
        GenericStack next = choices.get(Math.floorMod(at - steps, choices.size()));
        boolean crafting = menu.getMode() != EncodingMode.PROCESSING;
        FakeSlot[] targets = Config.get().other.allowSynchronousSwitchIngredient
                ? (crafting ? menu.getCraftingGridSlots() : menu.getProcessingInputSlots())
                : new FakeSlot[] {slot};
        for (FakeSlot target : targets) {
            GenericStack held = GenericStack.fromItemStack(target.getItem());
            List<GenericStack> others = Choices.of(target);
            if (held == null || others == null || Choices.indexOf(others, next) < 0
                    || !Repo.sameData(held.what(), current.what())) {
                continue;
            }
            // a count that is a multiple of the recipe's keeps the multiple
            long amount = base.amount() > 0 && held.amount() % base.amount() == 0
                    ? next.amount() * (held.amount() / base.amount())
                    : held.amount();
            put(target, crafting && next.what() instanceof AEItemKey key ? key.toStack()
                    : GenericStack.wrapInItemStack(next.what(), amount));
        }
    }

    private static void put(FakeSlot slot, ItemStack stack) {
        slot.setFilterTo(stack);
        slot.set(stack);
    }

    /**
     * Draws the tooltip of a filled pattern or interface slot when we have something to add to it, and returns true then
     * so AE2 draws none.
     */
    //#if <=1.21.1
    public static boolean tooltip(AEBaseScreen<?> screen, GuiGraphics g, int mouseX, int mouseY) {
    //#else
    public static boolean tooltip(AEBaseScreen<?> screen, GuiGraphicsExtractor g, int mouseX, int mouseY) {
    //#endif
        boolean pattern = screen instanceof PatternEncodingTermScreen<?>;
        if (!pattern && !(screen instanceof InterfaceScreen<?>)) return false;
        if (!(screen.getSlotUnderMouse() instanceof FakeSlot slot) || !slot.hasItem()
                || !screen.getMenu().getCarried().isEmpty()) {
            return false;
        }
        List<GenericStack> choices = pattern ? Choices.of(slot) : null;
        boolean several = choices != null && choices.size() > 1;
        List<Component> hints = new ArrayList<>();
        if (Keys.alt()) {
            List<String[]> entries = new ArrayList<>();
            hint(entries, Keys.count, "ae2qol.hint.count");
            if (several) hint(entries, Keys.ingredient, "ae2qol.hint.ingredient");
            entries.sort((a, b) -> a[0].length() != b[0].length() ? a[0].length() - b[0].length()
                    : a[0].compareTo(b[0]));
            for (String[] entry : entries) hints.add(Draw.hint(entry[0], Component.translatable(entry[1])));
            if (hints.isEmpty()) return false;
            several = false;
        } else if (!several) {
            return false;
        }

        List<Component> lines = slot.getCustomTooltip(screen.getMenu().getCarried());
        if (lines == null) lines = tooltipFor(screen, slot.getItem());
        if (lines.isEmpty()) return false;
        // with Alt held NEI keeps the name and shows the hints instead of the other lines
        lines = new ArrayList<>(Keys.alt() ? lines.subList(0, 1) : lines);
        lines.addAll(1, hints);
        lastLines = lines;
        //#if >1.21.1
        ((DeferredTooltipAccessor) (Object) g).ae2qol$setDeferredTooltip(null);
        //#endif
        draw(screen, g, mouseX, mouseY, lines, hints.size(), several ? choices : null, slot);
        return true;
    }

    /** The screen's own lines for an item. */
    public static List<Component> tooltipFor(AEBaseScreen<?> screen, ItemStack stack) {
        //#if <=26.3
        return ((ContainerScreenAccessor) screen).ae2qol$tooltipFor(stack);
        //#else
        return ((TooltipLines) screen).ae2qol$tooltipFor(stack);
        //#endif
    }

    private static void hint(List<String[]> entries, KeyMapping mapping, String text) {
        String key = Keys.name(mapping);
        if (key != null) {
            entries.add(new String[] {key + " + " + Component.translatable("ae2qol.key.scroll").getString(), text});
        }
    }

    //#if <=1.21.1
    private static void draw(Screen screen, GuiGraphics g, int mouseX, int mouseY, List<Component> lines, int hints,
            List<GenericStack> choices, FakeSlot slot) {
    //#else
    private static void draw(Screen screen, GuiGraphicsExtractor g, int mouseX, int mouseY, List<Component> lines,
            int hints, List<GenericStack> choices, FakeSlot slot) {
    //#endif
        Font font = Minecraft.getInstance().font;
        Component label = Component.translatable("ae2qol.accepts");
        int width = 0;
        for (Component line : lines) width = Math.max(width, font.width(line));
        // NEI's layout: as many columns as the width gives, else up to eleven and the rest counted
        int columns = 0;
        int rows = 0;
        int shown = 0;
        int gridWidth = 0;
        if (choices != null) {
            int total = choices.size();
            int labelWidth = font.width(label) + 15;
            gridWidth = Math.max(labelWidth, Math.min(total, COLUMNS) * CELL);
            columns = Math.max(1, gridWidth / CELL);
            rows = (total + columns - 1) / columns;
            shown = total;
            if (rows > ROWS) {
                columns = Math.min(COLUMNS, total);
                rows = Math.min(ROWS, (total + columns - 1) / columns);
                shown = Math.min(total, columns * rows);
                gridWidth = Math.max(columns * CELL, labelWidth);
                if (shown < total) shown -= (int) Math.ceil((font.width("+" + (total - shown)) - 2) / (float) CELL);
            }
            width = Math.max(width, gridWidth);
        }
        int height = 0;
        for (int i = 0; i < lines.size(); i++) height += 10;
        // the gaps NEI leaves under the name and under the last hint
        if (hints > 0 && lines.size() > hints + 1) height += 2;
        if (choices != null) height += rows * CELL + 13;
        if (lines.size() > 1 || choices != null) height += 2;
        height -= 2;

        int x = mouseX + 12;
        int y = mouseY - 12;
        if (x + width + 4 > screen.width) x = mouseX - 16 - width;
        if (y + height + 6 > screen.height) y = screen.height - height - 6;

        Draw.raise(g);
        Draw.tooltipBackground(g, x, y, width, height);
        int top = y;
        for (int i = 0; i < lines.size(); i++) {
            Draw.text(g, font, lines.get(i), x, top);
            top += 10;
            if (i == 0) top += 2;
            if (hints > 0 && i == hints) top += 2;
        }
        if (choices != null) {
            Draw.text(g, font, label.copy().append(":").withStyle(ChatFormatting.GRAY), x, top + 2);
            grid(g, font, x, top + 13, gridWidth, columns, rows, shown, choices, slot);
        }
        Draw.lower(g);
    }

    //#if <=1.21.1
    private static void grid(GuiGraphics g, Font font, int x, int y, int width, int columns, int rows, int shown,
            List<GenericStack> choices, FakeSlot slot) {
    //#else
    private static void grid(GuiGraphicsExtractor g, Font font, int x, int y, int width, int columns, int rows,
            int shown, List<GenericStack> choices, FakeSlot slot) {
    //#endif
        GenericStack held = GenericStack.fromItemStack(slot.getItem());
        int active = held == null ? -1 : Choices.indexOf(choices, held);
        // scrolled so the held ingredient stays in sight
        int shift = active < 0 ? 0 : Math.max(0, Math.min(choices.size() - shown, active - shown + 2));
        for (int i = 0; i < shown; i++) {
            int cellX = x + i % columns * CELL;
            int cellY = y + i / columns * CELL;
            GenericStack choice = choices.get(i + shift);
            if (i + shift == active) g.fill(cellX, cellY, cellX + CELL, cellY + CELL, 0x66555555);
            ItemStack icon = choice.what() instanceof AEItemKey key ? key.toStack()
                    : GenericStack.wrapInItemStack(choice.what(), 1);
            Draw.item(g, icon, cellX + 1, cellY + 1);
        }
        if (shown < choices.size()) {
            String more = "+" + (choices.size() - shown);
            Draw.text(g, font, Component.literal(more).withStyle(ChatFormatting.GRAY),
                    x + width - font.width(more) - 2, y + (rows - 1) * CELL + 5);
        }
    }
}
