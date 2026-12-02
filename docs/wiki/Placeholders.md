# Placeholders

[← Inicio](Home.md)

Dentro de DontSplash (marcadores, hologramas, tablist, mensajes) se escriben como `%nombre%`. En otros plugins, con PlaceholderAPI, como `%dontsplash_nombre%`.

## Servidor y jugador
| Placeholder | Valor |
|---|---|
| `%server_ip%` | IP de `config.yml` |
| `%online%`, `%lobby_online%` | Jugadores conectados / en el lobby |
| `%matches%` | Partidas activas |
| `%date%` | Fecha |
| `%player%` | Nombre |
| `%prefix%`, `%suffix%`, `%name_color%` | Del grupo de la tablist |
| `%coins%`, `%coins_raw%` | Saldo con y sin formato |
| `%state%` | Lobby, espera, jugando, espectando o creador |

## Estadísticas
`%stat_<estadística>%` y `%stat_<estadística>_formatted%` (para tiempos), con: `wins`, `losses`, `games_played`, `eliminations`, `totems_used`, `levels_completed`, `matches_created`, `time_played`, `best_time`, `last_time`, `win_streak`, `best_win_streak`.

## Tops
`%top_<estadística>_<posición>_name%` y `%top_<estadística>_<posición>_value%`, por ejemplo `%top_wins_1_name%`.

## Partida
| Placeholder | Valor |
|---|---|
| `%match_name%`, `%match_owner%`, `%match_map%` | Nombre, creador y mapa |
| `%match_difficulty%`, `%match_privacy%`, `%match_state%` | Dificultad, privacidad y estado |
| `%match_players%`, `%match_max%`, `%match_alive%` | Jugadores, máximo y vivos |
| `%match_levels%`, `%match_time%`, `%match_time_left%` | Niveles, tiempo y tiempo restante |
| `%player_level%` | Tu nivel |
| `%player_totems%`, `%player_snowballs%` | Tus tótems y bolas de nieve |
| `%player_hazards%` | Peligros de tu nivel |
