# Reward Tables and Loot Crates

## Reward tables

A reward table is a list of rewards with **weights**. "From a table" rewards pick from it ([[Rewards]]).

Edit mode, top bar: **Tables**. There you can make, edit and delete tables. A table has:
- **Title** and **icon** (**Held = icon**)
- **Loot size:** how many picks a "Loot" reward makes
- **Entries:** **+ Held item**, or **+ Other reward...** for any reward type (XP, commands, even other tables). Each entry has a **weight**; the % next to it is its chance for random and loot picks. Weight 0 is never picked at random.

Hover a table reward in the book to see what it can give.

Tables are saved in `reward_tables/` (FTB format).

## Loot crates

Any table can also be a **loot crate**: an item (it looks like a shulker box) that gives the table's loot when opened.

In the table editor click **Loot crate...**:

| Field | |
|---|---|
| Loot crate | on / off |
| **Crate item: Give me one** | gives you a crate to test (save the table first so it has loot) |
| Item name | the crate's name |
| Crate id | stored on the item; changing it breaks crates players already have |
| Colour | the shulker box shows as the dye colour closest to this |
| Glint | enchantment shimmer |
| Passive mobs, Monsters, Bosses | drop weights from mobs killed by players (0 = never) |

**Opening:** right-click a crate: you get **loot size** picks from its table. Sneak + right-click opens the whole stack.

**Giving crates:** put a crate in an item reward (hold one and use **Use held item**), or `/give @p succsquests:loot_crate[succsquests:loot_crate="my_crate"]`.

### Mob drops

Mobs only drop crates when **Mobs drop crates** is on in [[Book Settings]]. When a player kills a mob, each crate's weight for that kind of mob (passive, monster, boss) is weighed against the **No crate** weight for it.

Example: monsters weight 1 on one crate and "No crate: monsters" 99 gives about a 1% chance per kill.

Bosses are mobs in the `c:bosses` tag (the Ender Dragon, the Wither, modded bosses that use it); monsters are hostile mobs; everything else is passive.

### FTB packs

Crates are saved as FTB's `loot_crate` on the table and `ftbquests:lootcrate` items in rewards, so FTB packs' crates work as they are.
