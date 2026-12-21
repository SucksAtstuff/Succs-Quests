# Importing from FTB Quests

## Copy the files

Succs Quests uses FTB Quests' format, so the simplest way is to copy the contents of `config/ftbquests/quests` into `config/succsquests` and start the game (or run `/quests reload`).

## Merge with `/quests import_ftb`

```
/quests import_ftb [folder]
```

Adds an FTB book's chapters to the current book (default folder `config/ftbquests/quests`), replacing chapters with the same file name. Run it in the modpack itself so its items are found.

It lists what Succs Quests can't fully use. That's still kept in the files.

## What carries over

Everything in [[Tasks]], [[Rewards]], [[Quest Options]], [[Book Settings]], chapter groups, pictures, quest links, reward tables and loot crates.

Kept in the files but not working here:
- KubeJS `custom` tasks show a **Done** button (a script can progress them, see [[KubeJS and API]])
- FTB item filters Succs Quests can't read (tag filters and single items work)
- reward and task types from other add-ons
- items from mods that aren't installed

Progress from FTB Quests isn't imported (it's stored differently).
