# Arena setup

[← Home](Home.md)

You need the `dontsplash.setup` permission. In setup mode you are in creative, you can build and you see markers only you can see. The chat tutorial tells you what is missing and has clickable command buttons.

## Steps
1. `/arena create <id>`: the id uses letters, numbers, `-` and `_`.
2. **Start** of level 1: stand where players begin, facing the course, and use `/arena setspawn`. The other levels start at the previous level's goal on their own.
3. **Zone** of the level, with the **wand**: left click one corner and then the opposite one. It is the area where the creature hears and where clouds and bats appear.
4. **Creature**: right click with the spawn egg where it should wait. In water it is placed on the bottom.
5. **Goal**: stand on it and use `/arena setgoal`. You can put a pressure plate on top as decoration.
6. **Platforms** (optional): see [Lit platforms](Lit-platforms.md).
7. `/arena nextlevel` closes the level and starts the next one.
8. `/arena finish` saves the arena. If the open level is incomplete, it tells you what is missing.

## Inventory tools
| Item | Use |
|---|---|
| Wand (axe) | Zone corners |
| Pressure plates | Goal decoration |
| Spawn egg | Creature spot |
| Stick | True platforms |
| Feather | False platforms |

They are set in `items.yml` → `setup`.

## Editing
- `/arena edit <id>` takes you to the start of level 1 of the map. You can add levels at the end and mark platforms on any level.
- `/arena undo` removes the last level. `/arena cancel` leaves without saving.
- An arena with running matches can't be edited. While someone edits it, nobody can create matches on it.

## Other commands
| Command | Use |
|---|---|
| `/arena list`, `/arena info <id>` | See arenas and their status |
| `/arena tp <id>` | Go to the start |
| `/arena name <id> <text>`, `/arena description <id> <text>` | Name and description in the menu |
| `/arena icon <id>` | Icon: the item in your hand |
| `/arena toggle <id>` | Turn the arena on or off |
| `/arena delete <id>` | Delete (the file is kept as `<id>.deleted`) |

## Where it is saved
`plugins/DontSplash/arenas/<id>.yml`: zones, starts, goals, creatures and platforms of each level.
