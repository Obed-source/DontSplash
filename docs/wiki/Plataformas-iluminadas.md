# Plataformas iluminadas

[← Inicio](Home.md)

<img src="../images/platforms_es.png" alt="Plataformas verdaderas y falsas">

Un nivel con plataformas se juega de memoria: las **verdaderas** brillan unos segundos y se apagan, y las **falsas** son idénticas pero no sostienen a nadie.

## Marcarlas
En el modo creador, dentro de la zona de un nivel:
- **Palo**: clic derecho sobre cualquier bloque de una plataforma la registra como verdadera. Se numeran en el orden en que las eliges.
- **Pluma**: clic derecho la registra como falsa.
- El mismo clic con la misma herramienta sobre una plataforma ya registrada la quita. Las verdaderas que van detrás suben un número.

Con un clic se detecta la plataforma entera: todos los bloques sólidos unidos a la misma altura. Las plataformas tienen que estar separadas por agua o aire. Si una sigue más allá de `max-radius` bloques (toca una pared o un suelo), se rechaza. Cada plataforma registrada se ve con puntos de color mientras estás en el creador: verde las verdaderas y rojo las falsas.

## Las falsas
Al guardar la arena, sus bloques se cambian por agua (si están al nivel del agua) o por aire, y una copia visual conserva el aspecto exacto. Quien la pisa cae al agua y hace ruido. Al volver a editar la arena se restauran los bloques originales, y al guardar se procesan otra vez.

## Durante la partida
- Las verdaderas brillan juntas `glow-seconds` y se apagan `glow-off-seconds`, en bucle. Solo lo ven los jugadores que están en ese nivel, y todos al mismo tiempo.
- Los jugadores de ese nivel tienen oscuridad y lentitud intermitente en lugar de los peligros de la lista. La niebla, la viñeta y las nubes siguen.

## Opciones (`game.yml` → `platforms`)
| Opción | Qué controla |
|---|---|
| `max-radius`, `max-blocks` | Tamaño máximo de una plataforma al marcarla |
| `glow-mode` | `together` (todas a la vez) o `sequence` (una tras otra en orden) |
| `glow-seconds`, `glow-off-seconds` | Tiempo encendidas y apagadas (modo together) |
| `light-step-seconds`, `all-dark-seconds` | Ritmo del modo sequence |
| `glow`, `glow-color` | Contorno brillante y su color |
| `lights`, `light-level` | Bloques de luz sobre las verdaderas |
| `effect` | `darkness` o `blindness` |
| `slowness-level`, `slowness-seconds`, `slowness-off-seconds` | Lentitud intermitente |
