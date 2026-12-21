# Summary

FTB Quests-style quest books with an in-game editor, team progress via Succs Claims, and full compatibility with FTB Quests files. Import your book as-is.

# Description

Quest books for NeoForge 1.21.1, in the spirit of FTB Quests: chapters of quests laid out on a map, tasks and rewards, progress shared with your team, and a full **in-game editor**.

Books are saved in **FTB Quests' own file format**, so you can copy an existing FTB Quests book into Succs Quests and it works. The whole FTB Skies 2 book (41 chapters, 2,000+ quests) loads and saves back byte for byte.

## For players

- **The quest book:** press **U** or use the Quest Book item (you get one the first time you join). Chapters in a sidebar, quests on a map you can pan and zoom, and a details panel with the description, tasks and rewards.
- **Team progress:** your team (from Succs Claims) shares quest progress, and each member claims their own rewards. Solo players are a team of one.
- **Pin quests** to keep them on screen while you play, or turn on auto-pin for everything you can work on.
- **Claim all** collects every reward that's waiting.
- **Recipes from the book:** click an item to see its recipe in EMI or JEI.

## For pack makers

- **In-game editor for ops:** create and move quests, link dependencies with Shift+click, and edit tasks, rewards, chapters, chapter groups and book settings without touching a file.
- **Tasks:** items (with tags, exact components, hand-in or crafted-only), kills, locations, dimensions, advancements, checkmarks, XP, fluids, statistics, structures, biomes, looking at a block or mob, game stages, energy (FE), and Create stress and speed.
- **Rewards:** items, XP, commands, popups, game stages, and reward tables (the player picks one, one at random, loot rolls, or everything).
- **Loot crates:** turn a reward table into a crate item that mobs can drop.
- **Quest options:** optional and repeatable quests, dependency rules, hidden and secret quests, linear or flexible progression, automatic rewards, team rewards and more.
- **The map:** node shapes and sizes, pictures (drag a PNG onto the map to upload it), quests shown in several chapters, and a description editor with colours, links, images and page breaks.
- **Quest blocks:**
  - **Task Screen:** shows a task's progress, and takes items, fluids and energy from hoppers, pipes and cables.
  - **Quest Detector:** a redstone signal completes a quest for players nearby.
  - **Quest and Stage Barriers:** walls you can only walk through after finishing a quest or getting a stage.
- **Emergency items**, a lockable book, and the other FTB book settings.
- **KubeJS and scripts:** game stages (KubeJS stages, or player tags without KubeJS), events when quests and tasks complete, custom rewards, and an API to change progress from scripts.

## Coming from FTB Quests

Copy `config/ftbquests/quests` to `config/succsquests`, or run `/quests import_ftb`. Settings and task types Succs Quests doesn't know are kept in the files, so nothing is lost, and the book still works in FTB Quests afterwards.

## Requirements

- Minecraft 1.21.1, NeoForge 21.1.228 or newer
- **[Succs Claims](https://github.com/SucksAtstuff/Succs-Claims) 1.1.0 or newer** (required, for teams)
- Needed on both the server and the client
- Optional: EMI or JEI, Create, KubeJS

## Documentation

The full guide is at **[sucksatstuff.github.io/Succs-Quests](https://sucksatstuff.github.io/Succs-Quests/)**: every task, reward and option, the file format, commands and KubeJS examples.

Found a bug or want something added? [Open an issue](https://github.com/SucksAtstuff/Succs-Quests/issues).
