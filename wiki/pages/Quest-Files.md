# Quest Files

Quests live in `config/succsquests/`, in **exactly FTB Quests' file format**:

```
data.snbt              book settings (see Book Settings)
chapter_groups.snbt    chapter groups
chapters/<name>.snbt   a chapter: its quests, pictures and quest links
reward_tables/*.snbt   reward tables and loot crates
lang/en_us.snbt        titles, subtitles, descriptions, task and reward names
images/*.png           pictures uploaded in game (Succs Quests only)
```

You can copy these files between `config/ftbquests/quests` and `config/succsquests` in either direction.

## Nothing is lost

When Succs Quests saves, fields and types it doesn't use are written back exactly as they were, and only what you changed is rewritten. FTB Skies 2's whole book (41 chapters, 2197 quests, 73 reward tables) comes out byte for byte identical after loading and saving.

## A quest by hand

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

Its text goes in `lang/en_us.snbt`: `quest.<id>.title`, `quest.<id>.quest_subtitle`, `quest.<id>.quest_desc`.

- Ids are 16 hex digits. Progress is stored by id, so **don't change ids** of quests players have done.
- Run `/quests reload` after editing files.
- The easiest way to write quests is the [[in-game editor|Editing Quests]].

## Succs Quests' own types

These FTB Quests doesn't know (FTB keeps them but can't use them):

| Type | Fields |
|---|---|
| `succsquests:location` | `dimension`, `x`, `y`, `z`, `radius` |
| `succsquests:create_stress` | `su`, `radius` |
| `succsquests:create_speed` | `rpm`, `radius` |

Uploaded pictures (`succsquests:uploaded/...`) only show in Succs Quests.

## Progress

Team progress is saved with the world in `<world>/data/succsquests.dat`, not in the quest folder.

## Old JSON books

Books from early Succs Quests versions (`book.json`) are converted automatically on start; the JSON files are moved to `old_json/`.
