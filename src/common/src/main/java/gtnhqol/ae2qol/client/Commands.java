package gtnhqol.ae2qol.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import gtnhqol.ae2qol.AE2QoL;
import gtnhqol.ae2qol.Config;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The /nee client commands (NotEnoughEnergistics NEECommands), with recipe category ids for GTNH's processor names. */
public final class Commands {

    private Commands() {
    }

    /** The command tree, for whichever command source the loader's client dispatcher uses. */
    public static <S> LiteralArgumentBuilder<S> nee() {
        return Commands.<S>literal("nee")
                .executes(context -> say("See /nee help"))
                .then(Commands.<S>literal("help").executes(context -> {
                    say("Usage:");
                    say("/nee add blacklist/priorityItem [category]");
                    say("/nee add itemCombination category");
                    return say("/nee add priorityMod modid");
                }))
                .then(Commands.<S>literal("processor").executes(context -> {
                    for (String category : Client.categories()) AE2QoL.LOGGER.info("Recipe category: {}", category);
                    return 1;
                }))
                .then(Commands.<S>literal("reload").executes(context -> {
                    Config.load();
                    return 1;
                }))
                .then(Commands.<S>literal("add")
                        .then(Commands.<S>listItem("blacklist", true))
                        .then(Commands.<S>listItem("priorityItem", false))
                        .then(Commands.<S>literal("priorityMod").then(Commands.<S>argument("modid")
                                .executes(context -> priorityMod(StringArgumentType.getString(context, "modid")))))
                        .then(Commands.<S>literal("itemCombination").then(Commands.<S>argument("category")
                                .executes(context -> combine(StringArgumentType.getString(context, "category"))))));
    }

    private static <S> LiteralArgumentBuilder<S> literal(String name) {
        return LiteralArgumentBuilder.literal(name);
    }

    private static <S> RequiredArgumentBuilder<S, String> argument(String name) {
        return RequiredArgumentBuilder.argument(name, StringArgumentType.greedyString());
    }

    private static <S> LiteralArgumentBuilder<S> listItem(String name, boolean blacklist) {
        return Commands.<S>literal(name)
                .executes(context -> add(blacklist, null))
                .then(Commands.<S>argument("category")
                        .executes(context -> add(blacklist, StringArgumentType.getString(context, "category"))));
    }

    /** Adds the held item to the blacklist or the priority list, once. */
    private static int add(boolean blacklist, String category) {
        ItemStack held = Minecraft.getInstance().player.getMainHandItem();
        if (held.isEmpty()) return 0;
        if (category != null && !Client.categories().contains(category)) {
            say("Can't find identifier: " + category);
            category = null;
        }
        String id = String.valueOf(BuiltInRegistries.ITEM.getKey(held.getItem()));
        int colon = id.indexOf(':');
        Config.Entry added = new Config.Entry(id.substring(0, colon), id.substring(colon + 1), category);
        Config.Transfer transfer = Config.get().transfer;
        List<Config.Entry> list = blacklist ? transfer.transformItemBlacklist : transfer.transformItemPriorityList;
        for (Config.Entry entry : list) {
            if (entry.modid.equals(added.modid) && entry.name.equals(added.name)
                    && java.util.Objects.equals(entry.category, added.category)) {
                return 1;
            }
        }
        list.add(added);
        Config.save();
        return 1;
    }

    private static int priorityMod(String modid) {
        List<String> mods = Config.get().transfer.transformPriorityModList;
        if (!mods.contains(modid)) {
            mods.add(modid);
            Config.save();
        }
        return 1;
    }

    private static int combine(String category) {
        List<String> whitelist = Config.get().transfer.itemCombinationWhitelist;
        if (whitelist.contains(category)) return 1;
        if (!Client.categories().contains(category)) return say("Can't find identifier: " + category);
        whitelist.add(category);
        Config.save();
        return 1;
    }

    private static int say(String text) {
        Minecraft.getInstance().player.sendSystemMessage(Component.literal(text));
        return 1;
    }
}
