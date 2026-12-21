# KubeJS and API

Succs Quests posts events on the NeoForge event bus and has a small Java API. KubeJS scripts use both without any add-on; so can other mods.

## Events

In `kubejs/server_scripts/`:

```js
NativeEvents.onEvent('net.succ.succsquests.api.SuccsQuestsEvent$QuestCompleted', event => {
  if (event.questId == '0F2A5C1B7D3E9A40') {
    event.players.forEach(p => p.tell('The nether is open!'))
  }
})
```

| Event | Fields |
|---|---|
| `SuccsQuestsEvent$QuestCompleted` | `quest`, `questId`, `team`, `players` (online members), `server` |
| `SuccsQuestsEvent$QuestStarted` | the same; fired on a team's first progress on a quest |
| `SuccsQuestsEvent$TaskCompleted` | `quest`, `task`, `taskId`, `team`, `players`, `server` |
| `SuccsQuestsEvent$CustomReward` | `player`, `quest`, `reward`, `rewardId`, `team`; fired for FTB `custom` rewards |

### Custom rewards

Give a quest a `custom` reward (in the files: `type: "custom"`), then decide in a script what it does:

```js
NativeEvents.onEvent('net.succ.succsquests.api.SuccsQuestsEvent$CustomReward', event => {
  if (event.rewardId == '1B4D85928A33FFE4') event.player.give('minecraft:diamond')
})
```

## API

```js
const Quests = Java.loadClass('net.succ.succsquests.api.SuccsQuestsApi')

// Progress a "custom" task (or any task) from anything a script can see
BlockEvents.broken('minecraft:diamond_ore', event => Quests.addTaskProgress(event.player, '5E1A2B3C4D5E6F70', 1))
```

| Method | |
|---|---|
| `isComplete(player, questId)` | |
| `isStarted(player, questId)` | |
| `getTaskProgress(player, taskId)` | |
| `setTaskProgress(player, taskId, value)` | progress only goes up; the quest completes when its tasks are done |
| `addTaskProgress(player, taskId, amount)` | |
| `completeQuest(player, questId)` | completes every task |
| `resetQuest(player, questId)` | |
| `hasStage(player, stage)`, `addStage`, `removeStage` | see [[Game Stages]] |
| `quests()` | every quest, in book order |

All of these work on the player's team. Ids are the 16 hex digit ids from the quest files (`/quests complete` also suggests them as you type).

## Java

The same classes for other mods: `net.succ.succsquests.api.SuccsQuestsApi` and the events in `net.succ.succsquests.api.SuccsQuestsEvent` (subscribe to the specific event classes). Mod id: `succsquests`.
