package io.github.obedsource.dontsplash.game;

import io.github.obedsource.dontsplash.util.Sched;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Bukkit;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The horror music of the matches: one track after another, never the same twice in a row, for
 * every player inside a match (running or spectating). The lobby and the waiting room stay
 * silent: leaving the match stops the track. Vanilla music waits 10 to 20 minutes between songs,
 * so the pack silences it and the tracks are played from here (music category: the client's music
 * slider still works). Nothing plays before the resource pack, which carries the sounds, is in.
 */
public final class MusicLoop implements Listener {
    /** game.yml ambience.music. Tracks: pack event dontsplash:music.&lt;name&gt; and its length. */
    public record Spec(boolean enabled, float volume, List<Track> tracks) {
    }

    public record Track(String name, long millis) {
    }

    private static final long GAP_MILLIS = 1500;

    private record State(long endAt, String last) {
    }

    private final Supplier<Spec> spec;
    /** True for players inside a match (the only ones who hear it). */
    private final Predicate<Player> inMatch;
    /** Players hearing a track now. */
    private final Map<UUID, State> playing = new ConcurrentHashMap<>();
    /** Players whose resource pack is loaded (a reload counts everybody online as loaded). */
    private final Map<UUID, Boolean> ready = new ConcurrentHashMap<>();

    public MusicLoop(Supplier<Spec> spec, Predicate<Player> inMatch) {
        this.spec = spec;
        this.inMatch = inMatch;
        for (Player p : Bukkit.getOnlinePlayers()) ready.put(p.getUniqueId(), true);
        Sched.globalTimer(t -> tick(), 20L, 20L);
    }

    private void tick() {
        Spec s = spec.get();
        boolean on = s != null && s.enabled() && !s.tracks().isEmpty();
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            State st = playing.get(id);
            if (!on || !inMatch.test(p) || !ready.containsKey(id)) {
                // back in the lobby or the waiting room: the track stops
                if (st != null) {
                    playing.remove(id);
                    Sched.entity(p, () -> p.stopSound(SoundCategory.MUSIC));
                }
                continue;
            }
            if (st != null && now < st.endAt()) continue;
            Track next = pick(s.tracks(), st == null ? null : st.last());
            playing.put(id, new State(now + next.millis() + GAP_MILLIS, next.name()));
            Sched.entity(p, () -> {
                p.stopSound(SoundCategory.MUSIC);
                p.playSound(Sound.sound(Key.key("dontsplash", "music." + next.name()), Sound.Source.MUSIC, s.volume(), 1f),
                        Sound.Emitter.self());
            });
        }
    }

    private static Track pick(List<Track> tracks, String last) {
        if (tracks.size() == 1) return tracks.get(0);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Track t;
        do {
            t = tracks.get(r.nextInt(tracks.size()));
        } while (t.name().equals(last));
        return t;
    }

    /** The pack (with the music) is in. */
    @EventHandler
    public void onPack(PlayerResourcePackStatusEvent ev) {
        if (ev.getStatus() == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) ready.put(ev.getPlayer().getUniqueId(), true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent ev) {
        playing.remove(ev.getPlayer().getUniqueId());
        ready.remove(ev.getPlayer().getUniqueId());
    }
}
