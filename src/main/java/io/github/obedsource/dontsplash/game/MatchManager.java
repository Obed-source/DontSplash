package io.github.obedsource.dontsplash.game;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.api.CreateResult;
import io.github.obedsource.dontsplash.api.EndReason;
import io.github.obedsource.dontsplash.api.JoinResult;
import io.github.obedsource.dontsplash.api.LeaveReason;
import io.github.obedsource.dontsplash.api.MatchSettings;
import io.github.obedsource.dontsplash.api.MatchState;
import io.github.obedsource.dontsplash.api.PlayerState;
import io.github.obedsource.dontsplash.api.event.MatchCreateEvent;
import io.github.obedsource.dontsplash.api.event.MatchJoinEvent;
import io.github.obedsource.dontsplash.api.event.MatchJoinRequestEvent;
import io.github.obedsource.dontsplash.arena.Arena;
import io.github.obedsource.dontsplash.config.Settings;
import io.github.obedsource.dontsplash.player.Session;
import io.github.obedsource.dontsplash.util.Fx;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/** All matches. A player owns at most one and is in at most one. */
public final class MatchManager {
    private final DontSplash plugin;
    private final Map<UUID, Match> byId = new ConcurrentHashMap<>();

    public MatchManager(DontSplash plugin) {
        this.plugin = plugin;
    }

    public Collection<Match> all() {
        return Collections.unmodifiableCollection(byId.values());
    }

    public Match get(UUID id) {
        return byId.get(id);
    }

    public Match of(Player p) {
        Session s = plugin.sessions().get(p.getUniqueId());
        return s == null ? null : s.match();
    }

    public Match of(UUID player) {
        Session s = plugin.sessions().get(player);
        return s == null ? null : s.match();
    }

    public Match ownedBy(UUID owner) {
        for (Match m : byId.values()) if (m.owner().equals(owner)) return m;
        return null;
    }

    /** Matches shown in the list: still waiting (public and private), newest last. */
    public List<Match> listed() {
        List<Match> out = new ArrayList<>();
        for (Match m : byId.values()) if (m.state() != MatchState.ENDING) out.add(m);
        out.sort((a, b) -> {
            int wa = a.state() == MatchState.WAITING ? 0 : 1, wb = b.state() == MatchState.WAITING ? 0 : 1;
            if (wa != wb) return Integer.compare(wa, wb);
            return a.name().compareToIgnoreCase(b.name());
        });
        return out;
    }

    void unregister(Match m) {
        byId.remove(m.id());
    }

    // ================================================================== create

    public CreateResult create(Player owner, MatchSettings ms) {
        Settings s = plugin.settings();
        Session ses = plugin.sessions().get(owner);
        if (ownedBy(owner.getUniqueId()) != null) return CreateResult.ALREADY_OWNER;
        if (ses.inMatch()) return CreateResult.ALREADY_IN_MATCH;
        if (ses.state() != PlayerState.LOBBY) return CreateResult.NOT_IN_LOBBY;
        Arena a = plugin.arenas().get(ms.arena());
        if (a == null || !a.playable()) return CreateResult.NO_ARENA;
        if (ms.maxPlayers() < 1 || ms.maxPlayers() > s.maxPlayersLimit || !s.difficulties.containsKey(ms.difficulty())) {
            return CreateResult.INVALID_SETTINGS;
        }
        if (s.waitingRoom() == null) return CreateResult.NO_WAITING_ROOM;
        if (!new MatchCreateEvent(owner, ms).call()) return CreateResult.CANCELLED;
        Match m = new Match(plugin, owner, a, ms);
        byId.put(m.id(), m);
        m.open();
        m.countCreated();
        m.add(owner);
        Fx.msg(owner, "match.created", "match", m.name(), "map", a.displayName(),
                "max", ms.maxPlayers(), "difficulty", plugin.settings().lang.format("difficulty." + ms.difficulty()),
                "privacy", plugin.settings().lang.format(ms.publicMatch() ? "match.public" : "match.private"));
        return CreateResult.CREATED;
    }

    // ================================================================== join

    public JoinResult join(Player p, Match m) {
        if (m == null || !byId.containsKey(m.id())) return JoinResult.NO_MATCH;
        Session s = plugin.sessions().get(p);
        if (s.inMatch()) return s.match() == m ? JoinResult.ALREADY_IN_MATCH : JoinResult.ALREADY_IN_MATCH;
        if (s.state() != PlayerState.LOBBY && s.state() != PlayerState.SPECTATING) return JoinResult.NOT_IN_LOBBY;
        if (m.state() != MatchState.WAITING) return JoinResult.STARTED;
        if (m.size() >= m.maxPlayers()) return JoinResult.FULL;
        boolean invited = m.hasRequest(p.getUniqueId()) && m.isAccepted(p.getUniqueId());
        if (!m.isPublic() && !invited && !p.getUniqueId().equals(m.owner())) {
            if (m.hasRequest(p.getUniqueId())) return JoinResult.ALREADY_REQUESTED;
            if (!new MatchJoinRequestEvent(p, m).call()) return JoinResult.CANCELLED;
            m.request(p);
            return JoinResult.REQUESTED;
        }
        if (!new MatchJoinEvent(p, m).call()) return JoinResult.CANCELLED;
        m.add(p);
        return JoinResult.JOINED;
    }

    /** A random public match that is waiting and has room. */
    public JoinResult joinRandom(Player p) {
        List<Match> open = new ArrayList<>();
        for (Match m : byId.values()) if (m.isPublic() && m.joinable() && !m.has(p.getUniqueId())) open.add(m);
        if (open.isEmpty()) return JoinResult.NO_MATCH;
        // fullest first gets the match going sooner; random among equals
        open.sort((a, b) -> Integer.compare(b.size(), a.size()));
        int best = open.get(0).size();
        List<Match> top = new ArrayList<>();
        for (Match m : open) if (m.size() == best) top.add(m);
        return join(p, top.get(ThreadLocalRandom.current().nextInt(top.size())));
    }

    /** Owner answers a request. */
    public boolean answer(Match m, UUID requester, boolean accept) {
        if (m == null || !m.hasRequest(requester)) return false;
        Player r = Bukkit.getPlayer(requester);
        if (!accept) {
            m.dropRequest(requester);
            if (r != null) Fx.msg(r, "match.request.denied", "match", m.name());
            return true;
        }
        if (r == null) {
            m.dropRequest(requester);
            return false;
        }
        m.accept(requester);
        JoinResult res = join(r, m);
        if (res != JoinResult.JOINED) {
            m.dropRequest(requester);
            Fx.msg(r, "match.join-result." + res.name().toLowerCase(), "match", m.name());
            return false;
        }
        return true;
    }

    // ================================================================== leave

    /** Leaves the match the player is in (and the lobby gets them back). */
    public boolean leave(Player p, LeaveReason reason) {
        Match m = of(p);
        if (m == null) return false;
        m.remove(p, reason, reason != LeaveReason.QUIT);
        return true;
    }

    public void cancel(Match m) {
        if (m != null) m.end(EndReason.CANCELLED);
    }

    public void shutdown() {
        for (Match m : new ArrayList<>(byId.values())) m.end(EndReason.SHUTDOWN);
        byId.clear();
    }
}
