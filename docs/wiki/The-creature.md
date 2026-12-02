# The creature

[← Home](Home.md)

<img src="../images/creature_en.png" alt="The Pumpkin">

**The Pumpkin** is blind: it doesn't see you, it hears you. There is one per level in every match. It appears when the first player reaches that level and only the players of its match can see it.

## How it hunts
1. It **roams** its zone, always at the same height: it never leaves the water.
2. When it hears a noise in its zone, it **screeches and runs** to it.
3. Once there, it **searches** around for a few seconds.
4. If a player is **in the water** near the noise, it **grabs** them. A totem sends them back to the start of the level; without one they are out of the match.
5. Then it **roars**: nearby players are left in darkness for a moment.

It can't be hit and projectiles pass through it. A spectator clicking it watches the match from there.

## Fear
When the creature of your level is close, or right after it hears a noise you made:
- the edges of the screen turn red (with Fancy graphics or higher),
- a loud heartbeat plays, faster and faster,
- heavy breathing,
- and the screen shakes when it is on top of you.

Tune it in `game.yml` → `creature.fear`: `radius`, `heartbeat-layers`, `red-screen`, `breathing` and `shake`.

## Difficulty
Each match picks a difficulty (`game.yml` → `difficulties`):
| Option | What it controls |
|---|---|
| `speed-first`, `speed-last` | Speed multiplier on the first and the last level; the levels in between are spread out |
| `hearing` | Multiplies the distance it hears from |
| `kill-radius` | How close to the noise it catches |

You can add or remove difficulties.

## Options (`game.yml` → `creature`)
| Option | What it controls |
|---|---|
| `wander-speed`, `run-speed`, `acceleration` | Speeds |
| `terrain` | `water`: only moves through water; `ground`: any floor at its height |
| `hearing-range` | 0 = hears its whole zone |
| `attack-range` | Reach of its claw |
| `search-ticks` | Time spent searching after reaching the noise |
| `roar-darkness-radius` | Darkness radius of the roar |
| `screamer` | Full-screen jump scare image when it catches you |
