package gtnhqol.ae2qol.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.ae2qol.AE2QoL;
import gtnhqol.ae2qol.client.Client;
import gtnhqol.ae2qol.client.ClientPlatform;
import gtnhqol.ae2qol.client.Commands;
import gtnhqol.ae2qol.client.Keys;
import java.util.Map;
import java.util.WeakHashMap;
import mezz.jei.api.fabric.ingredients.fluids.IJeiFluidIngredient;
//#if 1.21.1
import mezz.jei.api.registration.IRecipeTransferRegistration;
//#endif
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.event.Event;
//#if <=1.21.1
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
//#else
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
//#endif
//#if >=1.21.1
import gtnhqol.ae2qol.Payloads;
//#else
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.FriendlyByteBuf;
//#endif
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.level.material.Fluid;

/** The Fabric client entry point: keys, screen events, tooltips and commands. */
public final class FabricClient implements ClientModInitializer, ClientPlatform {

    /** How many times each screen was set up: only the registration of the newest one does anything. */
    private static final Map<Screen, Integer> INITS = new WeakHashMap<>();

    //#if <=1.21.1
    private static final String CATEGORY = "key.categories.ae2qol";
    //#else
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(AE2QoL.id("main"));
    //#endif

    @Override
    public void onInitializeClient() {
        keys();
        Client.init(this);
        //#if >=1.21.1
        ClientPlayNetworking.registerGlobalReceiver(Payloads.ToClient.TYPE,
                (payload, context) -> Client.receive(payload.data()));
        //#else
        ClientPlayNetworking.registerGlobalReceiver(FabricEntry.TO_CLIENT, (mc, handler, buf, sender) -> {
            byte[] data = buf.readByteArray(FabricEntry.MAX_BYTES);
            mc.execute(() -> Client.receive(data));
        });
        //#endif
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            KeyTable.fix();
            Client.tick();
        });
        ClientLifecycleEvents.CLIENT_STARTED.register(mc -> KeyTable.fix());
        // At once, not through mc.execute: that can run after the server's first message and undo what it set
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> Client.leftWorld());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(Client::leftWorld));
        //#if 1.20.1
        ItemTooltipCallback.EVENT.register((stack, flag, lines) -> Client.tooltip(stack, lines));
        //#else
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> Client.tooltip(stack, lines));
        //#endif
        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> screen(screen));
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registries) -> {
            if (AE2QoL.ae2Loaded()) dispatcher.register(Commands.nee());
        });
    }

    //#if 1.21.1
    @Override
    public void registerTransfer(Object registration) {
        Ae2Transfer.register((IRecipeTransferRegistration) registration);
    }
    //#endif

    @Override
    public Fluid fluidOf(Object ingredient) {
        if (!(ingredient instanceof IJeiFluidIngredient fluid)) return null;
        //#if 1.20.1
        return fluid.getFluid();
        //#else
        return fluid.getFluidVariant().getFluid();
        //#endif
    }

    private static void screen(Screen screen) {
        input(screen);
        AbstractWidget button = Client.button(screen);
        if (button == null) return;
        //#if <=1.21.1
        Screens.getButtons(screen).add(button);
        //#else
        Screens.getWidgets(screen).add(button);
        //#endif
    }

    private static void input(Screen screen) {
        // Fabric may keep the events of a screen when it is laid out again, so only the newest registration acts
        int mine = INITS.merge(screen, 1, Integer::sum);
        // ahead of other mods: NEI Rewrite has the same search key, and would leave its recipe window open
        var first = AE2QoL.id("search_key");
        var keys = ScreenKeyboardEvents.allowKeyPress(screen);
        var clicks = ScreenMouseEvents.allowMouseClick(screen);
        keys.addPhaseOrdering(first, Event.DEFAULT_PHASE);
        clicks.addPhaseOrdering(first, Event.DEFAULT_PHASE);
        // on 1.20.1 and 1.21.1 NEI Rewrite listens in an early phase of its own
        //#if 1.20.1
        var nei = new net.minecraft.resources.ResourceLocation("notenoughitems", "early");
        //#elif 1.21.1
        var nei = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("notenoughitems", "early");
        //#endif
        //#if <=1.21.1
        keys.addPhaseOrdering(first, nei);
        clicks.addPhaseOrdering(first, nei);
        //#endif
        //#if <=1.21.1
        keys.register(first, (s, key, scan, modifiers) ->
                INITS.getOrDefault(s, 0) != mine || !Client.keyPressed(s, key, scan));
        clicks.register(first, (s, x, y, button) ->
                INITS.getOrDefault(s, 0) != mine || !Client.mousePressed(s, button));
        //#else
        keys.register(first, (s, event) ->
                INITS.getOrDefault(s, 0) != mine || !Client.keyPressed(s, event));
        clicks.register(first, (s, event) ->
                INITS.getOrDefault(s, 0) != mine || !Client.mousePressed(s, event));
        //#endif
    }

    private static void keys() {
        Keys.count = key("key.ae2qol.count", InputConstants.KEY_LCONTROL);
        Keys.ingredient = key("key.ae2qol.ingredient", InputConstants.KEY_LSHIFT);
        Keys.preview = key("key.ae2qol.preview", InputConstants.KEY_LCONTROL);
        Keys.nopreview = key("key.ae2qol.nopreview", InputConstants.KEY_LALT);
        Keys.search = key("key.ae2qol.search", InputConstants.KEY_T);
    }

    private static KeyMapping key(String name, int code) {
        //#if <=26.2
        KeyMapping mapping = new KeyMapping(name, InputConstants.Type.KEYSYM, code, CATEGORY);
        //#else
        KeyMapping mapping = new KeyMapping(name, InputConstants.Type.KEYBOARD, code, CATEGORY);
        //#endif
        KeyTable.register(mapping);
        //#if <=1.21.1
        return KeyBindingHelper.registerKeyBinding(mapping);
        //#else
        return KeyMappingHelper.registerKeyMapping(mapping);
        //#endif
    }

    @Override
    public boolean serverHasMod() {
        if (Minecraft.getInstance().getConnection() == null) return false;
        //#if >=1.21.1
        return ClientPlayNetworking.canSend(Payloads.ToServer.TYPE);
        //#else
        return ClientPlayNetworking.canSend(FabricEntry.TO_SERVER);
        //#endif
    }

    @Override
    public void sendToServer(byte[] data) {
        //#if >=1.21.1
        ClientPlayNetworking.send(new Payloads.ToServer(data));
        //#else
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeByteArray(data);
        ClientPlayNetworking.send(FabricEntry.TO_SERVER, buf);
        //#endif
    }

    @Override
    public InputConstants.Key boundKey(KeyMapping mapping) {
        return KeyTable.boundKey(mapping);
    }
}
