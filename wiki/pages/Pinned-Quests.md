# Pinned Quests

Pinned quests show on your screen while you play, with the tasks you still have to do and your progress (like `3/8`).

## Pinning

- Click **Pin** at the top of a quest's details (click again to unpin).
- Or in edit mode, right-click the quest and choose **Pin**.

Pins are saved per player on the server, so they follow you between computers.

When a pinned quest is done and claimed it disappears from the tracker. If it has rewards waiting it shows **Rewards waiting!**.

## Auto-pin

**Auto-pin** in the book's top bar shows every quest you can work on right now, not just the pinned ones.

## Showing and hiding

Bind **Pinned quest tracker: show/hide** in Controls (Succs Quests). Each press cycles:
1. quests and tasks
2. quests only (with "2/5 tasks")
3. hidden

The tracker also hides while a screen (other than chat) is open, with F1, and on the debug screen.

## Position and size

In `config/succsquests-client.toml`:

| Key | Default | |
|---|---|---|
| `trackerPosition` | MIDDLE_RIGHT | TOP_LEFT, TOP_RIGHT, MIDDLE_LEFT, MIDDLE_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT |
| `trackerVisibility` | QUESTS_AND_TASKS | QUESTS_AND_TASKS, QUESTS_ONLY, HIDDEN |
| `trackerScale` | 1.0 | 0.5 to 2.0 |
| `trackerMaxQuests` | 6 | how many quests are listed ("+N more" for the rest) |
