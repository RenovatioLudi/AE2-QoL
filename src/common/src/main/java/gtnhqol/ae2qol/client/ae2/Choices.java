package gtnhqol.ae2qol.client.ae2;

import appeng.api.stacks.GenericStack;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.inventory.Slot;

/**
 * The alternatives of the last recipe sent to a pattern, by the menu slot they were put in. Each alternative keeps the
 * amount the recipe asks for. A new recipe replaces them, and leaving the world forgets them.
 */
public final class Choices {

    private static final Map<Integer, List<GenericStack>> BY_SLOT = new HashMap<>();

    private Choices() {
    }

    public static void clear() {
        BY_SLOT.clear();
    }

    static void put(Slot slot, List<GenericStack> alternatives) {
        BY_SLOT.put(slot.index, unique(alternatives));
    }

    /** The distinct alternatives of this slot when it still holds one of them, else null. */
    static List<GenericStack> of(Slot slot) {
        List<GenericStack> alternatives = BY_SLOT.get(slot.index);
        if (alternatives == null) return null;
        GenericStack held = GenericStack.fromItemStack(slot.getItem());
        return held != null && indexOf(alternatives, held) >= 0 ? alternatives : null;
    }

    static int indexOf(List<GenericStack> alternatives, GenericStack stack) {
        for (int i = 0; i < alternatives.size(); i++) {
            if (Repo.sameData(alternatives.get(i).what(), stack.what())) return i;
        }
        return -1;
    }

    private static List<GenericStack> unique(List<GenericStack> alternatives) {
        List<GenericStack> out = new ArrayList<>();
        for (GenericStack stack : alternatives) {
            if (indexOf(out, stack) < 0) out.add(stack);
        }
        return out;
    }
}
