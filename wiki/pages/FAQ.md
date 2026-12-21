# FAQ

**Do I need Succs Claims?**
Yes, it provides the teams that share quest progress. Players without a team are in their own personal team, so solo play works.

**Does every player need the mod?**
Yes, on the client too (the book is a client screen).

**Can I use my FTB Quests book?**
Yes. Copy `config/ftbquests/quests` into `config/succsquests`. See [[Importing from FTB Quests]].

**Can I go back to FTB Quests?**
Yes, the files are in FTB's format. Only Succs Quests' own task types and uploaded pictures won't work there ([[Quest Files]]).

**Why doesn't my task progress?**
The quest has to be unlocked (all quests before it done), unless it uses flexible [[progression|Book Settings#progression]]. Locked quests are gray.

**How do I run a command when a quest is completed?**
Add a **Command** reward and set **Claim** to **Automatically** ([[Rewards]]).

**How do I make a hidden quest?**
**Options...** > **Hidden** (until unlocked) or **Invisible** (until completed). See [[Quest Options]].

**My uploaded pictures don't show for other players.**
They're in `config/succsquests/images/`: include that folder when you ship the pack or copy the quests to a server.

**Dragging a picture says it's not a PNG / does nothing.**
Make sure edit mode is on and you're an op. PNG, JPEG, GIF and BMP work; WebP doesn't.

**How do I make players pass a gate only after a quest?**
Use a Quest Barrier, or a Stage Barrier with a stage reward. See [[Quest Blocks]].

**Is the mod in other languages?**
Not yet: the book and editor are in English. If you'd like it in your language, open an issue on GitHub and ask.

**Where's progress saved?**
With the world, in `data/succsquests.dat`. Quest files don't contain progress.
