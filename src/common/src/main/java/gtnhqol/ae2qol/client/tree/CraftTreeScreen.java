package gtnhqol.ae2qol.client.tree;

import appeng.api.config.TerminalStyle;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.core.AEConfig;
import appeng.menu.me.crafting.CraftConfirmMenu;
import appeng.menu.me.crafting.CraftingPlanSummary;
import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.ae2qol.client.Draw;
import gtnhqol.ae2qol.client.Keys;
import gtnhqol.ae2qol.tree.TreeModel;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
//#if <=1.21.1
import net.minecraft.client.gui.GuiGraphics;
//#else
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//#endif

/**
 * GTNH's crafting tree view of the confirmation (GuiCraftConfirm in TREE mode), on AE2's menu. The tab button goes
 * back to AE2's own list screen, which is kept.
 */
public final class CraftTreeScreen extends AbstractContainerScreen<CraftConfirmMenu> {

    private static final int SMALL = 238;
    private static final int AREA_X = 9;
    private static final int AREA_Y = 41;

    private final Screen list;
    private final List<TreeButton> buttons = new ArrayList<>();
    private TreeButton hideButton;
    private TreeButton startButton;
    private EditBox search;
    /** The tree last shown, to start the search again in a new one. */
    private CraftTrees.View shown;
    /** What the search box holds, kept for a box that is made again. */
    private String typed = "";

    /** The press on the tree, relative to the area, or negative infinity without one. */
    private float lastX = Float.NEGATIVE_INFINITY;
    private float lastY;
    private float startX;
    private float startY;
    private boolean dragging;
    private TreeModel.Node pressed;

    public CraftTreeScreen(CraftConfirmMenu menu, Screen list) {
        //#if <=1.21.1
        super(menu, Minecraft.getInstance().player.getInventory(), Component.translatable("ae2qol.tree.title"));
        imageWidth = windowWidth(list);
        imageHeight = windowHeight(list);
        //#else
        super(menu, Minecraft.getInstance().player.getInventory(), Component.translatable("ae2qol.tree.title"),
                windowWidth(list), windowHeight(list));
        //#endif
        this.list = list;
    }

    // ---- size ----

    /** What the size button left for a confirmation, by AE2's screen for it: GTNH's button changes only its window. */
    private static final Map<Screen, Boolean> SIZES = new WeakHashMap<>();

    private static boolean tall(Screen list) {
        return SIZES.getOrDefault(list, AEConfig.instance().getTerminalStyle() == TerminalStyle.TALL);
    }

    private static int windowWidth(Screen list) {
        int screen = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        return tall(list) ? Math.max(SMALL, (int) (screen * 0.5)) : SMALL;
    }

    private static int windowHeight(Screen list) {
        return tall(list) ? Minecraft.getInstance().getWindow().getGuiScaledHeight() - 64 : SMALL;
    }

    private int areaWidth() {
        return imageWidth - 35;
    }

    private int areaHeight() {
        return imageHeight - 68;
    }

    /** The window's size follows the screen's, and it can't change after construction: a new screen. */
    //#if <=1.21.1
    @Override
    public void resize(Minecraft mc, int width, int height) {
        rebuild();
    }
    //#else
    @Override
    public void resize(int width, int height) {
        rebuild();
    }
    //#endif

    /** The same tree in a window of the new size: what was typed and the current match stay. */
    private void rebuild() {
        CraftTreeScreen next = new CraftTreeScreen(menu, list);
        next.typed = search == null ? "" : search.getValue();
        next.shown = shown;
        Draw.setScreen(next);
    }

    // ---- widgets ----

