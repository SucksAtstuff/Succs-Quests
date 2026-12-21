# Editing Quests

Ops (permission level 2) get an **Edit mode** button in the book's top bar. Everyone else, and ops with it off, sees the normal book. Edit mode also shows hidden and invisible quests.

Every change is checked by the server, saved straight to the quest files and shown to everyone online. You can't create dependency loops.

## On the map

| Do | How |
|---|---|
| new quest | right-click empty map: **New quest here** (or **New quest here, after "..."** to link it to the selected quest) |
| move a quest | drag it (snaps to the grid, see Grid snap in [[Book Settings]]; hold **Ctrl** to place freely) |
| link quests | select a quest, then **Shift+click** another: the clicked quest now needs the selected one. Shift+click again to remove the link |
| delete | select it and press **Delete** (asks first), or right-click: **Delete** |
| quest menu | right-click a quest: Edit, Pin, Duplicate, Remove all links before it, Move to another chapter, Also show in another chapter, Delete |
| add a picture | drag a PNG onto the map, or right-click: **Add a picture here...** (see [[Chapters and the Map]]) |

## The quest editor

Right-click a quest and choose **Edit...** (or **Edit** in its details panel).

- **Title**, **Subtitle** (a short line under the title) and **Description**. All of them support [[colours and formatting|Text Formatting]]; **Formatting...** above the description opens a bigger editor with buttons and a preview.
- **Icon**: from your held item, or automatic (the first task's item).
- **Shape**: click to go through circle, square, rounded square, diamond, pentagon, hexagon, octagon, heart, gear and none. **Size** makes it bigger.
- **Options...**: hidden, invisible, repeatable, optional, dependency rules and more. See [[Quest Options]].
- **Tasks** and **Rewards**: add, edit, reorder, remove. See [[Tasks]] and [[Rewards]].

The editor suggests ids as you type (Tab takes the first one) and has shortcuts like **Use held item** and **Use my position**. Every task and reward can have a **Name** that's shown instead of the automatic one (useful for long ids like "Visit minecraft:the_nether").

Changes are only sent when you click **Save**.

## Chapters

- **+ New chapter** at the bottom of the chapter list.
- Right-click a chapter: **Rename / icon**, **Move up**, **Move down**, **Delete chapter**.
- The chapter editor also sets its **Group** (a heading in the chapter list) and **Progression**.

## Top bar (edit mode)

- **Settings**: the whole book's settings. See [[Book Settings]].
- **Tables**: reward tables and loot crates. See [[Reward Tables and Loot Crates]].

## Editing files by hand

You can also edit `config/succsquests/` directly and run `/quests reload`. See [[Quest Files]].
