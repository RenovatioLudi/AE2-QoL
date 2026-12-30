# AE2 QoL

[![CurseForge downloads](https://cf.way2muchnoise.eu/1908903.svg)](https://www.curseforge.com/minecraft/mc-mods/ae2-qol)

AE2 QoL brings extras for AE2's terminals from 1.7.10 to modern Applied Energistics 2: the
NotEnoughEnergistics pattern terminal features, InventoryBogoSorter's stored amounts and search key, and the
crafting tree view. It runs on Minecraft 1.20.1 (Forge and Fabric) and on 1.21.1, 26.1.2, 26.2, 26.3 and 26.4
(NeoForge and Fabric). It is not affiliated with the GTNH team.

You need Applied Energistics 2. The "+" features also need JEI or NEI Rewrite, and on NeoForge 1.21.1 the "AE2 JEI
Integration" mod as well. NEI Rewrite is optional and adds pulling bookmarked items out of a terminal. With NEI
Rewrite, use a release newer than 1.4.2: older ones show no ticks or crosses on "+", keep their recipe window open
when you press T, leave the stored amount off fluid tooltips, and don't tell which ingredients a recipe keeps or which
outputs are by chance. The Alt hints on "+" show only with JEI. Two of the original features are missing with either one: the
rules for dragging an item from the item list onto a pattern slot (JEI's own drag works as AE2 has it), and sending a
recipe with its amounts multiplied.

On Fabric, AE2 comes from the unofficial AE2 Fabricated builds from 1.21.1 on, and there is none for 26.4.

## What it adds

- A small button on the pattern encoding terminal that chooses whether identical inputs of a processing recipe are
  joined into one slot: always, never, or only for the recipe categories on a list.
- Rules for what "+" puts into a pattern: items you never want, items or mods you prefer, and Shift to take what the
  recipe screen is showing.
- Ctrl and the wheel over a processing pattern slot changes its count. Shift and the wheel swaps in another item the
  recipe accepts, in every slot that holds the same one.
- The tooltip of a filled slot lists what else it accepts. Alt shows what the keys do.
- "Amount in System" in item tooltips while a terminal is open or you carry a linked wireless terminal. Fluids get
  the line too, in mB.
- T puts the name of the hovered item into the terminal's search box. It works from a recipe screen that you opened
  from the terminal as well.
- Ticks and crosses on "+" for ingredients your network can craft. Ctrl on "+" orders the result or what is missing,
  and Alt does the same without asking for the amount.
- A tab on AE2's craft confirmation that shows the plan as a tree, as in the original: what each step takes from
  storage, what it crafts and in which machine, and what is missing, with the branches leading to it in yellow. Click a
  request to fold it, search it, hide everything that is available, or save the whole tree as an image. This needs the
  mod on the server too.
- `/nee` commands to edit the lists in game, and a settings screen (on Fabric through Mod Menu).

The keys are under Controls, "AE2 QoL". Settings are saved in `config/ae2qol.json`.

The pattern terminal features work without the mod on the server. With it on the server too, tooltips show the stored
amounts, bookmarks can be pulled from a terminal, and Ctrl on "+" can ask for an amount of a result the network cannot
craft yet. The crafting tree needs it, since the server records how the plan was worked out. An operator can switch the
amounts off for everyone with `/ae2qol tooltip off`.

## Differences from the originals

- "+" starts from the ingredient AE2 would pick for your network, which can differ from the first one in the recipe
  viewer.
- The lists of recipes to join inputs for are per recipe category.
- With plain JEI, the ticks and crosses on "+" replace AE2's red and blue slot highlights.
- Fluid amounts are in mB.
- The Pattern Interface block is not included.
- The crafting tree shows how modern AE2 worked the plan out, so its steps and byte counts are modern AE2's. It has no
  "ignore missing" steps, and it calls the machine "Pattern Provider".
- The list view of the craft confirmation is AE2's own, with only the tab button added. The original's list of crafting CPUs,
  "Start with follow", saving the list as an image and Shift + Cancel to bookmark missing items are not included.

## Building

`tools/build.sh all` builds every version and puts the jars to test in `dist/dev/`. `tools/build.sh 26.2` builds one.

A fresh clone needs some files that are not in the repository:

- NEI Rewrite jars, 1.5.0 or newer, from CurseForge. Name each one `notenoughitems-DEV-<mc>-<loader>.jar`, put them in
  one folder and point `NEI_DEV_DIR` at it.
- For Fabric on 1.21.1 and newer, the AE2 Fabricated jar in `libs/ae2/`, under the name that `ae2_fabric` has in
  `versions/<mc>/gradle.properties` (26.2 uses `src/gradle.properties`). For 1.21.1, also remove the
  `Fabric-Loom-Version` line from the jar's `META-INF/MANIFEST.MF`.
- Mod Menu for each version, as `libs/modmenu/modmenu-<mc>.jar`.

Gradle needs JDK 25. The build script runs it offline. On a new machine, run `python3 tools/sync.py <mc>` and then `./gradlew build` once
in `Versions/<mc>` to download what Gradle needs.

## Credits and license

The pattern terminal features come from
[NotEnoughEnergistics](https://github.com/GTNewHorizons/NotEnoughEnergistics) by vfyjxf (MIT), GTNH's version at tag
`1.7.50`. The button art is from that project. The stored amounts and the search key come from GTNH's
[InventoryBogoSorter](https://github.com/GTNewHorizons/InventoryBogoSorter) by brachy84 (LGPL-3.0), tag `1.3.55-GTNH`. The tick and cross icon is
from [GTNH's NotEnoughItems](https://github.com/GTNewHorizons/NotEnoughItems) (LGPL-3.0).

The crafting tree view comes from [GTNH's Applied Energistics 2](https://github.com/GTNewHorizons/Applied-Energistics-2-Unofficial)
(LGPL-3.0), tag `rv3-beta-1095-GTNH`. Its three textures in `textures/gui/tree/` are (c) AlgorithmX2 et al and stay
under [CC BY-NC-SA 3.0](https://creativecommons.org/licenses/by-nc-sa/3.0/), which does not allow commercial use.

AE2 QoL is licensed under the LGPL-3.0-or-later.
