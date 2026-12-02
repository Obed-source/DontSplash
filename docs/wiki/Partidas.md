# Partidas

[← Inicio](Home.md)

## Crear y unirse
- `/game create` abre el menú: mapa, máximo de jugadores, dificultad y si es pública o privada. La partida se llama "Partida de &lt;creador&gt;".
- `/game list` muestra las partidas abiertas. `/game join <creador>` entra en la partida que creó ese jugador y `/game random` en una pública al azar.
- En una partida privada, entrar envía una **solicitud**. El creador responde con `/game accept <jugador>` o `/game deny <jugador>`. Caduca a los `request-timeout-seconds`.
- La partida empieza cuando se llena, tras la cuenta atrás. El creador puede empezar antes con `/game start` si `allow-force-start` está activo.
- `/game leave` o `/lobby` para salir. `/game cancel` cancela tu partida.

## Varias partidas a la vez
Varias partidas pueden jugar **en la misma arena al mismo tiempo**. Cada una ve solo a sus jugadores, su criatura, sus nubes, sus murciélagos, sus plataformas y sus efectos, y nunca se cruzan.

## Espectadores
Los eliminados y quienes terminan siguen mirando la partida siguiendo a otro jugador. Con el ítem de espectador cambian al siguiente, y agacharse sale de esa vista.

## Fin de la partida
Termina cuando todos acabaron o quedaron fuera, o al llegar a `match.time-limit-minutes`. Los resultados se muestran `end-delay-seconds` y todos vuelven al lobby.

## Estadísticas
Victorias, derrotas, partidas jugadas, eliminaciones, tótems usados, niveles completados, partidas creadas, tiempo jugado, mejor tiempo, último tiempo, racha y mejor racha. Se ven con `/profile`, en los [placeholders](Placeholders.md) y en los tops de los [hologramas](Lobby.md).
