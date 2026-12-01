package io.github.obedsource.dontsplash.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.logging.Logger;

/**
 * A configuration file that takes care of itself:
 * <ul>
 *   <li>missing: written from the copy inside the jar (with its comments)</li>
 *   <li>broken YAML: the broken file is kept as {@code name.broken-<date>.yml} and a fresh default is written</li>
 *   <li>a newer plugin version added options: only the missing keys are added, with their comments.
 *       A value the owner already has is never replaced, whatever it is.</li>
 * </ul>
 * The {@code file-version} key records the version of the layout the file follows.
 */
public final class YamlFile {
    private final JavaPlugin plugin;
    private final String path;
    private final File file;
    private final boolean merge;
    private YamlConfiguration yaml = new YamlConfiguration();
    private YamlConfiguration defaults;
    /** Sections whose entries belong to the owner (items, groups...): filled only when absent as a whole. */
    private final List<String> free = new ArrayList<>();

    /**
     * @param path  path inside the data folder and inside the jar (e.g. "lang/en.yml")
     * @param merge add new keys from the jar copy (off for data files such as arenas)
     */
    public YamlFile(JavaPlugin plugin, String path, boolean merge) {
        this.plugin = plugin;
        this.path = path;
        this.file = new File(plugin.getDataFolder(), path.replace('/', File.separatorChar));
        this.merge = merge;
    }

    /** Lists sections whose children the owner may delete without the update adding them back. */
    public YamlFile freeSections(String... keys) {
        free.addAll(List.of(keys));
        return this;
    }

    private boolean insideFree(String key, List<String> present) {
        for (String f : present) {
            if (key.startsWith(f + ".")) return true;
        }
        return false;
    }

    public YamlConfiguration get() {
        return yaml;
    }

    public YamlConfiguration defaults() {
        return defaults;
    }

    public File file() {
        return file;
    }

    public YamlFile load() {
        Logger log = plugin.getLogger();
        defaults = readDefaults();
        if (!file.exists()) {
            writeDefault();
        }
        YamlConfiguration y = new YamlConfiguration();
        y.options().parseComments(true);
        try {
            y.load(file);
        } catch (InvalidConfigurationException ex) {
            File broken = new File(file.getParentFile(), file.getName().replace(".yml", "")
                    + ".broken-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date()) + ".yml");
            log.severe(path + " is not valid YAML (" + firstLine(ex.getMessage()) + "). It was saved as "
                    + broken.getName() + " and a default " + path + " is used.");
            try {
                Files.move(file.toPath(), broken.toPath(), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException io) {
                log.warning("Could not move the broken file: " + io.getMessage());
            }
            writeDefault();
            y = new YamlConfiguration();
            y.options().parseComments(true);
            try {
                y.load(file);
            } catch (IOException | InvalidConfigurationException again) {
                log.severe("Could not read the default " + path + ": " + again.getMessage());
            }
        } catch (IOException ex) {
            log.severe("Could not read " + path + ": " + ex.getMessage());
        }
        yaml = y;
        if (merge && defaults != null) addMissing();
        return this;
    }

    public void save() {
        try {
            file.getParentFile().mkdirs();
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not save " + path + ": " + ex.getMessage());
        }
    }

    private YamlConfiguration readDefaults() {
        try (InputStream in = plugin.getResource(path)) {
            if (in == null) return null;
            YamlConfiguration d = new YamlConfiguration();
            d.options().parseComments(true);
            d.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return d;
        } catch (IOException | InvalidConfigurationException ex) {
            plugin.getLogger().severe("Bundled " + path + " is unreadable: " + ex.getMessage());
            return null;
        }
    }

    private void writeDefault() {
        file.getParentFile().mkdirs();
        if (plugin.getResource(path) != null) {
            plugin.saveResource(path, true);
        } else {
            try {
                Files.writeString(file.toPath(), "", StandardCharsets.UTF_8);
            } catch (IOException ex) {
                plugin.getLogger().severe("Could not create " + path + ": " + ex.getMessage());
            }
        }
    }

    /** Adds the keys the jar copy has and the owner's file lacks. Leaf by leaf, never replacing. */
    private void addMissing() {
        List<String> added = new ArrayList<>();
        List<String> present = new ArrayList<>();
        for (String f : free) if (yaml.contains(f)) present.add(f);
        for (String key : defaults.getKeys(true)) {
            if (insideFree(key, present)) continue;
            if (defaults.isConfigurationSection(key)) {
                if (!yaml.contains(key)) {
                    yaml.createSection(key);
                    copyComments(key);
                }
                continue;
            }
            if (yaml.contains(key, true)) continue;
            // a parent that is a value in the owner's file (they replaced a section with a scalar): leave it
            if (blockedByScalar(key)) continue;
            yaml.set(key, defaults.get(key));
            copyComments(key);
            added.add(key);
        }
        Object dv = defaults.get("file-version");
        if (dv != null && !dv.equals(yaml.get("file-version"))) {
            yaml.set("file-version", dv);
            added.add("file-version");
        }
        if (!added.isEmpty()) {
            save();
            plugin.getLogger().info(path + ": added " + added.size() + " new option(s)");
        }
    }

    private boolean blockedByScalar(String key) {
        int dot = key.lastIndexOf('.');
        while (dot > 0) {
            String parent = key.substring(0, dot);
            if (yaml.contains(parent, true) && !yaml.isConfigurationSection(parent)) return true;
            dot = parent.lastIndexOf('.');
        }
        return false;
    }

    private void copyComments(String key) {
        try {
            List<String> c = defaults.getComments(key);
            if (!c.isEmpty()) yaml.setComments(key, c);
            List<String> ic = defaults.getInlineComments(key);
            if (!ic.isEmpty()) yaml.setInlineComments(key, ic);
        } catch (RuntimeException ignored) {
            // comments are cosmetic
        }
    }

    private static String firstLine(String s) {
        if (s == null) return "unknown error";
        int nl = s.indexOf('\n');
        return nl < 0 ? s : s.substring(0, nl);
    }

    public ConfigurationSection section(String key) {
        ConfigurationSection s = yaml.getConfigurationSection(key);
        if (s == null && defaults != null) s = defaults.getConfigurationSection(key);
        return s;
    }
}
