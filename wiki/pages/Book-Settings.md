# Book Settings

Edit mode, top bar: **Settings**. These are saved in `data.snbt` with FTB Quests' names (in brackets); only settings you change are rewritten.

| Setting | | FTB |
|---|---|---|
| **Title** | the book's title | `title` |
| **Progression** | Linear or Flexible, see below | `progression_mode` |
| **Rewards** | how rewards set to "Book default" are claimed: by button, given automatically, automatic without popup, automatic and not listed | `default_autoclaim_rewards` |
| **Quest shape** | the shape new quests start with | `default_quest_shape` |
| **Emergency items** | **Use my hotbar** / **Clear**: items players can take from the book when stuck | `emergency_items` |
| **Cooldown (seconds)** | time between taking emergency items | `emergency_items_cooldown` |
| **Lock the book** | only ops can open it | `disable_gui` |
| **Lock message** | shown when it's locked (`&` colours work) | `lock_message` |
| **Pause game** | the book pauses singleplayer | `pause_game` |
| **Lock icons** | padlocks on locked quests | `show_lock_icons` |
| **Drop on death** | No: the Quest Book stays with the player when they die | `drop_book_on_death` |
| **Check every (ticks)** | how often inventories, positions... are checked (20 = once a second) | `detection_delay` |
| **Grid snap** | moving quests snaps to this many grid squares (0.5 = half squares) | `grid_scale` |
| **Mobs drop crates** | loot crates drop from mobs, see [[Reward Tables and Loot Crates]] | `drop_loot_crates` |
| **No crate: passive / monsters / bosses** | weight of dropping nothing | `loot_crate_no_drop` |

The form scrolls; **▼ scroll for more** shows when there's more below.

## Progression

- **Linear:** a quest's tasks only count once the quests it needs are done.
- **Flexible:** tasks can be done any time, even while the quest is locked. The quest completes as soon as the quests it needs are done.

Set it for the whole book here, per chapter (chapter editor) and per quest ([[Quest Options]]). The quest's own setting wins, then its chapter's, then the book's.
