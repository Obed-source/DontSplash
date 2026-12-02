# La criatura

[← Inicio](Home.md)

<img src="../images/creature_es.png" alt="El Cascarón">

**El Cascarón** es ciego: no te ve, te oye. Hay uno por nivel en cada partida. Aparece cuando el primer jugador llega a ese nivel y solo lo ven los jugadores de su partida.

## Cómo caza
1. **Deambula** por su zona, siempre a la misma altura: nunca sale del agua.
2. Cuando oye un ruido de su zona, **chilla y corre** hacia él.
3. Al llegar **busca** alrededor unos segundos.
4. Si hay un jugador **en el agua** cerca del ruido, lo **agarra**. Un tótem lo devuelve al inicio del nivel; sin tótem queda fuera de la partida.
5. Después **ruge**: los jugadores cercanos se quedan a oscuras un momento.

No se le puede golpear y los proyectiles lo atraviesan. El clic de un espectador sobre él sirve para mirar la partida desde ahí.

## Miedo
Cuando la criatura de tu nivel está cerca, o justo después de oír un ruido tuyo:
- los bordes de la pantalla se ponen rojos (con gráficos Detallados o superiores),
- se oye un latido muy fuerte, cada vez más rápido,
- una respiración pesada,
- y la pantalla tiembla cuando está encima.

Se ajusta en `game.yml` → `creature.fear`: `radius`, `heartbeat-layers`, `red-screen`, `breathing` y `shake`.

## Dificultad
Cada partida elige una dificultad (`game.yml` → `difficulties`):
| Opción | Qué controla |
|---|---|
| `speed-first`, `speed-last` | Multiplicador de velocidad en el primer y en el último nivel; los intermedios se reparten |
| `hearing` | Multiplica la distancia a la que oye |
| `kill-radius` | A qué distancia del ruido atrapa |

Puedes añadir o quitar dificultades.

## Opciones (`game.yml` → `creature`)
| Opción | Qué controla |
|---|---|
| `wander-speed`, `run-speed`, `acceleration` | Velocidades |
| `terrain` | `water`: solo se mueve por agua; `ground`: cualquier suelo a su altura |
| `hearing-range` | 0 = oye toda su zona |
| `attack-range` | Alcance de su zarpa |
| `search-ticks` | Tiempo buscando tras llegar al ruido |
| `roar-darkness-radius` | Radio de oscuridad del rugido |
| `screamer` | Imagen de susto a pantalla completa al atraparte |
