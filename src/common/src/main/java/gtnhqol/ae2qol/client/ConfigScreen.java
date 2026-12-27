package gtnhqol.ae2qol.client;

import gtnhqol.ae2qol.Config;
import net.minecraft.server.MinecraftServer;
import gtnhqol.ae2qol.server.Server;
import gtnhqol.ae2qol.AE2QoL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
//#if 1.20.1
import net.minecraft.client.gui.GuiGraphics;
//#endif

/**
 * The options of config/ae2qol.json on pages of vanilla widgets (GTNH: config/NEEConfigGui): a button to switch a
 * value, a text box for numbers and lists. A list is written "modid:item" or "modid:item@category", comma separated.
 */
public final class ConfigScreen extends Screen {

    private static final int ROW = 22;
    private static final int LABEL_WIDTH = 190;
    private static final int VALUE_WIDTH = 150;

    /** One option: a switch when it has choices, else a text box. */
    private record Option(String name, List<String> choices, Supplier<String> get, Consumer<String> set) {
    }

    private final Screen parent;
    private final List<Option> options = options();
    private int page;

    public ConfigScreen(Screen parent) {
        super(Component.translatable("ae2qol.config.title"));
        this.parent = parent;
    }

    private static List<Option> options() {
        Config config = Config.get();
        Config.Transfer transfer = config.transfer;
        List<Option> list = new ArrayList<>();
        list.add(new Option("itemCombinationMode",
                Arrays.stream(Config.Combination.values()).map(Enum::name).toList(),
                () -> transfer.itemCombinationMode.name(),
                value -> transfer.itemCombinationMode = Config.Combination.valueOf(value)));
        list.add(text("itemCombinationWhitelist", () -> String.join(", ", transfer.itemCombinationWhitelist),
                value -> transfer.itemCombinationWhitelist = split(value)));
        list.add(text("transformItemBlacklist", () -> join(transfer.transformItemBlacklist),
                value -> transfer.transformItemBlacklist = entries(value)));
        list.add(text("transformItemPriorityList", () -> join(transfer.transformItemPriorityList),
                value -> transfer.transformItemPriorityList = entries(value)));
        list.add(text("transformPriorityModList", () -> String.join(", ", transfer.transformPriorityModList),
                value -> transfer.transformPriorityModList = split(value)));
        list.add(flag("includeNonConsumableIngredients", () -> transfer.includeNonConsumableIngredients,
                value -> transfer.includeNonConsumableIngredients = value));
        list.add(flag("matchOnCraftableItems", () -> config.helper.matchOnCraftableItems,
                value -> config.helper.matchOnCraftableItems = value));
        list.add(flag("drawHighlight", () -> config.helper.drawHighlight,
                value -> config.helper.drawHighlight = value));
        list.add(flag("allowSynchronousSwitchIngredient", () -> config.other.allowSynchronousSwitchIngredient,
                value -> config.other.allowSynchronousSwitchIngredient = value));
        list.add(flag("enableNEIDragDrop", () -> config.other.enableNEIDragDrop,
                value -> config.other.enableNEIDragDrop = value));
        list.add(flag("useStackSizeFromNEI", () -> config.other.useStackSizeFromNEI,
                value -> config.other.useStackSizeFromNEI = value));
        list.add(flag("keepGhostitems", () -> config.other.keepGhostitems,
                value -> config.other.keepGhostitems = value));
        list.add(text("draggedStackDefaultSize", () -> Integer.toString(config.other.draggedStackDefaultSize),
                value -> config.other.draggedStackDefaultSize = Math.max(1,
                        Math.min(64, Integer.parseInt(value.trim())))));
        list.add(flag("enableAmountTooltips", () -> config.ae2Integration.enableAmountTooltips,
                value -> config.ae2Integration.enableAmountTooltips = value));
        list.add(flag("enableTerminalHoverSearch", () -> config.ae2Integration.enableTerminalHoverSearch,
                value -> config.ae2Integration.enableTerminalHoverSearch = value));
        list.add(text("maxCraftingTreeVisualizationSize",
                () -> Integer.toString(config.tree.maxCraftingTreeVisualizationSize),
                value -> config.tree.maxCraftingTreeVisualizationSize = Math.max(4096,
                        Math.min(1024 * 1024 * 1024, Integer.parseInt(value.trim())))));
        return list;
    }

