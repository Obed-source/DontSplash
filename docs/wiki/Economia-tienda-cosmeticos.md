# Economía, tienda y cosméticos

[← Inicio](Home.md)

## Monedas (`economy.yml`)
- Con `internal.enabled: true` se usan las monedas de DontSplash, que además se registran en Vault para que otros plugins las vean.
- Con `false` se usa la economía que tengas detrás de Vault.
- `/coins` muestra tu saldo; `/ds coins give|take|set|see <jugador> [cantidad]` para administrarlo.

## Recompensas (`rewards.yml`)
Dinero, comandos y un mensaje por ganar, por jugar una partida hasta el final, por cada cierto tiempo jugado y al alcanzar metas de victorias o de partidas (por ejemplo, 10, 50 y 100 victorias).

## Tienda (`shop.yml`)
Extras para **la siguiente partida**: se compran en el lobby o en la sala de espera, se entregan al empezar y desaparecen al terminar, se hayan usado o no.
- Pueden sumar unidades a un ítem del juego (bolas de nieve, plumas, tótems) o dar un ítem propio.
- También pueden dar efectos de poción, ejecutar comandos al empezar o al comprar, limitar compras por partida y exigir un permiso.
- Se abre con el NPC de la tienda o con `/shop`.

## Cosméticos (`cosmetics.yml`)
- **Estelas** de partículas con estilos: estela, hélice, halo, órbita, nube, anillo y espiral.
- **Estelas de proyectil** para las bolas de nieve.
- **Color de brillo** del jugador.

Se compran con el NPC de cosméticos (`price`) o se dan por permiso (por ejemplo, a un rango). Solo los ven quienes pueden verte: tu lobby o tu partida (`in-game` decide si se ven también jugando). El ítem de cosméticos del lobby muestra los que tienes.
