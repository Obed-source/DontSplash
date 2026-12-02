# Installation

[← Home](Home.md)

## Requirements
- **Paper, Purpur or Folia**, from **1.21.4 to 26.x**.
- **Java 21** or newer.
- Optional: **Vault** (economy), **PlaceholderAPI** (placeholders in other plugins) and **Citizens** (NPCs on servers older than 1.21.9; from 1.21.9 the vanilla mannequin is used).

## First start
1. Copy `DontSplash-1.0.0.jar` into `plugins/` and start the server.
2. `plugins/DontSplash/` is created with the configuration split by topic (see [Configuration](Configuration.md)).
3. Join the game and set the two fixed places:
   - `/ds setlobby` where you stand: the lobby.
   - `/ds setwaiting` where you stand: the waiting room for matches.
4. Build your first arena with `/arena create <id>` (see [Arena setup](Arena-setup.md)).
5. If players join from other networks or machines, check the [Resource pack](Resource-pack.md) page.

## Language
`config.yml` → `language: en` or `es`. To translate it into another language, copy `lang/en.yml` as `lang/fr.yml`, translate it and set `language: fr`.

## Updating
Replace the jar. New options are added to your files on their own and the values you changed are never touched. A file with broken YAML is saved as `<name>.broken-<date>.yml` and a new one is created.

## Worlds
With `server.lock-world-rules`, the lobby and arena worlds have no day cycle, weather, natural mobs or advancement messages. The Nether and the End can be turned off completely (`disable-nether`, `disable-end`).
