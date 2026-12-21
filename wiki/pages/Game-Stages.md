# Game Stages

A game stage is a named tag on a player, like `after_iron`. On its own it does nothing; other mods or scripts check for it to unlock items, recipes, dimensions...

- **Game stage task:** completes when the player has the stage (with **Team stage**, anyone in the team).
- **Game stage reward:** gives the stage (or takes it away with **Remove it**).

## Where stages come from

| Installed | Stages are |
|---|---|
| KubeJS | KubeJS stages (`player.stages` in scripts, `/kubejs stages`) |
| no KubeJS | vanilla player tags (`/tag @p add after_iron`, `@a[tag=after_iron]`) |

KubeJS stores its stages as player tags too, so both work together.

## Examples

Give a stage with a command (no mods needed):

```
/tag @p add nether_unlocked
```

Check it in a KubeJS script:

```js
PlayerEvents.tick(event => {
  if (event.player.stages.has('nether_unlocked')) { ... }
})
```

FTB books' `gamestage` tasks and rewards (`stage`, `team_stage`, `remove`) work as they are.
