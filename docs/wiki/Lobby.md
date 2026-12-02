# Lobby

[← Inicio](Home.md)

## NPCs (`npcs.yml`)
NPCs con skin para la tienda y los cosméticos (y los que añadas), con acciones al hacer clic. Giran la cabeza hacia el jugador más cercano.
- En 1.21.9+ usan el maniquí del juego base. En versiones anteriores usan Citizens si está instalado.
- `/ds npc place <id>` lo mueve donde estás; `/ds npc remove <id>` lo quita; `/ds npc list` muestra su estado.
- Skin: `name` de una cuenta, o `value` y `signature` (por ejemplo, de mineskin.org).

## Hologramas (`holograms.yml`)
Textos con placeholders y tops (victorias, mejor tiempo, rachas…). Cada jugador ve su copia: sus propios valores, y su posición debajo del top si no aparece en él. Un clic invierte el orden solo para ese jugador.
- `/ds hologram place <id>` donde estás, mirando hacia donde se leerá; `/ds hologram remove <id>`.

## Marcador lateral (`scoreboards.yml`)
Uno distinto para el lobby, la sala de espera, la partida, los espectadores y el creador. Admite todos los [placeholders](Placeholders.md). En Folia no hay marcador lateral, porque Folia no tiene esa función.

## Tablist y chat (`tablist.yml`, `chat.yml`)
Cabecera, pie y prefijos por grupo (`dontsplash.group.<grupo>`). El chat está separado entre el lobby y cada partida, y los mensajes de entrada y salida se configuran.

## Ítems y reglas (`items.yml`, `lobby.yml`)
- Ítems de hotbar para el lobby, la sala de espera y los espectadores, con acciones: `[player]`, `[console]`, `[message]`, `[sound]` y `[bungee]`.
- Reglas del lobby: sin daño, sin hambre, sin romper ni poner bloques, rescate del vacío. `dontsplash.fly` permite volar en el lobby con doble salto.
- Para construir en el lobby, `/ds build` desactiva sus reglas para ti.
