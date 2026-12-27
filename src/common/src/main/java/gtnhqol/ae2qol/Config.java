package gtnhqol.ae2qol;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * config/ae2qol.json. Option names and defaults are NotEnoughEnergistics' (config/NEEConfig.java) and
 * InventoryBogoSorter's.
 */
public final class Config {

    /** What merging identical processing inputs does; the order is the order the button cycles in. */
    public enum Combination {
        DISABLED, ENABLED, WHITELIST
    }

    /** One line of an item list: the item, and the recipe category it is limited to (null: every category). */
    public static final class Entry {
        public String modid;
        public String name;
        public String category;

        public Entry() {
        }

        public Entry(String modid, String name, String category) {
            this.modid = modid;
            this.name = name;
            this.category = category;
        }

        public boolean matches(String itemId, String recipeCategory) {
            return itemId.equals(modid + ":" + name) && (category == null || category.equals(recipeCategory));
        }
    }

    public static final class Transfer {
        public List<Entry> transformItemBlacklist = new ArrayList<>();
        public List<Entry> transformItemPriorityList = new ArrayList<>();
        public List<String> transformPriorityModList = new ArrayList<>();
        public Combination itemCombinationMode = Combination.ENABLED;
        public List<String> itemCombinationWhitelist = new ArrayList<>();
        public boolean includeNonConsumableIngredients = false;
    }

    public static final class Helper {
        public boolean matchOnCraftableItems = true;
        public boolean drawHighlight = true;
    }

    public static final class Other {
        public boolean allowSynchronousSwitchIngredient = true;
        public boolean enableNEIDragDrop = true;
        public boolean useStackSizeFromNEI = true;
        public boolean keepGhostitems = true;
        public int draggedStackDefaultSize = 1;
    }

    public static final class Ae2Integration {
        public boolean enableAmountTooltips = true;
        public boolean enableTerminalHoverSearch = true;
    }

    public static final class Tree {
        /** The largest tree, in bytes, the server sends (AE2's MaxCraftingTreeVisualizationSize). */
        public int maxCraftingTreeVisualizationSize = 32 * 1024 * 1024;
    }

    public Transfer transfer = new Transfer();
    public Helper helper = new Helper();
    public Other other = new Other();
    public Ae2Integration ae2Integration = new Ae2Integration();
    public Tree tree = new Tree();

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().serializeNulls().create();
    private static Config current = new Config();

    public static Config get() {
        return current;
    }

    private static Path file() {
        return AE2QoL.platform.configDir().resolve(AE2QoL.MODID + ".json");
    }

    /** Reads the file, or writes the defaults when there is none or it cannot be read. */
    public static void load() {
        Path file = file();
        if (!Files.exists(file)) {
            current = new Config();
            save();
            return;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Config read = GSON.fromJson(reader, Config.class);
            current = read == null ? new Config() : read.clean();
        } catch (IOException | JsonParseException e) {
            current = new Config();
            setAside(file, e);
        }
    }

    /** As Forge does with GTNH's: the broken file is renamed, so that the next save does not write over the lists. */
    private static void setAside(Path file, Exception why) {
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        Path aside = file.resolveSibling(file.getFileName() + "_" + stamp + ".errored");
        try {
            Files.move(file, aside, StandardCopyOption.REPLACE_EXISTING);
            AE2QoL.LOGGER.warn("Could not read {}, moved it to {} and using the defaults", file, aside, why);
            save();
        } catch (IOException e) {
            AE2QoL.LOGGER.warn("Could not read {} or move it aside, using the defaults", file, why);
        }
    }

    public static void save() {
        Path file = file();
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(current, writer);
            }
        } catch (IOException e) {
            AE2QoL.LOGGER.warn("Could not write {}", file, e);
        }
    }

    /** A hand-edited file may leave sections or lists out, or hold null entries. */
    private Config clean() {
        if (transfer == null) transfer = new Transfer();
        if (helper == null) helper = new Helper();
        if (other == null) other = new Other();
        if (ae2Integration == null) ae2Integration = new Ae2Integration();
        if (tree == null) tree = new Tree();
        tree.maxCraftingTreeVisualizationSize = Math.max(4096,
                Math.min(1024 * 1024 * 1024, tree.maxCraftingTreeVisualizationSize));
        transfer.transformItemBlacklist = entries(transfer.transformItemBlacklist);
        transfer.transformItemPriorityList = entries(transfer.transformItemPriorityList);
        transfer.transformPriorityModList = strings(transfer.transformPriorityModList);
        transfer.itemCombinationWhitelist = strings(transfer.itemCombinationWhitelist);
        if (transfer.itemCombinationMode == null) transfer.itemCombinationMode = Combination.ENABLED;
        other.draggedStackDefaultSize = Math.max(1, Math.min(64, other.draggedStackDefaultSize));
        return this;
    }

    private static List<Entry> entries(List<Entry> list) {
        List<Entry> out = new ArrayList<>();
        if (list != null) {
            for (Entry e : list) {
                if (e != null && e.modid != null && e.name != null) out.add(e);
            }
        }
        return out;
    }

    private static List<String> strings(List<String> list) {
        List<String> out = new ArrayList<>();
        if (list != null) {
            for (String s : list) {
                if (s != null) out.add(s);
            }
        }
        return out;
    }
}
