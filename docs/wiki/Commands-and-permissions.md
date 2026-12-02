# Commands and permissions

[← Home](Home.md)

## Players (`dontsplash.play`, everyone by default)
| Command | Aliases | Use |
|---|---|---|
| `/game create` | `/match`, `/partida` | Create a match |
| `/game list` | | Open matches |
| `/game join <owner>` | | Join the match that player created |
| `/game random` | | Join a random public match |
| `/game leave` | | Leave the match |
| `/game start` | | Start before it is full (owner) |
| `/game cancel` | | Cancel your match |
| `/game accept <player>`, `/game deny <player>` | | Answer join requests |
| `/game spectate next` | | Watch the next player |
| `/game info` | | Details of your match |
| `/lobby` | `/leave`, `/salir` | Back to the lobby |
| `/profile` | `/stats`, `/perfil` | Your stats |
| `/cosmetics` | `/cosmeticos` | Your cosmetics (`/cosmetics shop` to buy) |
| `/shop` | `/tienda` | Extras for the next match |
| `/coins` | `/monedas`, `/balance` | Your balance |

## Arenas (`dontsplash.setup`, OP)
`/arena create|edit|setspawn|setgoal|nextlevel|undo|finish|cancel|tutorial|list|info|tp|delete|name|description|icon|toggle`. See [Arena setup](Arena-setup.md).

## Admin (`dontsplash.admin`, OP)
| Command | Use |
|---|---|
| `/ds reload` | Reload the configuration |
| `/ds setlobby`, `/ds setwaiting` | Lobby and waiting room where you stand |
| `/ds build` | Build in the lobby without its rules |
| `/ds matches`, `/ds end <player>` | List matches and end that player's match |
| `/ds hologram place\|remove\|list <id>` | Holograms |
| `/ds npc place\|remove\|list <id>` | NPCs |
| `/ds coins give\|take\|set\|see <player> [amount]` | Coins |
| `/ds creatures` | Status of each match's creatures |
| `/ds spawncreature` | Test creature at your feet |

`/game checkpoint <player>` marks the player's goal from the console (for other plugins or command blocks).

## Permissions
| Permission | Default | What it gives |
|---|---|---|
| `dontsplash.play` | everyone | Play |
| `dontsplash.setup` | OP | Build arenas |
| `dontsplash.admin` | OP | Admin (includes setup and bypass) |
| `dontsplash.fly` | OP | Fly in the lobby and the waiting room |
| `dontsplash.bypass` | OP | Ignore lobby rules after `/ds build` |
| `dontsplash.chat.color` | OP | Colors in chat |
| `dontsplash.group.<group>` | nobody | Prefix group from `tablist.yml` |
