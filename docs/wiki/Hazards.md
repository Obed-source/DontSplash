# Hazards and ambience

[← Home](Home.md)

All of this lives in `game.yml` and only the players of each match see it.

## Fog (`hazards.fog`)
Wisps of fog around every runner. `puffs-per-second` makes it thicker and `radius` sets how far it reaches.

## Listed hazards (`hazards.list`)
From `from-level` on, each level gets at least one random hazard when the match starts, and every player gets the same ones. Included:
- `darkness`: darkness
- `blackout`: blindness
- `heavy-water`: slowness and no jumping

They come and go (`dark-seconds` on, `light-seconds` off). Add your own with potion effects, `no-jump` and particles. `chance` and `max-combined` decide how many stack on one level.

## Blood clouds (`hazards.toxic-clouds`)
Red stains with red mist at random spots in the zone of every level with players. They bubble for `warn-seconds` first and then turn active. Touching one counts as a catch.
| Option | What it controls |
|---|---|
| `per-level`, `more-per-level` | How many on level 1 and how many more on each following level |
| `radius`, `radius-per-level` | Size, which grows with the level |
| `active-seconds`, `idle-seconds` | Appearance cycle |
| `keep-away-from-checkpoints` | Minimum distance from starts and goals |

## Bats (`ambience.bats`)
Flocks that burst out around the runners inside their zone and leave after a while. In `attack`, at a random time (`min-seconds` to `max-seconds`), all of them dive at the players with a screech for `duration-seconds` (5 at most). They push (`push`) without dealing damage.

## Ambience
- `ambience.gloom`: dark vignette on screen inside the arena.
- `ambience.water-biome`: biome painted over the zones when the match starts. `warm_ocean` gives the retextured water its sewer green.
- `ambience.music`: looping horror music during the match, with no gaps. Each player controls it with their music volume.

## Fear
See [The creature](The-creature.md#fear).
