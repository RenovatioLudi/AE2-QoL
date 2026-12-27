package gtnhqol.ae2qol.client.ae2;

import gtnhqol.ae2qol.AE2QoL;
import gtnhqol.ae2qol.Config;
import gtnhqol.ae2qol.Net;
import gtnhqol.ae2qol.client.Client;
import gtnhqol.ae2qol.client.Draw;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

/**
 * "Amount in System" lines in item tooltips (InventoryBogoSorter's Ae2TooltipClient): the answers are cached, and
 * requests are collected for 100 ms and rate limited.
 */
public final class AmountTooltips {

    private static final long CACHE_MS = 3000;
    private static final long ZERO_MS = 1500;
    private static final long NO_SYSTEM_MS = 5000;
    private static final long BATCH_MS = 100;
    private static final long TIMEOUT_MS = 15000;
    private static final long CLEANUP_MS = 30000;
    private static final int PER_SECOND = 8;
    private static final int BURST = 16;
    private static final int MAX_ENTRIES = 4096;
    private static final int HOT_HITS = 10;
    /** Under the size Minecraft allows a client to send. */
    private static final int MAX_BYTES = 30000;

    /** An item with its data, or a fluid. */
    private static final class Key {
        final ItemStack stack;
        final Fluid fluid;

        Key(ItemStack stack, Fluid fluid) {
            this.stack = stack;
            this.fluid = fluid;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Key other) || fluid != other.fluid) return false;
            if (fluid != null) return true;
            //#if 1.20.1
            return ItemStack.isSameItemSameTags(stack, other.stack);
            //#else
            return ItemStack.isSameItemSameComponents(stack, other.stack);
            //#endif
        }

        @Override
        public int hashCode() {
            if (fluid != null) return fluid.hashCode();
            //#if 1.20.1
            return stack.getItem().hashCode() * 31 + (stack.getTag() == null ? 0 : stack.getTag().hashCode());
            //#else
            return ItemStack.hashItemAndComponents(stack);
            //#endif
        }
    }

    private static final class Amount {
        boolean answered;
        boolean pending;
        int status;
        long amount;
        long answeredAt;
        long requestedAt;
        long retryAt;
        long lastAccess;
        int hits;
    }

    private static final Map<Key, Amount> CACHE = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, Amount> eldest) {
            return size() > MAX_ENTRIES;
        }
    };
    private static final Map<Integer, Key> REQUESTS = new HashMap<>();
    private static final Map<Key, Integer> QUEUE = new LinkedHashMap<>();

    private static boolean serverAllows = true;
    private static int nextId = 1;
    private static double tokens = BURST;
    private static long lastRefill;
    private static long nextFlush;
    private static long nextCleanup;
    private static int contextStatus = Net.NO_SYSTEM;
    private static long contextRetryAt;

    private AmountTooltips() {
    }

    public static void reset() {
        serverAllows = true;
        clear();
    }

    private static void clear() {
        contextStatus = Net.NO_SYSTEM;
        contextRetryAt = 0;
        CACHE.clear();
        REQUESTS.clear();
        QUEUE.clear();
    }

    public static void serverAllows(boolean allowed) {
        serverAllows = allowed;
        if (!allowed) clear();
    }

    /** A terminal screen opened: ask again for everything. */
    public static void terminalOpened() {
        CACHE.clear();
        REQUESTS.clear();
        QUEUE.clear();
    }

    private static boolean enabled() {
        return Config.get().ae2Integration.enableAmountTooltips && serverAllows && AE2QoL.ae2Loaded()
                && Client.platform.serverHasMod();
    }

    private static long now() {
        return System.nanoTime() / 1_000_000;
    }

    /** The lines for an item tooltip, when this one is for the item under the mouse. */
    public static void item(ItemStack stack, List<Component> lines) {
        Minecraft mc = Minecraft.getInstance();
        // Tooltips are also built for search indexes: only the hovered item is worth a lookup
        if (stack.isEmpty() || !mc.isSameThread() || mc.player == null || Draw.screen() == null || !enabled()) return;
        Screen screen = Draw.screen();
        ItemStack over = Client.hover == null ? ItemStack.EMPTY : Client.hover.overlayItem();
        if (over.isEmpty()) {
            Slot slot = Client.slotUnderMouse(screen);
            if (virtual(screen, slot)) return;
            if (slot != null && slot.hasItem()) {
                // another mod may build a second tooltip meanwhile, for the item worn say
                if (ItemStack.matches(stack, slot.getItem())) add(new Key(slot.getItem().copyWithCount(1), null), lines, screen);
                return;
            }
        }
        if (Client.hover == null) return;
        ItemStack hovered = over.isEmpty() ? Client.hover.screenItem() : over;
        if (!hovered.isEmpty() && hovered.getItem() == stack.getItem()) add(new Key(stack.copyWithCount(1), null), lines, screen);
    }

    /**
     * One of a terminal's slots that shows something without holding it: what the network stores, and the pattern
     * slots. GTNH adds no line over these.
     */
    private static boolean virtual(Screen screen, Slot slot) {
        if (slot == null || !TerminalSearch.isTerminal(screen)) return false;
        for (Class<?> type = slot.getClass(); type != null; type = type.getSuperclass()) {
            String name = type.getSimpleName();
            if (name.equals("RepoSlot") || name.equals("FakeSlot")) return true;
        }
        return false;
    }

    /** The last fluid amount put in a tooltip, which the test driver reads. */
    public static String lastFluid = "";

    /** The lines for a fluid's tooltip in the recipe viewer. */
    public static void fluid(List<Component> lines) {
        Screen screen = Draw.screen();
        if (screen == null || Client.hover == null || !Minecraft.getInstance().isSameThread() || !enabled()) return;
        // Fabric asks through two methods of which one calls the other: add the lines once
        for (Component line : lines) {
            if (line.getContents() instanceof TranslatableContents text && text.getKey().startsWith("ae2qol.tooltip.")) return;
        }
        Object ingredient = Client.hover.overlayIngredient();
        // The screen's own entry under the mouse, unless it is in one of the terminal's virtual slots
        if (ingredient == null && !virtual(screen, Client.slotUnderMouse(screen))) {
            ingredient = Client.hover.hoveredIngredient();
        }
        Fluid fluid = ingredient == null ? null : Client.platform.fluidOf(ingredient);
        if (fluid != null) add(new Key(ItemStack.EMPTY, fluid), lines, screen);
    }

    /** The lines for a fluid in a tooltip NEI draws itself, which names the fluid. */
    static void neiFluid(Fluid fluid, List<Component> lines) {
        Screen screen = Draw.screen();
        if (screen == null || !enabled()) return;
        add(new Key(ItemStack.EMPTY, fluid), lines, screen);
    }

    private static void add(Key key, List<Component> lines, Screen screen) {
        long now = now();
        boolean terminal = TerminalSearch.isTerminalContext(screen);
        if (!terminal && contextStatus == Net.OUT_OF_RANGE && now < contextRetryAt) {
            outOfRange(lines);
            return;
        }
        Amount entry = CACHE.computeIfAbsent(key, k -> new Amount());
        entry.lastAccess = now;
        entry.hits++;
        cleanup(now);

        if (entry.answered && now - entry.answeredAt <= ttl(entry)) {
            answer(lines, entry, key);
            return;
        }
        if ((!entry.pending || now - entry.requestedAt > TIMEOUT_MS) && now >= entry.retryAt) request(key, entry, now);
        if (entry.answered) {
            answer(lines, entry, key);
        } else if (terminal || contextStatus != Net.NO_SYSTEM) {
            lines.add(Component.empty());
            lines.add(Component.translatable("ae2qol.tooltip.amount_checking").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    private static long ttl(Amount entry) {
        if (entry.status == Net.NO_SYSTEM || entry.status == Net.OUT_OF_RANGE || entry.status == Net.UNSUPPORTED) {
            return NO_SYSTEM_MS;
        }
        if (entry.amount <= 0 || entry.status == Net.ERROR) return ZERO_MS;
        return entry.hits >= HOT_HITS ? CACHE_MS * 2 : CACHE_MS;
    }

    private static void answer(List<Component> lines, Amount entry, Key key) {
        if (entry.status == Net.OUT_OF_RANGE) {
            outOfRange(lines);
        } else if (entry.status == Net.OK) {
            String amount = number(entry.amount) + (key.fluid != null ? " mB" : "");
            if (key.fluid != null) lastFluid = amount;
            lines.add(Component.empty());
            lines.add(Component.translatable("ae2qol.tooltip.amount_in_system",
                    Component.literal(amount).withStyle(ChatFormatting.GOLD)).withStyle(ChatFormatting.GRAY));
        }
    }

    /** Grouped digits; from a trillion, up to three significant digits and an exponent (GTNHLib formatNumber). */
    private static String number(long value) {
        if (value < 1_000_000_000_000L) return String.format(Locale.ROOT, "%,d", value);
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.ROOT);
        symbols.setExponentSeparator("e");
        DecimalFormat format = new DecimalFormat("0.##E0", symbols);
        format.setRoundingMode(RoundingMode.HALF_UP);
        return format.format(value);
    }

    private static void outOfRange(List<Component> lines) {
        lines.add(Component.empty());
        lines.add(Component.translatable("ae2qol.tooltip.amount_out_of_range").withStyle(ChatFormatting.RED));
    }

    private static void request(Key key, Amount entry, long now) {
        if (lastRefill <= 0) lastRefill = now;
        tokens = Math.min(BURST, tokens + (now - lastRefill) * PER_SECOND / 1000.0);
        lastRefill = now;
        if (tokens < 1) {
            entry.retryAt = now + 250;
            return;
        }
        tokens -= 1;
        REQUESTS.values().remove(key);
        int id = nextId++;
        if (nextId <= 0) nextId = 1;
        REQUESTS.put(id, key);
        QUEUE.put(key, id);
        entry.pending = true;
        entry.requestedAt = now;
        entry.retryAt = now + TIMEOUT_MS;
    }

    /** Sends what has been asked for since the last batch. */
    public static void flush() {
        long now = now();
        if (QUEUE.isEmpty() || now < nextFlush) return;
        if (!enabled()) {
            clear();
            return;
        }
        if (Minecraft.getInstance().level == null) {
            clear();
            return;
        }
        nextFlush = now + BATCH_MS;
        var registries = Minecraft.getInstance().level.registryAccess();
        List<byte[]> entries = new ArrayList<>();
        int size = 0;
        Iterator<Map.Entry<Key, Integer>> queued = QUEUE.entrySet().iterator();
        while (queued.hasNext() && entries.size() < Net.MAX_BATCH) {
            Map.Entry<Key, Integer> next = queued.next();
            FriendlyByteBuf one = Net.buffer(registries);
            one.writeInt(next.getValue());
            Fluid fluid = next.getKey().fluid;
            one.writeBoolean(fluid != null);
            if (fluid != null) one.writeVarInt(BuiltInRegistries.FLUID.getId(fluid));
            else Net.writeStack(one, next.getKey().stack);
            byte[] bytes = Net.bytes(one);
            // An item with more data than can be sent is left unanswered
            if (bytes.length > MAX_BYTES) {
                queued.remove();
                continue;
            }
            if (size + bytes.length > MAX_BYTES) break;
            size += bytes.length;
            entries.add(bytes);
            queued.remove();
        }
        if (entries.isEmpty()) return;
        FriendlyByteBuf out = Net.message(Net.AE_AMOUNTS, registries);
        out.writeVarInt(entries.size());
        for (byte[] bytes : entries) out.writeBytes(bytes);
        Client.platform.sendToServer(Net.bytes(out));
    }

    public static void receive(FriendlyByteBuf in) {
        contextStatus = in.readByte();
        int count = in.readVarInt();
        long now = now();
        int retryAfter = 0;
        for (int i = 0; i < count; i++) {
            int id = in.readInt();
            int status = in.readByte();
            long amount = in.readLong();
            int retry = in.readVarInt();
            retryAfter = Math.max(retryAfter, retry);
            Key key = REQUESTS.remove(id);
            if (key == null) continue;
            Amount entry = CACHE.computeIfAbsent(key, k -> new Amount());
            entry.pending = false;
            entry.requestedAt = now;
            entry.retryAt = now + Math.max(retry, status == Net.OK ? 0 : 500);
            if (status == Net.THROTTLED) continue;
            if (status == Net.ERROR) {
                if (entry.answered) entry.answeredAt = now;
                continue;
            }
            entry.answered = true;
            entry.status = status;
            entry.amount = status == Net.OK ? amount : 0;
            entry.answeredAt = now;
        }
        contextRetryAt = now + retryAfter;
    }

    private static void cleanup(long now) {
        if (now < nextCleanup) return;
        nextCleanup = now + CLEANUP_MS;
        CACHE.values().removeIf(e -> !e.pending && now - e.lastAccess > CLEANUP_MS);
        REQUESTS.values().removeIf(key -> !CACHE.containsKey(key));
    }
}
