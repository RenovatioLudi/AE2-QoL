package gtnhqol.ae2qol.neoforge;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.datafixers.util.Either;
import gtnhqol.ae2qol.AE2QoL;
import gtnhqol.ae2qol.Payloads;
import gtnhqol.ae2qol.client.Client;
import gtnhqol.ae2qol.client.ClientPlatform;
import gtnhqol.ae2qol.client.Commands;
import gtnhqol.ae2qol.client.ConfigScreen;
import gtnhqol.ae2qol.client.Keys;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
//#if >=26.1.2
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
//#else
import net.neoforged.neoforge.network.PacketDistributor;
//#endif
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.fluids.FluidStack;

/** The NeoForge client entry point: keys, screen events, tooltips and commands. */
@Mod(value = AE2QoL.MODID, dist = Dist.CLIENT)
public final class NeoForgeClient implements ClientPlatform {

    //#if >=26.1.2
    private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(AE2QoL.id("main"));
    //#else
    private static final String CATEGORY = "key.categories.ae2qol";
    //#endif

    public NeoForgeClient(IEventBus modBus, ModContainer container) {
        // GUI context: these only act in screens and never take Ctrl, Shift or T from the game
        Keys.count = key("key.ae2qol.count", InputConstants.KEY_LCONTROL);
        Keys.ingredient = key("key.ae2qol.ingredient", InputConstants.KEY_LSHIFT);
        Keys.preview = key("key.ae2qol.preview", InputConstants.KEY_LCONTROL);
        Keys.nopreview = key("key.ae2qol.nopreview", InputConstants.KEY_LALT);
        Keys.search = key("key.ae2qol.search", InputConstants.KEY_T);

        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            //#if >=26.1.2
            e.registerCategory(CATEGORY);
            //#endif
            e.register(Keys.count);
            e.register(Keys.ingredient);
            e.register(Keys.preview);
            e.register(Keys.nopreview);
            e.register(Keys.search);
        });
        modBus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(() -> Client.init(this)));
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> new ConfigScreen(parent));

        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> Client.tick());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> Client.leftWorld());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> Client.leftWorld());
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Init.Post e) -> {
            AbstractWidget button = Client.button(e.getScreen());
            if (button != null) e.addListener(button);
        });
        NeoForge.EVENT_BUS.addListener((RegisterClientCommandsEvent e) -> {
            if (AE2QoL.ae2Loaded()) e.getDispatcher().register(Commands.nee());
        });
        input();
        tooltips();
    }

    private static void input() {
        // NEI Rewrite has the same search key and cancels the press: hear it anyway, to close NEI's recipe window
        boolean canceled = AE2QoL.neiLoaded();
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, canceled, ScreenEvent.KeyPressed.Pre.class, e -> {
            //#if >=26.1.2
            if (Client.keyPressed(e.getScreen(), e.getKeyEvent())) e.setCanceled(true);
            //#else
            if (Client.keyPressed(e.getScreen(), e.getKeyCode(), e.getScanCode())) e.setCanceled(true);
            //#endif
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, canceled, ScreenEvent.MouseButtonPressed.Pre.class, e -> {
            //#if >=26.1.2
            if (Client.mousePressed(e.getScreen(), e.getMouseButtonEvent())) e.setCanceled(true);
            //#else
            if (Client.mousePressed(e.getScreen(), e.getButton())) e.setCanceled(true);
            //#endif
        });
    }

    private static void tooltips() {
        NeoForge.EVENT_BUS.addListener((ItemTooltipEvent e) -> Client.tooltip(e.getItemStack(), e.getToolTip()));
        // A fluid in the recipe viewer has no item tooltip
        NeoForge.EVENT_BUS.addListener((RenderTooltipEvent.GatherComponents e) -> {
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
        //#if <=26.2
        return new KeyMapping(name, KeyConflictContext.GUI, InputConstants.Type.KEYSYM, code, CATEGORY);
        //#else
        return new KeyMapping(name, KeyConflictContext.GUI, InputConstants.Type.KEYBOARD, code, CATEGORY);
        //#endif
    }

    @Override
    public boolean serverHasMod() {
        var connection = Minecraft.getInstance().getConnection();
        //#if >=26.1.2
        return connection != null && connection.hasChannel(Payloads.ToServer.TYPE);
        //#else
        return connection != null && connection.hasChannel(Payloads.ToServer.TYPE.id());
        //#endif
    }

    @Override
    public void sendToServer(byte[] data) {
        //#if >=26.1.2
        ClientPacketDistributor.sendToServer(new Payloads.ToServer(data));
        //#else
        PacketDistributor.sendToServer(new Payloads.ToServer(data));
        //#endif
    }

    @Override
    public InputConstants.Key boundKey(KeyMapping mapping) {
        return mapping.getKey();
    }
}
