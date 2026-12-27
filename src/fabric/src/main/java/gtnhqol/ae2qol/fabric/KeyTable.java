package gtnhqol.ae2qol.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.ae2qol.AE2QoL;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
//#if >=26.1.2
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
//#else
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
//#endif
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * Vanilla keeps one key mapping per key in a static table in {@code KeyMapping}. Our keys only act in screens and the
 * mod reads the keyboard itself, but while they sit in that table they take Ctrl, Shift or T away from sprinting,
 * sneaking and chat. NeoForge has key contexts for this; on Fabric {@link #fix} takes our mappings out of the table and
 * puts back what was there.
 *
 * The table is found by its type (a static map keyed by {@code InputConstants.Key}), so no field name is needed. If it
 * looks different in some version nothing is changed.
 */
final class KeyTable {

    private static final List<KeyMapping> GUI_ONLY = new ArrayList<>();
    private static Map<Object, Object> table;
    private static boolean searched;

    private KeyTable() {
    }

    static void register(KeyMapping mapping) {
        GUI_ONLY.add(mapping);
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> table() {
        if (searched) return table;
        searched = true;
        for (Field field : KeyMapping.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || !Map.class.isAssignableFrom(field.getType())) continue;
            if (!(field.getGenericType() instanceof ParameterizedType type)) continue;
            Type[] arguments = type.getActualTypeArguments();
            if (arguments.length == 2 && arguments[0] == InputConstants.Key.class) {
                try {
                    field.setAccessible(true);
                    table = (Map<Object, Object>) field.get(null); // a mapping, or a list of them, per key
                } catch (ReflectiveOperationException | RuntimeException e) {
                    AE2QoL.LOGGER.warn("Could not read the key table", e);
                }
                break;
            }
        }
        if (table == null) AE2QoL.LOGGER.info("Key table not found: our hotkeys may share keys with the game");
        return table;
    }

    static InputConstants.Key boundKey(KeyMapping mapping) {
        //#if >=26.1.2
        return KeyMappingHelper.getBoundKeyOf(mapping);
        //#else
        return KeyBindingHelper.getBoundKeyOf(mapping);
        //#endif
    }

    /** Cheap when there is nothing to do, so it also runs each tick: changing a control rebuilds the table. */
    static void fix() {
        Map<Object, Object> map = table();
        var options = Minecraft.getInstance().options;
        if (map == null || options == null) return;
        for (KeyMapping ours : GUI_ONLY) {
            InputConstants.Key key = boundKey(ours);
            Object current = map.get(key);
            if (current instanceof KeyMapping single) {
                if (!GUI_ONLY.contains(single)) continue;
                map.remove(key);
                for (KeyMapping other : options.keyMappings) {
                    if (!GUI_ONLY.contains(other) && boundKey(other).equals(key)) {
                        map.put(key, other);
                        break;
                    }
                }
            } else if (current instanceof List<?> list) {
                List<Object> kept = new ArrayList<>(list);
                if (!kept.removeIf(GUI_ONLY::contains)) continue;
                if (kept.isEmpty()) map.remove(key);
                else map.put(key, kept);
            }
        }
    }
}