    @Override
    protected void init() {
        super.init();
        buttons.clear();
        int left = leftPos;
        int top = topPos;
        int w = imageWidth;
        int h = imageHeight;

        startButton = button(TreeButton.text(left + w - 78, top + h - 25, 52, 20,
                Component.translatable("ae2qol.tree.start"), () -> menu.startJob()));
        button(TreeButton.text(left + 6, top + h - 25, 52, 20, Component.translatable("ae2qol.tree.cancel"),
                () -> menu.goBack()));
        boolean tall = tall(list);
        button(TreeButton.icon(left - 18, top + h - 18, tall ? 0 : 16, 208,
                List.of(Component.translatable("ae2qol.tree.style"),
                        Component.translatable(tall ? "ae2qol.tree.style.tall" : "ae2qol.tree.style.small")
                                .withStyle(net.minecraft.ChatFormatting.GRAY)),
                this::toggleSize));
        button(TreeButton.icon(left - 36, top + h - 18, 0, 144,
                List.of(Component.translatable("ae2qol.tree.save")), this::saveImage));
        button(TreeButton.tab(left + w - 25, top - 4, () -> {
            TreeModel model = model();
            if (model != null) model.search("");
            Draw.setScreen(list);
        }));
        Component hide = Component.translatable("ae2qol.tree.hide");
        hideButton = button(TreeButton.text(left + AREA_X, top + 20, Math.min(areaWidth(), font.width(hide) + 10), 18,
                hide, () -> {
                    TreeModel model = model();
                    if (model != null) model.hideAvailable();
                }));
        button(TreeButton.arrow(true, left + w - 48, top + 6, Component.translatable("ae2qol.tree.find_prev"),
                () -> findNext(false)));
        button(TreeButton.arrow(false, left + w - 36, top + 6, Component.translatable("ae2qol.tree.find_next"),
                () -> findNext(true)));

        // GTNH's MEGuiTextField: 52 by 12, its text 2 in, leaving room for the cursor
        // the screen is set up again after a saved picture, too
        if (search != null) typed = search.getValue();
        search = new EditBox(font, left + w - 101 + 2, top + 5 + 2, 52 - 4 - font.width("_"), 12 - 4,
                Component.empty());
        search.setBordered(false);
        search.setMaxLength(1024);
        search.setTextColor(0xFFFFFFFF);
        search.setValue(typed);
        search.setResponder(text -> {
            TreeModel model = model();
            if (model != null) model.search(text);
        });
        addWidget(search);
        prepare();
    }

    private TreeButton button(TreeButton button) {
        buttons.add(button);
        return addRenderableWidget(button);
    }

    private void findNext(boolean forward) {
        TreeModel model = model();
        if (model != null) model.next(forward);
    }

    private void toggleSize() {
        SIZES.put(list, !tall(list));
        rebuild();
    }

    private void saveImage() {
        TreeModel model = model();
        if (model != null) Draw.setScreen(new TreeCaptureScreen(this, model));
    }

    /** The tree for this menu, or null. */
    private TreeModel model() {
        CraftTrees.View view = CraftTrees.of(menu.containerId);
        return view == null ? null : view.model();
    }

    private void prepare() {
        CraftingPlanSummary plan = menu.getPlan();
        startButton.active = plan != null && !plan.isSimulation() && !menu.hasNoCPU();
        hideButton.active = model() != null;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        // AE2's own screen shows why a job could not start
        ICraftingSubmitResult error = menu.submitError.result();
        if (error != null && error.errorCode() != null) Draw.setScreen(list);
    }

    // ---- drawing ----

    /** 1.20.1's screens dim the world themselves; later ones do it as part of drawing the screen. */
    //#if 1.20.1
    private void darken(GuiGraphics g) {
        renderBackground(g);
    }
    //#elif 1.21.1
    private void darken(GuiGraphics g) {
    }
    //#endif

