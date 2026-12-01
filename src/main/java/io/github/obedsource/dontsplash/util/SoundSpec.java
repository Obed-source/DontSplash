package io.github.obedsource.dontsplash.util;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.logging.Logger;

/**
 * A sound from the configuration, written as {@code NAME[:volume[:pitch]]}. NAME is a Bukkit sound
 * constant ({@code ENTITY_PLAYER_LEVELUP}) or any sound key ({@code minecraft:block.note_block.pling},
 * resource pack sounds included). {@code none} or an empty value disables it.
 */
public final class SoundSpec {
    public static final SoundSpec NONE = new SoundSpec(null, null, 0, 0);

    private final Sound sound;
    private final String key;
    private final float volume, pitch;

    private SoundSpec(Sound sound, String key, float volume, float pitch) {
        this.sound = sound;
        this.key = key;
        this.volume = volume;
        this.pitch = pitch;
    }

    public static SoundSpec parse(String raw, Logger log) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("none")) return NONE;
        String[] p = raw.trim().split(":");
        // namespaced keys contain ':' themselves: minecraft:block.x:1:1
        String name;
        int idx;
        if (p.length >= 2 && p[1].matches("[a-z0-9_./-]+") && !p[1].matches("[0-9.]+")) {
            name = p[0] + ":" + p[1];
            idx = 2;
        } else {
            name = p[0];
            idx = 1;
        }
        float vol = p.length > idx ? num(p[idx], 1f) : 1f;
        float pit = p.length > idx + 1 ? num(p[idx + 1], 1f) : 1f;
        if (name.contains(":") || name.contains(".")) return new SoundSpec(null, name.toLowerCase(Locale.ROOT), vol, pit);
        Sound s = constant(name.toUpperCase(Locale.ROOT));
        if (s == null) {
            if (log != null) log.warning("Unknown sound '" + name + "', it is played as a sound key");
            return new SoundSpec(null, name.toLowerCase(Locale.ROOT).replace('_', '.'), vol, pit);
        }
        return new SoundSpec(s, null, vol, pit);
    }

    public static SoundSpec of(ConfigurationSection sec, String path, Logger log) {
        return parse(sec == null ? null : sec.getString(path), log);
    }

    private static Sound constant(String name) {
        try {
            Object o = Sound.class.getField(name).get(null);
            return o instanceof Sound s ? s : null;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return null;
        }
    }

    private static float num(String s, float def) {
        try {
            return Float.parseFloat(s);
        } catch (NumberFormatException ex) {
            return def;
        }
    }

    public boolean none() {
        return sound == null && key == null;
    }

    /** Plays it to this player only, at their position. */
    public void play(Player p) {
        play(p, p.getLocation());
    }

    public void play(Player p, Location at) {
        if (none()) return;
        if (sound != null) p.playSound(at, sound, SoundCategory.MASTER, volume, pitch);
        else p.playSound(at, key, SoundCategory.MASTER, volume, pitch);
    }

    /** Same sound with a different pitch (countdowns). */
    public SoundSpec withPitch(float newPitch) {
        return new SoundSpec(sound, key, volume, newPitch);
    }
}
