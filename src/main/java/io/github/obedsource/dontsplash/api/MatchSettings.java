package io.github.obedsource.dontsplash.api;

/**
 * What the owner picks when creating a match.
 *
 * @param arena           arena id
 * @param maxPlayers      1 or more
 * @param difficulty      difficulty id from game.yml (easy, normal, hard...)
 * @param publicMatch     anybody can join; false = the owner accepts every request
 * @param multipleWinners true = everybody who crosses the last goal wins; false = only the first one
 */
public record MatchSettings(String arena, int maxPlayers, String difficulty, boolean publicMatch, boolean multipleWinners) {
}
