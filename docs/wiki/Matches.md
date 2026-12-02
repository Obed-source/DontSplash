# Matches

[← Home](Home.md)

## Creating and joining
- `/game create` opens the menu: map, player limit, difficulty and public or private. The match is named "&lt;owner&gt;'s Party".
- `/game list` shows open matches. `/game join <owner>` joins the match that player created and `/game random` joins a random public one.
- In a private match, joining sends a **request**. The owner answers with `/game accept <player>` or `/game deny <player>`. It expires after `request-timeout-seconds`.
- The match starts when it is full, after the countdown. The owner can start earlier with `/game start` if `allow-force-start` is on.
- `/game leave` or `/lobby` to leave. `/game cancel` cancels your match.

## Several matches at once
Several matches can be played **on the same arena at the same time**. Each one sees only its own players, creature, clouds, bats, platforms and effects, and they never mix.

## Spectators
Eliminated players and those who finish keep watching the match by following another player. The spectator item switches to the next one, and sneaking leaves that view.

## End of the match
It ends when everyone has finished or is out, or when `match.time-limit-minutes` is reached. Results are shown for `end-delay-seconds` and everyone goes back to the lobby.

## Stats
Wins, losses, matches played, eliminations, totems used, levels completed, matches created, play time, best time, last time, streak and best streak. See them with `/profile`, in the [placeholders](Placeholders.md) and in the leaderboards on the [holograms](Lobby.md).
