package gtnhqol.ae2qol.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.function.IntPredicate;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;

/**
 * The hotkeys of section 2 of the spec. All of them only act inside screens, so the loaders keep them away from the
 * game's own key handling, and the code reads the keyboard itself. Left and right Shift, Ctrl and Alt count as one key,
 * as they do in NEI.
 */
public final class Keys {

    public static KeyMapping count;
    public static KeyMapping ingredient;
    public static KeyMapping preview;
    public static KeyMapping nopreview;
    public static KeyMapping search;

    /** Whether the keyboard key with this code is down right now. The test driver replaces it to hold keys. */
    public static IntPredicate keyboard = Keys::physical;

    private Keys() {
    }

    /** Whether the key is held right now. Nothing is held while a text field has the focus. */
    public static boolean down(KeyMapping mapping) {
        if (mapping == null || mapping.isUnbound() || typing()) return false;
        InputConstants.Key key = Client.platform.boundKey(mapping);
        if (key.getType() == InputConstants.Type.MOUSE) return mouse(key.getValue());
        return held(key.getValue());
    }

    /** Alt held, which is what shows NEI's hotkey lines whatever the keys are bound to. */
    public static boolean alt() {
        return !typing() && (raw(InputConstants.KEY_LALT) || raw(InputConstants.KEY_RALT));
    }

    public static boolean shift() {
        return raw(InputConstants.KEY_LSHIFT) || raw(InputConstants.KEY_RSHIFT);
    }

    /** Ctrl as the game counts it (Command on a Mac), or a Ctrl key. */
    public static boolean control() {
        //#if <=1.21.1
        boolean game = Screen.hasControlDown();
        //#else
        boolean game = Minecraft.getInstance().hasControlDown();
        //#endif
        return game || raw(InputConstants.KEY_LCONTROL) || raw(InputConstants.KEY_RCONTROL);
    }

    private static boolean held(int code) {
        if (code == InputConstants.KEY_LSHIFT || code == InputConstants.KEY_RSHIFT) return shift();
        if (code == InputConstants.KEY_LCONTROL || code == InputConstants.KEY_RCONTROL) {
            return raw(InputConstants.KEY_LCONTROL) || raw(InputConstants.KEY_RCONTROL);
        }
        if (code == InputConstants.KEY_LALT || code == InputConstants.KEY_RALT) {
            return raw(InputConstants.KEY_LALT) || raw(InputConstants.KEY_RALT);
        }
        return raw(code);
    }

    private static boolean raw(int code) {
        return keyboard.test(code);
    }

    private static boolean physical(int code) {
        //#if <=1.21.1
        return InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), code);
        //#elif <=26.2
        return InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), code);
        //#else
        return InputConstants.isKeyDown(code);
        //#endif
    }

    private static boolean mouse(int button) {
        //#if <=26.3
        var mouse = Minecraft.getInstance().mouseHandler;
        if (button == InputConstants.MOUSE_BUTTON_LEFT) return mouse.isLeftPressed();
        if (button == InputConstants.MOUSE_BUTTON_RIGHT) return mouse.isRightPressed();
        if (button == InputConstants.MOUSE_BUTTON_MIDDLE) return mouse.isMiddlePressed();
        return false;
        //#else
        // 26.4 dropped those getters; bit (button - 1) of SDL's mask is set while the button is held
        int held = org.lwjgl.sdl.SDLMouse.SDL_GetMouseState((java.nio.FloatBuffer) null, null);
        return button > 0 && (held & 1 << button - 1) != 0;
        //#endif
    }

    private static boolean typing() {
        Screen screen = Draw.screen();
        return screen != null && screen.getFocused() instanceof EditBox box && box.isFocused();
    }

    /** NEI's short name of a key ("CTRL", "SHIFT", "ALT", or the key's own name). */
    public static String name(KeyMapping mapping) {
        if (mapping == null || mapping.isUnbound()) return null;
        InputConstants.Key key = Client.platform.boundKey(mapping);
        if (key.getType() != InputConstants.Type.MOUSE) {
            int code = key.getValue();
            if (code == InputConstants.KEY_LSHIFT || code == InputConstants.KEY_RSHIFT) return "SHIFT";
            if (code == InputConstants.KEY_LCONTROL || code == InputConstants.KEY_RCONTROL) return "CTRL";
            if (code == InputConstants.KEY_LALT || code == InputConstants.KEY_RALT) return "ALT";
        }
        return key.getDisplayName().getString();
    }
}
