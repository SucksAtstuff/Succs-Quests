# Rewards

| Reward | Editor fields | Gives | FTB type |
|---|---|---|---|
| **Item** | Item (or **Use held item**, which keeps enchantments and names), Count | the items (any count, given in full stacks) | `item` |
| **XP** | Amount, Levels | XP levels, or XP points with Levels off | `xp_levels`, `xp` |
| **Command** | Command, Name, Icon | runs a command as the server (`@p` is the player, FTB's `{p}` works too) | `command` |
| **From a table** | Gives, Table, Name | rewards from a [[reward table|Reward Tables and Loot Crates]] | `choice`, `random`, `loot`, `all_table` |
| **Popup message** | Title, Text, Icon | a popup in the corner | `toast` |
| **Game stage** | Stage, Remove it, Name | adds (or removes) a [[game stage|Game Stages]] | `gamestage` |

## From a table

| Gives | |
|---|---|
| Player chooses one | the player picks one entry before claiming |
| One at random | one entry, by weight |
| Loot | the table's loot size in random picks |
| Everything | every entry |

## How rewards are claimed

Every reward has a **Claim** setting:

| Claim | |
|---|---|
| Book default | whatever the book's **Rewards** setting says ([[Book Settings]]) |
| By button | the player clicks **Claim rewards** |
| Automatically | given when the quest completes (to online members; others get it when they log in) |
| Automatically, hidden | like automatically, and not shown in the book |

Use **Automatically** with a command reward to run commands when a quest is completed.

**Once per team:** given once for the whole team (to whoever claims first) instead of once per player.

**Skip claim all:** **Claim all** leaves the quest alone, so it has to be claimed by hand. Good for rewards players should notice, or ones that play a sound or show a popup. In FTB files this is `exclude_from_claim_all`.

## Repeatable quests

A [[repeatable|Quest Options]] quest starts over once its rewards are claimed, so its rewards can be earned again.

## Rewards from other mods and scripts

FTB's `custom` rewards fire an event for KubeJS scripts ([[KubeJS and API]]). Other unknown FTB reward types are kept in the files and give nothing.