    private static Option text(String name, Supplier<String> get, Consumer<String> set) {
        return new Option(name, null, get, set);
    }

    private static Option flag(String name, Supplier<Boolean> get, Consumer<Boolean> set) {
        return new Option(name, List.of("true", "false"), () -> Boolean.toString(get.get()),
                value -> set.accept(Boolean.parseBoolean(value)));
    }

    private static List<String> split(String value) {
        return Arrays.stream(value.split(",")).map(String::trim).filter(part -> !part.isEmpty())
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private static String join(List<Config.Entry> entries) {
        return entries.stream()
                .map(e -> e.modid + ":" + e.name + (e.category == null ? "" : "@" + e.category))
                .collect(Collectors.joining(", "));
    }

    /** Parts that do not name an item yet are left out. */
    private static List<Config.Entry> entries(String value) {
        List<Config.Entry> entries = new ArrayList<>();
        for (String part : split(value)) {
            int at = part.indexOf('@');
            String item = at < 0 ? part : part.substring(0, at);
            int colon = item.indexOf(':');
            if (colon <= 0 || colon == item.length() - 1) continue;
            entries.add(new Config.Entry(item.substring(0, colon), item.substring(colon + 1),
                    at < 0 ? null : part.substring(at + 1)));
        }
        return entries;
    }

    //#if 1.20.1
    /** Later versions dim the world behind a screen themselves. */
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
    }
    //#endif

    @Override
    protected void init() {
        int rows = Math.max(1, (height - 64) / ROW);
        int pages = (options.size() + rows - 1) / rows;
        page = Math.min(page, pages - 1);
        int left = width / 2 - (LABEL_WIDTH + VALUE_WIDTH + 4) / 2;

        addRenderableWidget(new StringWidget(0, 8, width, 9, title, font));
        for (int i = page * rows, y = 24; i < Math.min(options.size(), (page + 1) * rows); i++, y += ROW) {
            Option option = options.get(i);
            Component label = Component.translatable("ae2qol.config." + option.name());
            Tooltip about = Tooltip.create(Component.translatable("ae2qol.config." + option.name() + ".tooltip"));
            addRenderableWidget(new StringWidget(left, y + 6, LABEL_WIDTH, 9, label, font));
            int x = left + LABEL_WIDTH + 4;
            if (option.choices() != null) {
                Button button = Button.builder(shown(option), b -> {
                    int next = (option.choices().indexOf(option.get().get()) + 1) % option.choices().size();
                    option.set().accept(option.choices().get(next));
                    b.setMessage(shown(option));
                }).bounds(x, y, VALUE_WIDTH, 20).build();
                button.setTooltip(about);
                addRenderableWidget(button);
            } else {
                EditBox box = new EditBox(font, x, y, VALUE_WIDTH, 20, label);
                box.setMaxLength(4096);
                box.setValue(option.get().get());
                box.setTooltip(about);
                box.setResponder(value -> {
                    try {
                        option.set().accept(value);
                    } catch (IllegalArgumentException ignored) {
                        // half typed: the old value stays until the text is a value
                    }
                });
                addRenderableWidget(box);
            }
        }

        int bottom = height - 28;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> turn(pages - 1, pages))
                .bounds(width / 2 - 124, bottom, 20, 20).build()).active = pages > 1;
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(width / 2 - 100, bottom, 200, 20).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> turn(1, pages))
                .bounds(width / 2 + 104, bottom, 20, 20).build()).active = pages > 1;
    }

    private static Component shown(Option option) {
        return Component.translatable("ae2qol.value." + option.get().get().toLowerCase(Locale.ROOT));
    }

    private void turn(int by, int pages) {
        page = (page + by) % pages;
        rebuildWidgets();
    }

    @Override
    public void onClose() {
        //#if <=26.1.2
        Minecraft.getInstance().setScreen(parent);
        //#else
        Minecraft.getInstance().gui.setScreen(parent);
        //#endif
    }

    @Override
    public void removed() {
        Config.save();
        // our own world's players learn a changed tooltip switch right away
        MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server != null && AE2QoL.ae2Loaded()) Server.tooltipsChanged(server);
    }
}
