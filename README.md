<p align="center"><img src="docs/images/banner_en.png" alt="DontSplash"></p>

**DontSplash** is a water parkour minigame for Minecraft, inspired by the Roblox game DontSplash. Clear every level jumping from platform to platform without falling into the water. Be careful, The Pumpkin hears every splash.

**Paper, Purpur and Folia · 1.21.4 to 26.x**<br>
Vault, PlaceholderAPI and Citizens are used if installed. You don't need anything else.

[Full wiki](https://github.com/Obed-source/DontSplash/wiki) · [Download the latest release](https://github.com/Obed-source/DontSplash/releases/latest) · [Support Discord](https://discord.gg/Gwwqu9c4rz)

---

<p align="center"><img src="docs/images/h_how_en.png" alt="How to play"></p>

- **One goal per level.** Each level ends when you reach its goal. Complete the last level and you win.
- **Noise.** Falling into the water or swimming makes noise. Throw objects to distract the monster.
- **Tools.** You'll get tools that help you survive each level, like boosts, totems and much more.

<p align="center"><img src="docs/images/h_creature_en.png" alt="The Pumpkin"></p>
<p align="center"><img src="docs/images/creature_en.png" alt="The Pumpkin"></p>

- **It's blind,** so be careful with noise. It can stay listening to the last sound in its zone and search around it before going back to patrolling.
- **It gets faster every level.** Its aggression rises too.
- **Terror.** Make noise, let it come close and terror will take over you. You'll have to regain your calm to keep going.

<p align="center"><img src="docs/images/h_hazards_en.png" alt="Hazards"></p>

- **Fog** thick around every player.
- **Random hazards per level:** darkness, blindness or heavy water (slows you down and stops you from jumping). They come and go, and every player in the match gets the same effects. Add your own with potion effects and particles.
- **Blood clouds:** red stains and reddish mist at random spots. Touching them counts as being caught. More of them appear, and bigger, on every level.
- **Bats** suddenly burst out around the players and, now and then, all of them attack at once with a screech.
- **Platforms:** The true ones glow for a few seconds. The false ones hide a deadly trap under your feet.
- Water texture, Gloomy tint and horror music during the match, all included in the resource pack the plugin hosts itself.

<p align="center"><img src="docs/images/h_matches_en.png" alt="Matches"></p>

- Every player can create a match based on a map, player limit, difficulty and public or private mode. Private matches get join requests the owner can accept or deny.
- **Map and arena system:** the same arena is reused for every match that is created.
- **Spectator mode** after you die.
- Stats per player (wins, best time, streaks, levels completed, totems used and more), with leaderboards.

<p align="center"><img src="docs/images/h_try_en.png" alt="Try it yourself"></p>

Download the complete server in a `.rar` with the map and every plugin set up. Just start it and play.

**Download:** [server-testing.rar](https://www.mediafire.com/file/trfz3bcc16dk1j1/server-testing.rar/file)

<p align="center"><img src="docs/images/h_gameplay_en.png" alt="Gameplay"></p>

<p align="center"><a href="https://youtu.be/TMuAI5MRT1Q"><img src="https://img.youtube.com/vi/TMuAI5MRT1Q/maxresdefault.jpg" alt="DontSplash gameplay" width="720"></a></p>

<p align="center"><img src="docs/images/h_setup_en.png" alt="Arena setup"></p>

`/arena create <id>` starts setup with a chat tutorial that shows you what is missing and includes interactive commands:

1. Start point of level 1 (`/arena setspawn`).
2. Level zone using the wand (two corners).
3. Spot where the creature waits (spawn egg).
4. The goal (`/arena setgoal`), with a pressure plate as decoration if you want.
5. True platforms with the stick and false ones with the feather (optional).
6. `/arena nextlevel` to move on to the next level and `/arena finish` to save.

`/arena edit <id>` takes you to the map to add levels or platforms. Nobody can start a match on a map while it is being edited.

<p align="center"><img src="docs/images/h_shop_en.png" alt="Shop and cosmetics"></p>
<p align="center"><img src="docs/images/npc_shop.png" alt="Shop NPC" height="420"> <img src="docs/images/npc_cosmetics.png" alt="Cosmetics NPC" height="420"></p>

- **Shop** of extras for the next match, more snowballs, feathers, totems, potion effects, items or commands you set up.
- **Cosmetics:** particle trails (trail, helix, halo, orbit, cloud, ring and spiral), projectile trails and glow colors. They can be bought in-game or granted through permissions.
- **Coins** of its own or your own economy through Vault. Earned by playing, winning, building up play time and reaching milestones.
- Lobby with shop and cosmetics NPCs, holograms with individual leaderboards, sidebar, player list, chat split between the lobby and each match, and hotbar items with actions.

<p align="center"><img src="docs/images/h_commands_en.png" alt="Commands"></p>

```
Players (dontsplash.play)
/game create | list | join <owner> | random | leave | start | cancel | accept | deny | info
/lobby   /profile   /cosmetics   /shop   /coins

Arena setup (dontsplash.setup)
/arena create | edit | setspawn | setgoal | nextlevel | undo | finish | cancel
       list | info | tp | delete | name | description | icon | toggle

Admin (dontsplash.admin)
/ds reload | setlobby | setwaiting | build | matches | end | hologram | npc | coins
```

Every command and permission: [wiki](https://github.com/Obed-source/DontSplash/wiki/Commands-and-permissions).

<p align="center"><img src="docs/images/h_placeholders_en.png" alt="Placeholders"></p>

With PlaceholderAPI: **`%dontsplash_<name>%`**

```
%dontsplash_coins%   %dontsplash_stat_wins%   %dontsplash_stat_best_time_formatted%
%dontsplash_top_wins_1_name%   %dontsplash_top_wins_1_value%
%dontsplash_match_map%   %dontsplash_match_alive%   %dontsplash_player_level%
```

Every placeholder: [wiki](https://github.com/Obed-source/DontSplash/wiki/Placeholders).

<p align="center"><img src="docs/images/h_support_en.png" alt="Support"></p>

For questions and bug reports, visit our [Discord](https://discord.gg/Gwwqu9c4rz).<br>
Source code on [GitHub](https://github.com/Obed-source/DontSplash) · Full guide in the [wiki](https://github.com/Obed-source/DontSplash/wiki)<br>
Languages included: English and Spanish. Copy a language file to translate it.

<sub>Enjoying DontSplash? [Buy me a coffee](https://paypal.me/obedmontano)</sub>

Author: **Obed-Source**.
