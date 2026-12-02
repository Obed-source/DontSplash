# Configuration

[← Home](Home.md)

The configuration is split by topic in `plugins/DontSplash/`. New options are added on their own when you update and your values are never replaced. `/ds reload` reads everything again; running matches keep their configuration.

| File | Holds |
|---|---|
| `config.yml` | Language, displayed IP, enabled features, storage, world rules, matches, Bungee and resource pack |
| `lobby.yml` | Lobby, waiting room and lobby rules |
| `game.yml` | Player, difficulties, creature, fear, hazards, clouds, bats, music and platforms |
| `items.yml` | Items for the lobby, the waiting room, the match, spectators and setup |
| `effects.yml` | Titles, sounds and countdown |
| `chat.yml` | Join and leave messages, and chat formats |
| `tablist.yml` | Header, footer and prefix groups |
| `scoreboards.yml` | Sidebars |
| `holograms.yml` | Holograms and leaderboards |
| `npcs.yml` | NPCs |
| `menus.yml` | Menu layouts |
| `cosmetics.yml` | Trails, projectiles and glows |
| `shop.yml` | Extras shop |
| `economy.yml` | Coins and Vault |
| `rewards.yml` | Rewards and milestones |
| `lang/<language>.yml` | Every text |
| `arenas/<id>.yml` | Each arena |

## Free sections
The lists that belong to you (difficulties, hazards, shop items, cosmetics, holograms, NPCs and groups) are not refilled on update: what you delete stays deleted.

## Features (`config.yml` → `features`)
You can turn off join and leave messages, chat, the tab list, the sidebar, join items and cosmetics, each one separately.