    //#if <=1.21.1
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        darken(g);
        prepare();
        super.render(g, mouseX, mouseY, partialTick);
        foreground(g, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        window(g);
        search.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
    }
    //#elif <=26.3
    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        window(g);
        search.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        prepare();
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        foreground(g, mouseX, mouseY);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
    }
    //#else
    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        super.extractBackground(g);
        window(g);
        search.extractRenderState(g);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        prepare();
        super.extractRenderState(g);
        Minecraft mc = Minecraft.getInstance();
        foreground(g, (int) mc.mouseHandler.getScaledXPos(mc.getWindow()),
                (int) mc.mouseHandler.getScaledYPos(mc.getWindow()));
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g) {
    }
    //#endif

    /** The window (nine patches of thirds of the picture) and the search box's background. */
    //#if <=1.21.1
    private void window(GuiGraphics g) {
    //#else
    private void window(GuiGraphicsExtractor g) {
    //#endif
        int left = leftPos;
        int top = topPos;
        if (imageWidth == SMALL && imageHeight == SMALL) {
            Draw.texture(g, Draw.gui("tree/craftingtree"), left, top, SMALL, SMALL, 0, 0, SMALL, SMALL, 256, 256);
        } else {
            // in thirds of a pixel, so the corners can be 79 1/3 wide as GTNH has them
            Draw.push(g);
            Draw.scale(g, 1 / 3f);
            int[] xs = {3 * left, 3 * left + SMALL, 3 * (left + imageWidth) - SMALL, 3 * (left + imageWidth)};
            int[] ys = {3 * top, 3 * top + SMALL, 3 * (top + imageHeight) - SMALL, 3 * (top + imageHeight)};
            for (int i = 0; i < 3; i++) {
                for (int j = 0; j < 3; j++) {
                    Draw.texture(g, Draw.gui("tree/craftingtree"), xs[i], ys[j], xs[i + 1] - xs[i], ys[j + 1] - ys[j],
                            i * SMALL, j * SMALL, SMALL, SMALL, 768, 768);
                }
            }
            Draw.pop(g);
        }
        int searchX = left + imageWidth - 101;
        Draw.texture(g, Draw.gui("tree/searchfield"), searchX, top + 5, 52, 12, 0, 0, 52, 12, 256, 256);
        // MEGuiTextField darkens a focused box
        if (search.isFocused()) Draw.fill(g, searchX + 1, top + 6, searchX + 51, top + 16, 0x6E000000);
    }

    /** The title, the tree and the tooltip, over the buttons as GTNH draws them. */
    //#if <=1.21.1
    private void foreground(GuiGraphics g, int mouseX, int mouseY) {
    //#else
    private void foreground(GuiGraphicsExtractor g, int mouseX, int mouseY) {
    //#endif
        Draw.plain(g, font, title(), leftPos + 8, topPos + 7, 0x404040);
        CraftTrees.View view = CraftTrees.of(menu.containerId);
        TreeModel model = view == null ? null : view.model();
        if (view != shown) {
            shown = view;
            if (model != null && !search.getValue().isEmpty()) model.search(search.getValue());
        }

        List<Component> tooltip = null;
        int tooltipX = mouseX;
        int tooltipY = mouseY;
        if (model != null && view.tree().root().amount() > 0) {
            tree(g, model);
            TreeModel.Node node = nodeAt(model, mouseX, mouseY);
            if (node != null) tooltip = TreeTiles.tooltip(node);
        } else {
            tooltip = List.of(Component.translatable(model == null ? "ae2qol.tree.none" : "ae2qol.tree.nothing"));
            tooltipX = leftPos + 16;
            tooltipY = topPos + 48;
        }
        for (TreeButton button : buttons) {
            if (button.tooltipAt(mouseX, mouseY)) {
                tooltip = button.getTooltipMessage();
                tooltipX = button.getX() + 11;
                tooltipY = Math.max(button.getY(), 15) + 4;
            }
        }
        if (tooltip != null) GtnhTooltip.draw(g, tooltip, tooltipX, tooltipY, width, height);
    }

    private String title() {
        CraftingPlanSummary plan = menu.getPlan();
        String bytes = plan != null && plan.getUsedBytes() > 0 ? TreeModel.bytes(plan.getUsedBytes())
                : Component.translatable("ae2qol.tree.calculating").getString();
        return Component.translatable("ae2qol.tree.title").getString() + " - " + bytes;
    }

    //#if <=1.21.1
    private void tree(GuiGraphics g, TreeModel model) {
    //#else
    private void tree(GuiGraphicsExtractor g, TreeModel model) {
    //#endif
        int x = leftPos + AREA_X;
        int y = topPos + AREA_Y;
        int w = areaWidth();
        int h = areaHeight();
        model.clamp(w, h);
        float zoom = model.zoom;
        Draw.scissor(g, x, y, x + w, y + h);
        Draw.push(g);
        Draw.translate(g, x - model.scrollX * zoom, y - model.scrollY * zoom);
        Draw.scale(g, zoom);
        new TreePainter(g, model, model.scrollX, model.scrollY, model.scrollX + w / zoom, model.scrollY + h / zoom)
                .paint();
        Draw.pop(g);
        Draw.endScissor(g);
        // the scroll bars, with vanilla 1.7.10's line ends
        float across = Math.max(0, Math.min(model.scrollX / model.treeWidth, 1));
        float down = Math.max(0, Math.min(model.scrollY / model.treeHeight, 1));
        int barX = (int) (x + across * (w - 24));
        int barY = (int) (y + down * (h - 24));
        Draw.fill(g, barX, y + h - 2, barX + 25, y + h - 1, 0xFFDDDDDD);
        Draw.fill(g, x + w - 2, barY + 1, x + w - 1, barY + 24, 0xFFDDDDDD);
    }

    // ---- input ----

    private boolean inArea(double mouseX, double mouseY) {
        double x = mouseX - leftPos - AREA_X;
        double y = mouseY - topPos - AREA_Y;
        return x >= 0 && y >= 0 && x < areaWidth() && y < areaHeight();
    }

    private TreeModel.Node nodeAt(TreeModel model, double mouseX, double mouseY) {
        if (!inArea(mouseX, mouseY)) return null;
        return model.at((float) (mouseX - leftPos - AREA_X) / model.zoom + model.scrollX,
                (float) (mouseY - topPos - AREA_Y) / model.zoom + model.scrollY);
    }

    /** The search box and the start of a drag on the tree; true when the click is the box's. */
    private boolean pressed(double mouseX, double mouseY, int button) {
        double x = mouseX - (leftPos + imageWidth - 101);
        double y = mouseY - (topPos + 5);
        if (x >= 0 && y >= 0 && x < 52 && y < 12) {
            setFocused(search);
            if (button == InputConstants.MOUSE_BUTTON_RIGHT) search.setValue("");
            return true;
        }
        if (getFocused() == search) setFocused(null);
        TreeModel model = model();
        if (button == InputConstants.MOUSE_BUTTON_LEFT && model != null && inArea(mouseX, mouseY)) {
            startX = lastX = (float) mouseX;
            startY = lastY = (float) mouseY;
            dragging = false;
            pressed = nodeAt(model, mouseX, mouseY);
        }
        return false;
    }

    private boolean dragged(double mouseX, double mouseY) {
        TreeModel model = model();
        if (lastX == Float.NEGATIVE_INFINITY || model == null) return false;
        float dx = (float) mouseX - startX;
        float dy = (float) mouseY - startY;
        if (!dragging && dx * dx + dy * dy <= 9) return true;
        dragging = true;
        model.drag((float) mouseX - lastX, (float) mouseY - lastY, areaWidth(), areaHeight());
        lastX = (float) mouseX;
        lastY = (float) mouseY;
        return true;
    }

    /** A press and release on a request with steps, without dragging, folds it. */
    private boolean released(double mouseX, double mouseY) {
        if (!dragged(mouseX, mouseY)) return false;
        TreeModel model = model();
        if (!dragging && pressed != null && pressed.request && pressed.hasChildren()
                && pressed == nodeAt(model, mouseX, mouseY)) {
            model.toggle(pressed);
        }
        pressed = null;
        lastX = Float.NEGATIVE_INFINITY;
        return true;
    }

    private boolean wheel(double mouseX, double mouseY, double vertical, double horizontal) {
        TreeModel model = model();
        if (model == null || !inArea(mouseX, mouseY)) return false;
        // some systems turn Shift and the wheel into a sideways step
        double turn = vertical != 0 ? vertical : horizontal;
        int notches = turn > 0 ? (int) Math.ceil(turn) : -(int) Math.ceil(-turn);
        model.wheel((float) (mouseX - leftPos - AREA_X), (float) (mouseY - topPos - AREA_Y), notches, Keys.shift(),
                Keys.control(), areaWidth(), areaHeight());
        return true;
    }

    //#if <=1.21.1
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (pressed(mouseX, mouseY, button)) {
            if (button == InputConstants.MOUSE_BUTTON_LEFT) search.mouseClicked(mouseX, mouseY, button);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return button == InputConstants.MOUSE_BUTTON_LEFT && dragged(mouseX, mouseY) || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return button == InputConstants.MOUSE_BUTTON_LEFT && released(mouseX, mouseY) || super.mouseReleased(mouseX, mouseY, button);
    }

    //#endif

    //#if 1.20.1
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return wheel(mouseX, mouseY, amount, 0) || super.mouseScrolled(mouseX, mouseY, amount);
    }
    //#else
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return wheel(mouseX, mouseY, scrollY, scrollX) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
    //#endif

    //#if <=1.21.1
    /** Enter starts the job, and typing stays in the search box, which Enter and Escape leave. */
    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        boolean confirm = key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER;
        if (confirm) {
            menu.startJob();
            if (search.isFocused()) setFocused(null);
        }
        if (search.isFocused() && key != InputConstants.KEY_ESCAPE) {
            search.keyPressed(key, scan, modifiers);
            return true;
        }
        return confirm || super.keyPressed(key, scan, modifiers);
    }
    //#else
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (pressed(event.x(), event.y(), event.button())) {
            if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) search.mouseClicked(event, doubleClick);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        return event.button() == InputConstants.MOUSE_BUTTON_LEFT && dragged(event.x(), event.y()) || super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return event.button() == InputConstants.MOUSE_BUTTON_LEFT && released(event.x(), event.y()) || super.mouseReleased(event);
    }

    /** Enter starts the job, and typing stays in the search box, which Enter and Escape leave. */
    @Override
    public boolean keyPressed(KeyEvent event) {
        boolean confirm = event.isConfirmation();
        if (confirm) {
            menu.startJob();
            if (search.isFocused()) setFocused(null);
        }
        if (search.isFocused() && !event.isEscape()) {
            search.keyPressed(event);
            return true;
        }
        return confirm || super.keyPressed(event);
    }
    //#endif

    /** Whether this is the tree view, or the screen that saves its picture: both belong to the confirmation. */
    public static boolean isView(Screen screen) {
        return screen instanceof CraftTreeScreen || screen instanceof TreeCaptureScreen;
    }

    /** The buttons outside the window, which the recipe viewer must leave free. */
    public List<Rect2i> extraAreas() {
        return List.of(new Rect2i(leftPos - 36, topPos + imageHeight - 18, 36, 16),
                new Rect2i(leftPos + imageWidth - 25, topPos - 4, 25, 4));
    }
}
