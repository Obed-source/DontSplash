# Comandos y permisos

[← Inicio](Home.md)

## Jugadores (`dontsplash.play`, todos por defecto)
| Comando | Alias | Uso |
|---|---|---|
| `/game create` | `/match`, `/partida` | Crear una partida |
| `/game list` | | Partidas abiertas |
| `/game join <creador>` | | Unirse a la partida que creó ese jugador |
| `/game random` | | Unirse a una partida pública al azar |
| `/game leave` | | Salir de la partida |
| `/game start` | | Empezar antes de llenarse (creador) |
| `/game cancel` | | Cancelar tu partida |
| `/game accept <jugador>`, `/game deny <jugador>` | | Responder solicitudes |
| `/game spectate next` | | Mirar al siguiente jugador |
| `/game info` | | Datos de tu partida |
| `/lobby` | `/leave`, `/salir` | Volver al lobby |
| `/profile` | `/stats`, `/perfil` | Tus estadísticas |
| `/cosmetics` | `/cosmeticos` | Tus cosméticos (`/cosmetics shop` para comprar) |
| `/shop` | `/tienda` | Extras para la siguiente partida |
| `/coins` | `/monedas`, `/balance` | Tu saldo |

## Arenas (`dontsplash.setup`, OP)
`/arena create|edit|setspawn|setgoal|nextlevel|undo|push|finish|cancel|tutorial|list|info|tp|delete|name|description|icon|toggle`. Ver [Crear arenas](Crear-arenas.md).

## Administración (`dontsplash.admin`, OP)
| Comando | Uso |
|---|---|
| `/ds reload` | Volver a leer la configuración |
| `/ds setlobby`, `/ds setwaiting` | Lobby y sala de espera donde estás |
| `/ds build` | Construir en el lobby sin sus reglas |
| `/ds matches`, `/ds end <jugador>` | Ver partidas y terminar la de ese jugador |
| `/ds hologram place\|remove\|list <id>` | Hologramas |
| `/ds npc place\|remove\|list <id>` | NPCs |
| `/ds coins give\|take\|set\|see <jugador> [cantidad]` | Monedas |
| `/ds creatures` | Estado de las criaturas de cada partida |
| `/ds spawncreature` | Criatura de prueba a tus pies |

`/game checkpoint <jugador>` marca la meta del jugador desde la consola (para otros plugins o bloques de comandos).

## Permisos
| Permiso | Por defecto | Qué da |
|---|---|---|
| `dontsplash.play` | todos | Jugar |
| `dontsplash.setup` | OP | Crear arenas |
| `dontsplash.admin` | OP | Administración (incluye setup y bypass) |
| `dontsplash.fly` | OP | Volar en el lobby y la sala de espera |
| `dontsplash.bypass` | OP | Ignorar las reglas del lobby tras `/ds build` |
| `dontsplash.chat.color` | OP | Colores en el chat |
| `dontsplash.group.<grupo>` | nadie | Grupo de prefijos de `tablist.yml` |
