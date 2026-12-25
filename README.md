# Succs Quests

Quest books for NeoForge 1.21.1, in the spirit of FTB Quests. Progress is shared per team, using the teams from [Succs Claims](https://github.com/SucksAtstuff/Succs-Claims) (required).

## Playing

Click the quest book button in the top-left corner of the inventory screen, or right-click the **Quest Book** item, to open the quest book (a key can be bound in Controls; none by default). Every player gets a Quest Book on their first join (`giveBookOnFirstJoin` in `succsquests-server.toml`); lost ones can be crafted from paper and any planks. Chapters are on the left; drag the map to move around and scroll to zoom. Click a quest to see its tasks and rewards.

- Gray quests are locked until the quests before them are done. Blue ones are in progress, gold ones have rewards waiting, green ones are done.
- Some tasks need a button: **Done** for checkmarks, **Submit** to hand in items.
- Everyone in a team shares task progress, but each player claims their own rewards.
- With **EMI** or **JEI** installed, click an item task or reward to see its recipes; right-click for its uses.
- **Pin** a quest (button at the top of its details, or right-click it in edit mode) to show it on screen while you play, with its tasks left to do. **Auto-pin** in the top bar shows every quest you can work on. Bind **Pinned quest tracker** in Controls to cycle quests and tasks / quests only / hidden; position, size and count are in `succsquests-client.toml`.
- **Emergency items** (if the book has them) gives a set of items, once per cooldown.
- **Claim all** in the top bar claims every quest with rewards waiting. For "choose a reward" rewards you pick one first; hover a table reward to see what it can give.

## Editing in game

Ops get an **Edit mode** toggle in the quest book's top bar. Everyone else (and ops with it off) sees the normal book. Every change is saved straight to the quest files and shown to everyone.

- **Right-click** the map: new quest here (or a new quest that needs the selected one). Right-click a quest: edit, duplicate, move to another chapter, remove its links, delete. Right-click a chapter: rename/icon, move up/down, delete.
- **Drag** a quest to move it (snaps to half a grid square; hold Ctrl to place freely).
- **Link quests:** select a quest, then **Shift+click** another one: the clicked quest now needs the selected one. Shift+click again to remove the link.
- **Delete** key deletes the selected quest (after asking).
- **+ New chapter** at the bottom of the chapter list.
- The quest editor has the title, description, icon (from your held item), shape, size and "hidden until unlocked", plus the tasks and rewards. Task and reward editors suggest ids as you type (Tab takes the first one) and have shortcuts like **Use held item** and **Use my position**.

- **Pictures on the map:** drag a `.png` from your file manager onto the map (edit mode) to upload it and place it there; its `{image:...}` code for descriptions is copied to the clipboard too. Or right-click the map: **Add a picture here...** (any texture, e.g. from a resource pack, or an uploaded one). Drag pictures to move them; right-click one for bigger/smaller, rotate, in front/behind, edit (size, opacity, tint, click link, editors only), delete. Uploads are ops-only, PNG, up to 4 MB and 2048x2048, stored in `config/succsquests/images/` (ship that folder with the pack) and sent to players when needed.
- **Quest links:** right-click a quest, **Also show in <chapter>**, to show it in another chapter too (drag to move, right-click to open or remove).
- **Chapter groups:** set a **Group** in the chapter editor; groups are collapsible headings in the chapter list.
- **Reward tables:** the **Tables** button (edit mode) lists them; a table has a title, icon, loot size and weighted entries (the held item, or any other reward). A reward "From a table" gives: the player's choice of one, one at random, loot (loot-size random picks), or everything.

- **Settings** (edit mode, top bar): the book's title and FTB's `data.snbt` settings: progression mode, how "default" rewards are claimed, default quest shape, emergency items (from your hotbar) and cooldown, lock the book (with a lock message), pause the game, lock icons, drop the book on death, how often tasks are checked, grid snap.
- **Progression** can also be set per chapter (chapter editor) and per quest (Options). *Linear*: a quest's tasks only count once the quests it needs are done. *Flexible*: tasks can be done any time, and the quest completes as soon as the quests it needs are done.
- **Formatting...** above the description opens a bigger editor: select text and click bold, italic, underline, strikethrough or a colour; hex colours; insert quest links, web links, pictures and page breaks; with a live preview. It writes FTB's `&` codes and JSON lines.

The server refuses edits from non-ops and dependency loops.

**Quest options** (Options... in the quest editor; FTB's field names in brackets):
- **Optional** (`optional`): not counted for the chapter. **Repeatable** (`can_repeat`): starts over after its rewards are claimed.
- **Needs** (`dependency_requirement`): all / any one of the quests before it, completed or just started. **Or at least N** (`min_required_dependencies`).
- **Shape** (click through circle, square, rounded square, diamond, pentagon, hexagon, octagon, heart, gear, none), **Icon size** (`icon_scale`), **No lock icon** (`hide_lock_icon`).
- **Hidden** (`hide_until_deps_complete`), **Invisible** until completed (`invisible`), **Hidden until the quests before it can be seen** (`hide_until_deps_visible`), **Secret details** (`hide_details_until_startable`), **Secret text** (`hide_text_until_complete`), no lines in/out (`hide_dependency_lines`, `hide_dependent_lines`), **No popup** (`disable_toast`).
- Per task: **Optional** (`optional_task`). Per reward: **Claim** by button or **automatically** when the quest completes (`auto`: e.g. a command reward that runs on completion; "hidden" also leaves it out of the list), **Once per team** (`team_reward`) and **Skip claim all** (`exclude_from_claim_all`: Claim all leaves the quest to be claimed by hand). The book's defaults come from `default_autoclaim_rewards` and `default_reward_team` in data.snbt.

## Files: same format as FTB Quests

Quests live in `config/succsquests/`, in **exactly FTB Quests' file format**, so you can copy files between `config/ftbquests/quests` and `config/succsquests` in either direction:

```
data.snbt              book settings
chapter_groups.snbt    chapter groups
chapters/<name>.snbt   a chapter, its quests, pictures and quest links
reward_tables/*.snbt   reward tables
lang/en_us.snbt        titles, subtitles, descriptions, task and reward names
images/*.png           pictures uploaded in game (Succs Quests only)
```

Nothing is lost when Succs Quests saves: fields and types it doesn't use are written back exactly as they were. FTB Skies 2's whole book (41 chapters, 73 reward tables) comes out byte-for-byte identical after loading and saving. FTB task types Succs Quests can't check become "tick when done" tasks; FTB reward types it doesn't have give nothing here.

The other way round, Succs Quests' own task types are saved as `succsquests:create_stress`, `succsquests:create_speed` and `succsquests:location` (a location with coordinates); FTB Quests doesn't know those. Everything else works in both mods. Uploaded pictures are `succsquests:uploaded/<name>`, which FTB Quests can't show.

The easiest way to write quests is the in-game editor. By hand, a quest in a chapter file looks like FTB's:

```
{
	dependencies: ["0F2A5C1B7D3E9A40"]
	id: "1B4D85928A33FFE4"
	rewards: [{ id: "...", item: { count: 1, id: "minecraft:bucket" }, type: "item" }]
	tasks: [{ consume_items: true, count: 8L, id: "...", item: { count: 1, id: "minecraft:iron_ingot" }, type: "item" }]
	x: 4.0d
	y: 1.0d
}
```

with its text in `lang/en_us.snbt` (`quest.<id>.title`, `quest.<id>.quest_subtitle`, `quest.<id>.quest_desc`). Ids are 16 hex digits; progress is stored by id, so don't change them. Run `/quests reload` after editing files.

**Text** works like FTB Quests:
- `&` codes: `&a` green, `&e` yellow, `&l` bold, `&o` italic, `&n` underline, `&r` reset... and `&#FF8800` for any color. `\&` is a plain &.
- JSON text components, e.g. `["See ", {"text": "this quest", "color": "yellow", "underlined": true, "clickEvent": {"action": "change_page", "value": "<quest id>"}, "hoverEvent": {"action": "show_text", "contents": "Click to open"}}]`. Hover text shows, and clicks work: `change_page` opens that quest (in any chapter), `open_url` opens a link (after asking), `run_command` runs a command.
- In descriptions: `{image:ftb:textures/quests/my_picture.png width:100 height:60 align:center}` shows a picture (short paths like `minecraft:item/emerald` mean that item's texture); `{@pagebreak}` draws a divider.

**Succs Quests task types:** `item` (`item`, or an FTB filter `item_tag(...)`; `count`, `consume_items`), `kill` (`entity`, `value`), `dimension`, `advancement`, `checkmark`, `xp` (levels), `succsquests:location` (`dimension`, `x`/`y`/`z`, `radius`), `succsquests:create_stress` (`su`, `radius`), `succsquests:create_speed` (`rpm`, `radius`), plus FTB's `fluid` (in buckets/tanks in the inventory), `stat`, `structure` and `biome` (id or `#tag`), `observation` (look at a block/mob or tag for a while), `forge_energy` (`value`, `max_input`; done with a Task Screen). Item tasks support `match_components` (`strict`/`fuzzy`), advancement tasks a `criterion`. **Rewards:** `item` (plus `count` for more than a stack), `xp`, `xp_levels`, `command` (`@p` or FTB's `{p}` is the player), `toast` (a popup), and the table rewards `choice`, `random`, `loot`, `all` (`table_id`).

## Game stages, loot crates and KubeJS

**Game stages:** a *Game stage* task completes when the player has a stage (or, with *Team stage*, anyone in the team); a *Game stage* reward gives one (or removes it). With KubeJS installed these are KubeJS stages (`player.stages`, `/kubejs stages`); without it they're vanilla player tags (`/tag @p add after_iron`), which KubeJS also reads. Saved as FTB's `gamestage` type.

**Loot crates:** in a reward table (edit mode > Tables > Edit) click **Loot crate...** to make the table a crate item: name, colour, glint, and drop weights for passive mobs, monsters and bosses. Right-click a crate to open it (its table's loot size in picks); sneak to open the whole stack. For mobs to drop crates, turn on **Mobs drop crates** in Settings; the "No crate" weights there are the chance of nothing. Crates in quest rewards are saved as FTB's `ftbquests:lootcrate`, so FTB packs' crates work.

**Only from crafting:** item tasks with *Only crafted* count items as they're crafted instead of what's in the inventory (FTB's `only_from_crafting`).

**KubeJS** (or any mod): events are posted on the NeoForge event bus, and `SuccsQuestsApi` has helpers. In `kubejs/server_scripts/`:

```js
const Quests = Java.loadClass('net.succ.succsquests.api.SuccsQuestsApi')

// When a quest is completed
NativeEvents.onEvent('net.succ.succsquests.api.SuccsQuestsEvent$QuestCompleted', event => {
  if (event.questId == '0F2A5C1B7D3E9A40') event.players.forEach(p => p.tell('The nether is open!'))
})

// FTB "custom" rewards do whatever the script says
NativeEvents.onEvent('net.succ.succsquests.api.SuccsQuestsEvent$CustomReward', event => {
  if (event.rewardId == '1B4D85928A33FFE4') event.player.give('minecraft:diamond')
})

// Progress a quest's "custom" task from anything a script can see
BlockEvents.broken('minecraft:diamond_ore', event => Quests.addTaskProgress(event.player, '5E1A2B3C4D5E6F70', 1))
```

Events: `QuestCompleted`, `QuestStarted`, `TaskCompleted` (each with `players`, `team`, the quest/task), `CustomReward` (`player`, `reward`). API: `isComplete`, `isStarted`, `getTaskProgress`, `setTaskProgress`, `addTaskProgress`, `completeQuest`, `resetQuest`, `hasStage`, `addStage`, `removeStage`, `quests`.

## Quest blocks

In the Functional Blocks creative tab. Right-click one with an empty hand to set it up (type part of a quest's name and pick it).

- **Task Screen** (crafted: iron ingots around a glass pane, redstone below): shows one task's icon, name and progress bar for the team that placed it, and takes what the task needs from hoppers, pipes and cables: items (item tasks), fluid (fluid tasks, also by right-clicking with a bucket) and FE (**Energy** tasks, FTB's `forge_energy`, which only a screen can do; *Max per tick* limits the input). Only what's still needed, and nothing while the quest is locked.
- **Quest Detector** (ops): a redstone signal completes its quest (or one task) for players within its radius (8 by default), as if they did it (locked quests aren't affected).
- **Quest Barrier** / **Stage Barrier** (ops in creative set them up): see-through walls that are solid until your team has completed the quest / you have the stage. Mobs never pass; unbreakable in survival; right-click to see what's needed.

## Commands (op)

`/quests reload`, `/quests complete <quest> [players]`, `/quests reset <quest> [players]`, `/quests reset_all [players]`, `/quests import_ftb [folder]`

## Importing FTB Quests

You can simply copy FTB Quests' files into `config/succsquests` (same format). Or run `/quests import_ftb [folder]` (default `config/ftbquests/quests`) to **add** an FTB book's chapters to the current book, replacing chapters with the same file name. Run it in the modpack itself so its items are found. It lists what Succs Quests can't use fully (it's still kept in the files).

Older Succs Quests JSON books (`book.json`) are converted automatically on start; the JSON files are moved to `old_json/`.
