# Lit platforms

[← Home](Home.md)

<img src="../images/platforms_en.png" alt="True and false platforms">

A level with platforms is played from memory: the **true** ones glow for a few seconds and go dark, and the **false** ones look identical but hold no one.

## Marking them
In setup mode, inside a level's zone:
- **Stick**: right click any block of a platform to register it as true. They are numbered in the order you pick them.
- **Feather**: right click registers it as false.
- The same click with the same tool on a registered platform removes it. The true ones after it move up a number.

One click detects the whole platform: every solid block joined at the same height. Platforms must be separated by water or air. If one goes on past `max-radius` blocks (it touches a wall or a floor), it is refused. Each registered platform shows colored dots while you are in setup: green for true, red for false.

## False platforms
When the arena is saved, their blocks are changed to water (if they sit at water level) or air, and a visual copy keeps their exact look. Whoever steps on one falls in the water and makes noise. Editing the arena again restores the original blocks, and saving processes them again.

## During the match
- The true ones glow together for `glow-seconds` and go dark for `glow-off-seconds`, in a loop. Only the players on that level see it, all at the same time.
- Players on that level get darkness and intermittent slowness instead of the hazards from the list. Fog, the vignette and the clouds stay.

## Options (`game.yml` → `platforms`)
| Option | What it controls |
|---|---|
| `max-radius`, `max-blocks` | Maximum platform size when marking it |
| `glow-mode` | `together` (all at once) or `sequence` (one after another, in order) |
| `glow-seconds`, `glow-off-seconds` | Time lit and dark (together mode) |
| `light-step-seconds`, `all-dark-seconds` | Pace of sequence mode |
| `glow`, `glow-color` | Glowing outline and its color |
| `lights`, `light-level` | Light blocks over the true ones |
| `effect` | `darkness` or `blindness` |
| `slowness-level`, `slowness-seconds`, `slowness-off-seconds` | Intermittent slowness |
