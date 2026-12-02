# How to play

[← Home](Home.md)

## The course
An arena has several **levels**. Each one starts where the previous one ended and finishes at its **goal**: passing through it is enough, walking, swimming or jumping over it. The pressure plate usually placed there is decoration. Whoever crosses the goal of the last level wins.

## Noise
- Falling in the water makes noise, and so does swimming or moving in the water, every few blocks (`creature.move-noise-distance`).
- A **snowball** makes noise where it lands: use it to lead the creature away from you.
- Sneaking in the water can be silent if you turn it on (`creature.sneaking-is-silent`).

The creature of your level hears every noise in its zone and runs to the latest one. If it gets there and you are **in the water** near that spot, it catches you.

## Match items
| Item | What it does |
|---|---|
| Snowball | Noise where it lands |
| Feather | Boosts you where you look (with a cooldown) |
| Totem | In your hand, saves you from a catch: you go back to the start of the level |

The [shop](Economy-shop-cosmetics.md) sells extras of these items for the next match.

## Between players
Players can't hit or push each other. A spectator hitting a player switches the view to that player.

## Falling into the void
Dropping below `player.void-y` sends you back to the start of your level.
