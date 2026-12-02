# Economy, shop and cosmetics

[← Home](Home.md)

## Coins (`economy.yml`)
- With `internal.enabled: true`, DontSplash's own coins are used, and they are also registered in Vault so other plugins can see them.
- With `false`, the economy you have behind Vault is used.
- `/coins` shows your balance; `/ds coins give|take|set|see <player> [amount]` to manage it.

## Rewards (`rewards.yml`)
Money, commands and a message for winning, for playing a match to the end, for every set amount of play time and for reaching win or match milestones (for example, 10, 50 and 100 wins).

## Shop (`shop.yml`)
Extras for **the next match**: bought in the lobby or the waiting room, handed out when the match starts and gone when it ends, used or not.
- They can add units to a game item (snowballs, feathers, totems) or give an item of your own.
- They can also give potion effects, run commands on start or on purchase, limit purchases per match and require a permission.
- Open it with the shop NPC or `/shop`.

## Cosmetics (`cosmetics.yml`)
- Particle **trails** with styles: trail, helix, halo, orbit, cloud, ring and spiral.
- **Projectile trails** for snowballs.
- Player **glow color**.

Bought from the cosmetics NPC (`price`) or given by permission (for example, to a rank). Only those who can see you see them: your lobby or your match (`in-game` decides whether they also show while playing). The lobby's cosmetics item shows the ones you own.
