# Peligros y ambiente

[← Inicio](Home.md)

Todo esto vive en `game.yml` y solo lo ven los jugadores de cada partida.

## Niebla (`hazards.fog`)
Jirones de niebla alrededor de cada corredor. `puffs-per-second` la hace más espesa y `radius` define hasta dónde llega.

## Peligros de la lista (`hazards.list`)
Desde `from-level`, cada nivel recibe al menos un peligro al azar al empezar la partida, y todos los jugadores tienen los mismos. Vienen incluidos:
- `darkness`: oscuridad
- `blackout`: ceguera
- `heavy-water`: lentitud y sin salto

Van y vienen (`dark-seconds` encendido, `light-seconds` apagado). Puedes añadir los tuyos con efectos de poción, `no-jump` y partículas. `chance` y `max-combined` deciden cuántos se juntan en un nivel.

## Nubes de sangre (`hazards.toxic-clouds`)
Manchas rojas con niebla roja en puntos al azar de la zona de cada nivel con jugadores. Primero burbujean `warn-seconds` y luego quedan activas. Tocarlas cuenta como un agarre.
| Opción | Qué controla |
|---|---|
| `per-level`, `more-per-level` | Cuántas en el nivel 1 y cuántas más en cada nivel siguiente |
| `radius`, `radius-per-level` | Tamaño, que crece con el nivel |
| `active-seconds`, `idle-seconds` | Ciclo de aparición |
| `keep-away-from-checkpoints` | Distancia mínima a inicios y metas |

## Murciélagos (`ambience.bats`)
Bandadas que salen alrededor de los corredores dentro de su zona y se van al rato. En `attack`, cada cierto tiempo al azar (`min-seconds` a `max-seconds`), todos se lanzan contra los jugadores con un chillido durante `duration-seconds` (5 como máximo). Empujan (`push`) sin hacer daño.

## Ambiente
- `ambience.gloom`: viñeta oscura en la pantalla dentro de la arena.
- `ambience.water-biome`: bioma que se pinta en las zonas al empezar la partida. `warm_ocean` le da al agua retexturizada su verde de alcantarilla.
- `ambience.music`: música de terror en bucle durante la partida, sin pausas. Cada jugador la regula con su volumen de música.

## Miedo
Ver [La criatura](La-criatura.md#miedo).
