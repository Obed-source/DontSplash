<p align="center"><img src="docs/images/banner_en.png" alt="DontSplash"></p>

**DontSplash** is a water parkour minigame for Minecraft, inspired by the Roblox game DontSplash. Cross every level jumping from platform to platform without falling in the water: down below, The Pumpkin hears every splash.

Runs on **Paper, Purpur and Folia, 1.21.4 to 26.x**. Nothing else is needed: Vault, PlaceholderAPI and Citizens are used when installed.

[Full wiki](https://github.com/Obed-source/DontSplash/wiki) · [Download the latest release](https://github.com/Obed-source/DontSplash/releases/latest) · [Support Discord](https://discord.gg/Gwwqu9c4rz)

---

<p align="center"><img src="docs/images/h_how_en.png" alt="How to play"></p>

- **A goal per level.** Each level ends when you reach its goal. Clear the last level and you win.
- **Noise.** Falling in the water or swimming makes noise. Throw things to distract the monster.
- **Tools.** You get tools that help you survive the level, like boosts, totems and more.

<p align="center"><img src="docs/images/h_creature_en.png" alt="The Pumpkin"></p>
<p align="center"><img src="docs/images/creature_en.png" alt="The Pumpkin"></p>

- **It's blind**, so be careful with noise. It can stay listening to the last noise in its zone and search around it before it goes back to roaming.
- **It gets faster every level.** The difficulty rises level after level: it gets more aggressive.
- **Fear.** Make noise and let it come close, and terror kicks in. You'll have to calm down to keep going.

<p align="center"><img src="docs/images/h_hazards_en.png" alt="Hazards"></p>

- **Fog** thick around every player.
- **Random hazards per level**: darkness, blindness or heavy water (slow, no jumping). They come and go, and the whole match gets the same ones. Add your own with potion effects and particles.
- **Blood clouds**: red stains and red mist at random spots. Touching one counts as being caught. More of them, and wider, on every level.
- **Bats** burst out around the players, and now and then all of them attack at once with a screech.
- **Lit platforms**: the true ones glow for a few seconds; the false ones look the same, but you fall in.
- Sewer water, a dark vignette and horror music during the match, from the resource pack the plugin hosts itself.

<p align="center"><img src="docs/images/h_matches_en.png" alt="Matches"></p>

- Every player can open a match: map, player limit, difficulty, public or private. Private matches get join requests the owner accepts or denies.
- **Map x arena system**: the same arena is reused for every match that is created.
- **Spectator mode** after you die.
- Stats per player (wins, best time, streaks, levels completed, totems used and more) with leaderboards.

<p align="center"><img src="docs/images/h_try_en.png" alt="Try it yourself"></p>

A complete server in a `.zip`, already set up, with the map, the plugins and everything ready to jump in and play.

<!-- Test server download link: replace the line below -->
**Download:** *coming soon*

<p align="center"><img src="docs/images/h_gameplay_en.png" alt="Gameplay"></p>

<!-- Gameplay video: replace the line below with the thumbnail linking to the video -->
*Video coming soon.*

<p align="center"><img src="docs/images/h_setup_en.png" alt="Arena setup"></p>

<!-- Arena setup video: replace the line below with the thumbnail linking to the video -->
*Video coming soon.*

`/arena create <id>` starts setup with a chat tutorial that shows what is missing at each step and has clickable commands:

1. Start of level 1 (`/arena setspawn`).
2. The level zone with the wand (two corners).
3. Where the creature waits (spawn egg).
4. The goal (`/arena setgoal`), with a pressure plate as decoration if you like.
5. True platforms with the **stick** and false ones with the **feather** (optional).
6. `/arena nextlevel` for the next level, `/arena finish` to save.

`/arena edit <id>` takes you to the map to add levels or platforms. Nobody can open a match on a map while it is being edited.

<p align="center"><img src="docs/images/h_shop_en.png" alt="Shop and cosmetics"></p>

- **Shop** of extras for the next match: more snowballs, feathers, totems, potion effects, items or commands you set up.
- **Cosmetics**: particle trails (trail, helix, halo, orbit, cloud, ring, spiral), projectile trails and glow colors. Sold in-game or given by permission.
- **Coins** of its own, or your economy through Vault. Earned by playing, winning, play time and milestones.
- Lobby with shop and cosmetics NPCs, holograms with per-player leaderboards, sidebar, tab list, chat split between lobby and each match, and hotbar items with actions.

<p align="center"><img src="docs/images/h_commands_en.png" alt="Commands"></p>

| Command | What it's for |
|---|---|
| `/game create\|list\|join\|random\|leave\|start\|cancel\|accept\|deny\|info` | Matches (everyone) |
| `/lobby`, `/profile`, `/cosmetics`, `/shop`, `/coins` | Players |
| `/arena create\|edit\|setspawn\|setgoal\|nextlevel\|undo\|finish\|cancel\|list\|info\|tp\|delete` | Map setup (`dontsplash.setup`) |
| `/ds reload\|setlobby\|setwaiting\|build\|matches\|end\|hologram\|npc\|coins` | Admin (`dontsplash.admin`) |

Every command and permission: [wiki](https://github.com/Obed-source/DontSplash/wiki/Comandos-y-permisos). PlaceholderAPI placeholders under `%dontsplash_...%`: [wiki](https://github.com/Obed-source/DontSplash/wiki/Placeholders). The wiki is in Spanish.

<p align="center"><img src="docs/images/h_support_en.png" alt="Support"></p>

- Questions and bug reports on [Discord](https://discord.gg/Gwwqu9c4rz).
- Languages included: English and Spanish. Copy `lang/en.yml` to translate it into another one.
- Enjoying DontSplash? You can buy me a coffee on [PayPal](https://paypal.me/obedmontano).

Author: **Obed-Source**.
