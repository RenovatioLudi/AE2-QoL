package gtnhqol.ae2qol.client.tree;

import com.mojang.blaze3d.platform.NativeImage;
import gtnhqol.ae2qol.AE2QoL;
import gtnhqol.ae2qol.client.Draw;
import gtnhqol.ae2qol.tree.TreeModel;
import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
//#if <=1.21.1
import net.minecraft.client.gui.GuiGraphics;
//#else
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#endif

/**
 * "Save as image" (GTNH's saveScreenshot): the whole tree at two screen pixels per tree pixel, on a transparent
 * background, with margins of 8 left and top and 24 right and bottom. It draws the tree a screenful at a time, once on
 * black and once on white, and the difference gives each pixel's opacity.
 */
final class TreeCaptureScreen extends Screen {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss", Locale.ROOT);

    private final Screen back;
    private final TreeModel model;
    private int imageWidth;
    private int imageHeight;
    private NativeImage out;
    /** The top left corner of the part being drawn, in image pixels. */
    private int partX;
    private int partY;
    private boolean onWhite;
    /** The part on black, one int per pixel. */
    private int[] black;
    /** Set once the part has been drawn, cleared while it is being read back. */
    private boolean drawn;
    private boolean reading;

    TreeCaptureScreen(Screen back, TreeModel model) {
        super(Component.translatable("ae2qol.tree.save"));
        this.back = back;
        this.model = model;
        imageWidth = 2 * (model.treeWidth + 32);
        imageHeight = 2 * (model.treeHeight + 32);
        // as GTNH, halve a side until the picture can be held at all
        while ((long) imageWidth * imageHeight >= Integer.MAX_VALUE / 4) {
            if (imageWidth > imageHeight) imageWidth /= 2;
            else imageHeight /= 2;
        }
    }

    private int partWidth() {
        return minecraft.getWindow().getWidth() / 2 * 2;
    }

    private int partHeight() {
        return minecraft.getWindow().getHeight() / 2 * 2;
    }

    //#if <=1.21.1
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        draw(g);
    }

    private void draw(GuiGraphics g) {
    //#elif <=26.3
    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        draw(g);
    }

    private void draw(GuiGraphicsExtractor g) {
    //#else
    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        draw(g);
    }

    private void draw(GuiGraphicsExtractor g) {
    //#endif
        Draw.fill(g, 0, 0, width, height, onWhite ? 0xFFFFFFFF : 0xFF000000);
        double guiScale = minecraft.getWindow().getGuiScale();
        float scale = (float) (2 / guiScale);
        float treeX = partX / 2f - 8;
        float treeY = partY / 2f - 8;
        Draw.push(g);
        Draw.scale(g, scale);
        Draw.translate(g, -treeX, -treeY);
        new TreePainter(g, model, treeX, treeY, treeX + partWidth() / 2f, treeY + partHeight() / 2f).paint();
        Draw.pop(g);
        if (!reading) drawn = true;
    }

    /** Between frames the last one is still in the frame buffer: read it back. */
    @Override
    public void tick() {
        if (!drawn || reading) return;
        drawn = false;
        reading = true;
        grab(image -> {
            try (image) {
                read(image);
            } catch (RuntimeException | OutOfMemoryError e) {
                fail(e);
            }
            reading = false;
        });
    }

    private void grab(Consumer<NativeImage> then) {
        //#if <=1.21.1
        then.accept(Screenshot.takeScreenshot(minecraft.getMainRenderTarget()));
        //#elif 26.1.2
        Screenshot.takeScreenshot(minecraft.getMainRenderTarget(), then);
        //#else
        Screenshot.takeScreenshot(minecraft.gameRenderer.mainRenderTarget(), then);
        //#endif
    }

    private void read(NativeImage image) {
        if (Draw.screen() != this) return;
        int w = Math.min(Math.min(partWidth(), image.getWidth()), imageWidth - partX);
        int h = Math.min(Math.min(partHeight(), image.getHeight()), imageHeight - partY);
        if (!onWhite) {
            black = new int[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) black[y * w + x] = argb(image, x, y);
            }
            onWhite = true;
            return;
        }
        if (out == null) out = new NativeImage(imageWidth, imageHeight, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) set(out, partX + x, partY + y, unblend(black[y * w + x], argb(image, x, y)));
        }
        onWhite = false;
        partX += partWidth();
        if (partX >= imageWidth) {
            partX = 0;
            partY += partHeight();
        }
        if (partY >= imageHeight) save();
    }

    /** The colour and opacity of a pixel from how it looks over black and over white. */
    static int unblend(int onBlack, int onWhiteColor) {
        int alpha = 255;
        for (int shift = 0; shift <= 16; shift += 8) {
            alpha = Math.min(alpha, 255 - (onWhiteColor >> shift & 255) + (onBlack >> shift & 255));
        }
        if (alpha <= 0) return 0;
        int color = alpha << 24;
        for (int shift = 0; shift <= 16; shift += 8) {
            color |= Math.min(255, ((onBlack >> shift & 255) * 255 + alpha / 2) / alpha) << shift;
        }
        return color;
    }

    private static int argb(NativeImage image, int x, int y) {
        //#if <=1.21.1
        int p = image.getPixelRGBA(x, y);
        return p & 0xFF00FF00 | (p >> 16 & 255) | (p & 255) << 16;
        //#else
        return image.getPixel(x, y);
        //#endif
    }

    private static void set(NativeImage image, int x, int y, int argb) {
        //#if <=1.21.1
        image.setPixelRGBA(x, y, argb & 0xFF00FF00 | (argb >> 16 & 255) | (argb & 255) << 16);
        //#else
        image.setPixel(x, y, argb);
        //#endif
    }

    private void save() {
        Minecraft mc = Minecraft.getInstance();
        try (NativeImage image = out) {
            out = null;
            File folder = new File(mc.gameDirectory, "screenshots");
            if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Cannot create " + folder);
            String date = DATE.format(LocalDateTime.now());
            File file = new File(folder, date + "-ae2.png");
            for (int i = 1; file.exists() && i < 99; i++) file = new File(folder, date + "-ae2-" + i + ".png");
            if (file.exists()) throw new IOException(file.getName() + " already exists");
            image.writeToFile(file);
            File saved = file.getAbsoluteFile();
            Component link = Component.literal(file.getName()).withStyle(ChatFormatting.UNDERLINE)
                    .withStyle(style -> style.withClickEvent(openFile(saved)));
            chat(Component.translatable("screenshot.success", link));
        } catch (IOException | RuntimeException e) {
            fail(e);
            return;
        }
        Draw.setScreen(back);
    }

    private static ClickEvent openFile(File file) {
        //#if <=1.21.1
        return new ClickEvent(ClickEvent.Action.OPEN_FILE, file.getPath());
        //#else
        return new ClickEvent.OpenFile(file);
        //#endif
    }

    private void fail(Throwable e) {
        AE2QoL.LOGGER.warn("Could not save the crafting tree", e);
        chat(Component.translatable("screenshot.failure", String.valueOf(e.getMessage())));
        Draw.setScreen(back);
    }

    private static void chat(Component line) {
        Minecraft mc = Minecraft.getInstance();
        //#if <=1.21.1
        mc.gui.getChat().addMessage(line);
        //#elif 26.1.2
        mc.gui.getChat().addClientSystemMessage(line);
        //#else
        mc.gui.hud.getChat().addClientSystemMessage(line);
        //#endif
    }

    @Override
    public void removed() {
        if (out != null) {
            out.close();
            out = null;
        }
    }

    /** Escape goes back to the tree; the confirmation stays open. */
    @Override
    public void onClose() {
        Draw.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
