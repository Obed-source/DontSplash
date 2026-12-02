# Placeholders

[← Home](Home.md)

Inside DontSplash (scoreboards, holograms, tab list, messages) they are written as `%name%`. In other plugins, through PlaceholderAPI, as `%dontsplash_name%`.

## Server and player
| Placeholder | Value |
|---|---|
| `%server_ip%` | IP from `config.yml` |
| `%online%`, `%lobby_online%` | Players online / in the lobby |
| `%matches%` | Active matches |
| `%date%` | Date |
| `%player%` | Name |
| `%prefix%`, `%suffix%`, `%name_color%` | From the tab list group |
| `%coins%`, `%coins_raw%` | Balance with and without formatting |
| `%state%` | Lobby, waiting, playing, spectating or setup |

## Stats
`%stat_<stat>%` and `%stat_<stat>_formatted%` (for times), with: `wins`, `losses`, `games_played`, `eliminations`, `totems_used`, `levels_completed`, `matches_created`, `time_played`, `best_time`, `last_time`, `win_streak`, `best_win_streak`.

## Leaderboards
`%top_<stat>_<position>_name%` and `%top_<stat>_<position>_value%`, for example `%top_wins_1_name%`.

## Match
| Placeholder | Value |
|---|---|
| `%match_name%`, `%match_owner%`, `%match_map%` | Name, owner and map |
| `%match_difficulty%`, `%match_privacy%`, `%match_state%` | Difficulty, privacy and state |
| `%match_players%`, `%match_max%`, `%match_alive%` | Players, maximum and alive |
| `%match_levels%`, `%match_time%`, `%match_time_left%` | Levels, time and time left |
| `%player_level%` | Your level |
| `%player_totems%`, `%player_snowballs%` | Your totems and snowballs |
| `%player_hazards%` | Hazards on your level |
