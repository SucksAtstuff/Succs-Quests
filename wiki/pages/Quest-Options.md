# Quest Options

Click **Options...** in the quest editor. FTB Quests' field names are in brackets, for people editing files.

## Dependencies

| Option | |
|---|---|
| **Needs** (`dependency_requirement`) | All completed (default), Any one completed, All started, Any one started: how much of the quests before it must be done |
| **Or at least** (`min_required_dependencies`) | if set, at least this many of them must be completed |
| **Progression** (`progression_mode`) | Chapter's setting, Linear or Flexible, see [[Book Settings|Book Settings#progression]] |

A quest can also depend on a single **task** of another quest (FTB-style); that works when imported.

## Visibility

| Option | |
|---|---|
| **Hidden** (`hide_until_deps_complete`) | hidden until it's unlocked |
| **Invisible** (`invisible`) | hidden until it's completed |
| **Hidden (deps)** (`hide_until_deps_visible`) | hidden until all the quests before it can be seen |
| **Secret details** (`hide_details_until_startable`) | tasks and description hidden until it's unlocked |
| **Secret text** (`hide_text_until_complete`) | description hidden until it's complete |
| **No lines in** (`hide_dependency_lines`) | no lines to the quests before it |
| **No lines out** (`hide_dependent_lines`) | no lines to the quests after it |

Completed quests are always visible. Edit mode shows everything.

## Other

| Option | |
|---|---|
| **Optional** (`optional`) | not counted for finishing the chapter |
| **Repeatable** (`can_repeat`) | starts over after its rewards are claimed |
| **No popup** (`disable_toast`) | no "Quest complete!" popup |
| **No lock icon** (`hide_lock_icon`) | no padlock while it's locked |
| **Icon size** (`icon_scale`) | 1 = normal, 1.5 = bigger |

Per task: **Optional** (`optional_task`). Per reward: **Claim** (`auto`) and **Once per team** (`team_reward`), see [[Rewards]].
