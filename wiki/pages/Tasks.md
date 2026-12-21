# Tasks

A quest completes when all its required tasks are done (tasks can be marked **Optional**; if every task is optional, any one is enough). Tasks only progress while the quest is unlocked, unless the quest uses [[flexible progression|Book Settings#progression]].

Every task has an optional **Name** shown instead of the automatic one, and an **Optional** switch.

| Task | Editor fields | Done when | FTB type |
|---|---|---|---|
| **Item** | Item (or **Use held item**), Or item tag, Count, Hand in, Exact item, Only crafted | the team has the items (see below) | `item` |
| **Kill** | Mob, Count | team members kill that many | `kill` |
| **Location** | Dimension, X / Y / Z, Radius (**Use my position**, **Whole dimension**) | someone is within the radius (or in the dimension) | `dimension`, `succsquests:location` |
| **Advancement** | Advancement, Criterion | someone has it (or just that criterion) | `advancement` |
| **Checkmark** | | someone clicks **Done** | `checkmark` |
| **XP** | Levels | someone reaches that XP level | `xp` |
| **Fluid** | Fluid, Amount (mB) | that much is in buckets or tanks in an inventory (1000 = a bucket) | `fluid` |
| **Statistic** | Statistic, Value | a vanilla statistic reaches the value (jumps, distance in cm, time in ticks...) | `stat` |
| **Structure** | Structure (id or `#tag`) | someone is inside one | `structure` |
| **Biome** | Biome (id or `#tag`) | someone is in it | `biome` |
| **Look at** | Look at a (Block / Block tag / Mob / Mob tag), What, Seconds | someone looks at it for that long | `observation` |
| **Game stage** | Stage, Team stage | the player (or, with Team stage, anyone in the team) has the stage. See [[Game Stages]] | `gamestage` |
| **Energy (FE)** | Energy (FE), Max per tick | that much FE is put into a [[Task Screen|Quest Blocks#task-screen]] set to this task | `forge_energy` |
| **Stress (Create)** | Stress (SU), Radius | a Create network with that much stress capacity is near the player | `succsquests:create_stress` |
| **Speed (Create)** | Speed (RPM), Radius | something spins that fast nearby | `succsquests:create_speed` |

The Create tasks only appear when Create is installed.

## Item task options

- **Or item tag:** any item in the tag counts, e.g. `minecraft:logs`.
- **Hand in:** the items are taken with a **Submit** button instead of just being held.
- **Exact item:** the item must have the same components (enchantments, name...) as the held item you picked. Imported FTB books can also use "fuzzy" matching (at least those components); that's kept when you edit.
- **Only crafted:** counts items as they're **crafted**, not what's in the inventory.

Inventory checks look at every online team member every second (the interval is **Check every** in [[Book Settings]]).

## Task Screens

A [[Task Screen|Quest Blocks#task-screen]] shows a task's progress in the world and takes what it needs from hoppers, pipes and cables: items for item tasks, fluid for fluid tasks and FE for energy tasks. Energy tasks can only be done that way.

## Tasks from other mods and scripts

FTB task types Succs Quests doesn't know (KubeJS `custom` tasks, FTB filters it can't read...) are kept in the files and show as **Done**-button tasks. A KubeJS script can also progress any task, see [[KubeJS and API]].
