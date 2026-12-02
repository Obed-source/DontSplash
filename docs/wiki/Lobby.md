# Lobby

[← Home](Home.md)

## NPCs (`npcs.yml`)
NPCs with skins for the shop and cosmetics (and any you add), with click actions. They turn their head toward the nearest player.
- On 1.21.9+ they use the vanilla mannequin. On older versions they use Citizens if it is installed.
- `/ds npc place <id>` moves it to where you stand; `/ds npc remove <id>` removes it; `/ds npc list` shows their status.
- Skin: `name` of an account, or `value` and `signature` (for example, from mineskin.org).

## Holograms (`holograms.yml`)
Text with placeholders and leaderboards (wins, best time, streaks…). Each player sees their own copy: their own values, and their position below the leaderboard if they are not on it. A click reverses the order for that player only.
- `/ds hologram place <id>` where you stand, facing where it will be read; `/ds hologram remove <id>`.

## Sidebar (`scoreboards.yml`)
A different one for the lobby, the waiting room, the match, spectators and setup. Supports every [placeholder](Placeholders.md). Folia has no sidebar, because Folia doesn't support it.

## Tab list and chat (`tablist.yml`, `chat.yml`)
Header, footer and prefixes per group (`dontsplash.group.<group>`). Chat is split between the lobby and each match, and join and leave messages are configurable.

## Items and rules (`items.yml`, `lobby.yml`)
- Hotbar items for the lobby, the waiting room and spectators, with actions: `[player]`, `[console]`, `[message]`, `[sound]` and `[bungee]`.
- Lobby rules: no damage, no hunger, no breaking or placing blocks, void rescue. `dontsplash.fly` lets players fly in the lobby with a double jump.
- To build in the lobby, `/ds build` turns its rules off for you.
