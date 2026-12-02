# Cómo se juega

[← Inicio](Home.md)

<img src="../images/how_es.png" alt="Cómo se juega">

## El recorrido
Una arena tiene varios **niveles**. Cada uno empieza donde terminó el anterior y acaba en su **meta**: basta con pasar por ella, caminando, nadando o saltando por encima. La placa de presión que suele haber ahí es decoración. Quien cruza la meta del último nivel gana.

## El ruido
- Caer al agua hace ruido, y nadar o moverte dentro del agua también, cada pocos bloques (`creature.move-noise-distance`).
- Una **bola de nieve** hace ruido donde cae: sirve para llevar a la criatura lejos de ti.
- Agacharse en el agua puede ser silencioso si lo activas (`creature.sneaking-is-silent`).

La criatura de tu nivel oye todos los ruidos de su zona y corre hacia el último. Si llega y estás **en el agua** cerca de ese punto, te atrapa.

## Ítems de la partida
| Ítem | Qué hace |
|---|---|
| Bola de nieve | Ruido donde cae |
| Pluma | Te impulsa hacia donde miras (con espera entre usos) |
| Tótem | En la mano, te salva de un agarre: vuelves al inicio del nivel |

La [tienda](Economia-tienda-cosmeticos.md) vende extras de estos ítems para la siguiente partida.

## Empujones
En los niveles que marques al crear la arena (`/arena push on`), golpear a otro jugador lo empuja sin hacerle daño. Por defecto se activa desde el nivel 2 (`push.default-from-level`). Entre jugadores nunca hay daño.

## Caer al vacío
Bajar de `player.void-y` te devuelve al inicio de tu nivel.
