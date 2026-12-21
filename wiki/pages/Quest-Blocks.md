# Quest Blocks

Four blocks tie quests to the world. They're in the **Functional Blocks** creative tab. Only the Task Screen has a crafting recipe; the others are for pack makers and ops.

| Block | What it does | Who sets it up |
|---|---|---|
| **Task Screen** | Shows one task's progress for a team, and takes items, fluids and energy for it | the team that placed it, or ops |
| **Quest Detector** | Redstone completes a quest (or one task) for players nearby | ops |
| **Quest Barrier** | A see-through wall your team can walk through once a quest is done | ops in creative |
| **Stage Barrier** | The same, but it opens for players with a [[game stage|Game Stages]] | ops in creative |

To set one up, **right-click it with an empty hand**. In the settings, type part of a quest's name and pick it from the list. The list shows names like `Iron Age > Get 16x Iron Ingot [1A2B3C4D5E6F7A8B]`, and the id in brackets is what gets saved.

## Task Screen

Crafted from 7 iron ingots, a glass pane and redstone:

```
I I I
I G I
I R I
```

Place it, right-click it with an empty hand and pick a task. The front then shows the task's icon, its name and a progress bar. Progress goes to the team of the player who placed the screen, even when someone else puts things in.

What it takes:

- **Item tasks:** the task's items, from hoppers, pipes, or by right-clicking with them. Items put in are used up, even for tasks that would normally just need you to hold the items. "Only crafted" item tasks don't take items.
- **Fluid tasks:** the task's fluid, from pipes or by right-clicking with a bucket or tank.
- **Energy tasks:** FE from any energy cable. This is the only way to do an energy task. If the task has a **Max per tick**, the screen takes at most that much each tick.

The screen only takes as much as the task still needs, and nothing while the quest is locked. It then shows **Locked**, and **Complete!** once the task is done.

Other teams can't change which task a screen shows: right-clicking someone else's screen tells you whose it is.

## Quest Detector

When the detector gets a redstone signal (a button, pressure plate, tripwire...), it completes its quest for every player within its **Radius** (8 blocks by default, up to 64). It can also be set to a single task instead of a whole quest.

It works as if the players had done the tasks themselves, so a quest that's still locked for a team isn't affected. Use it for things like "press the button at the end of the parkour".

## Quest and Stage Barriers

Barriers are see-through, glowing walls that are solid for everyone until they've earned the right to pass:

- **Quest Barrier:** open for players whose team has completed the quest.
- **Stage Barrier:** open for players who have the stage (a KubeJS stage, or a `/tag` player tag without KubeJS).

Mobs and other entities can never pass. Right-clicking a barrier tells players what they need ("Complete *The Nether* to pass"). Barriers can't be broken in survival.

To set one up, be an op in **creative mode** and right-click it with an empty hand. Each block has its own setting, so set every block of a wall.

## In FTB Quests files

The blocks aren't part of the quest files: their settings are saved with the world, so books stay FTB-compatible. Energy tasks are FTB's `forge_energy` tasks (`value` and `max_input`), so FTB books with energy tasks work with Task Screens here.
