package gtnhqol.ae2qol.forge;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.datafixers.util.Either;
import gtnhqol.ae2qol.AE2QoL;
import gtnhqol.ae2qol.client.Client;
import gtnhqol.ae2qol.client.ClientPlatform;
import gtnhqol.ae2qol.client.Commands;
import gtnhqol.ae2qol.client.ConfigScreen;
import gtnhqol.ae2qol.client.Keys;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fluids.FluidStack;

/** The client half of the entry point; only {@link ForgeEntry} calls it, and only on the client. */
final class ForgeClient implements ClientPlatform {

    private static final String CATEGORY = "key.categories.ae2qol";

    private ForgeClient() {
    }

    static void init(IEventBus modBus) {
        ForgeClient platform = new ForgeClient();
        // GUI context: these only act in screens and never take Ctrl, Shift or T from the game
        Keys.count = key("key.ae2qol.count", InputConstants.KEY_LCONTROL);
        Keys.ingredient = key("key.ae2qol.ingredient", InputConstants.KEY_LSHIFT);
        Keys.preview = key("key.ae2qol.preview", InputConstants.KEY_LCONTROL);
        Keys.nopreview = key("key.ae2qol.nopreview", InputConstants.KEY_LALT);
        Keys.search = key("key.ae2qol.search", InputConstants.KEY_T);
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.register(Keys.count);
            e.register(Keys.ingredient);
            e.register(Keys.preview);
            e.register(Keys.nopreview);
            e.register(Keys.search);
        });
        modBus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(() -> Client.init(platform)));
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new ConfigScreen(parent)));

        IEventBus bus = MinecraftForge.EVENT_BUS;
        bus.addListener((TickEvent.ClientTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END) Client.tick();
        });
        bus.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> Client.leftWorld());
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> Client.leftWorld());
        bus.addListener((ScreenEvent.Init.Post e) -> {
            AbstractWidget button = Client.button(e.getScreen());
            if (button != null) e.addListener(button);
        });
        bus.addListener((RegisterClientCommandsEvent e) -> {
            if (AE2QoL.ae2Loaded()) e.getDispatcher().register(Commands.nee());
        });
        // NEI Rewrite has the same search key and cancels the press: hear it anyway, to close NEI's recipe window
        boolean canceled = AE2QoL.neiLoaded();
        bus.addListener(EventPriority.NORMAL, canceled, ScreenEvent.KeyPressed.Pre.class, e -> {
            if (Client.keyPressed(e.getScreen(), e.getKeyCode(), e.getScanCode())) e.setCanceled(true);
        });
        bus.addListener(EventPriority.NORMAL, canceled, ScreenEvent.MouseButtonPressed.Pre.class, e -> {
            if (Client.mousePressed(e.getScreen(), e.getButton())) e.setCanceled(true);
        });
        bus.addListener((ItemTooltipEvent e) -> Client.tooltip(e.getItemStack(), e.getToolTip()));
        // A fluid in the recipe viewer has no item tooltip
        bus.addListener((RenderTooltipEvent.GatherComponents e) -> {
            if (!e.getItemStack().isEmpty()) return;
            List<Component> lines = new ArrayList<>();
            Client.fluidTooltip(lines);
            for (Component line : lines) e.getTooltipElements().add(Either.left(line));
        });
    }

    @Override
    public Fluid fluidOf(Object ingredient) {
        return ingredient instanceof FluidStack stack && !stack.isEmpty() ? stack.getFluid() : null;
    }

    private static KeyMapping key(String name, int code) {
        return new KeyMapping(name, KeyConflictContext.GUI, InputConstants.Type.KEYSYM, code, CATEGORY);
    }

    @Override
    public boolean serverHasMod() {
        return ForgeNet.serverHasChannel();
    }

    @Override
    public void sendToServer(byte[] data) {
        ForgeNet.sendToServer(data);
    }

    @Override
    public InputConstants.Key boundKey(KeyMapping mapping) {
        return mapping.getKey();
    }
}
