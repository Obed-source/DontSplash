package io.github.obedsource.dontsplash.menu;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.api.StatType;
import io.github.obedsource.dontsplash.util.Items;
import io.github.obedsource.dontsplash.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.EnumMap;
import java.util.Map;

/** A player's statistics (their own, or somebody else's with /profile name). */
public final class ProfileMenu extends Menu {
    private final OfflinePlayer target;
    private Map<StatType, Long> stats = new EnumMap<>(StatType.class);

    public ProfileMenu(DontSplash plugin, Player viewer, OfflinePlayer target) {
        super(plugin, viewer);
        this.target = target;
    }

    @Override
    public void open() {
        plugin.stats().fetch(target.getUniqueId()).thenAccept(m -> {
            stats = m;
            super.open();
        });
    }

    @Override
    protected Component title() {
        return text("menus.profile.title", "player", target.getName() == null ? "?" : target.getName());
    }

    @Override
    protected int rows() {
        return Math.max(3, Math.min(6, plugin.settings().menus.get().getInt("profile.rows", 4)));
    }

    @Override
    protected void draw() {
        String name = target.getName() == null ? "?" : target.getName();
        set(4, Items.head(target, lang().format("menus.profile.head.name", "player", name), lang().formatList("menus.profile.head.lore",
                "wins", v(StatType.WINS), "games", v(StatType.GAMES_PLAYED), "player", name)), null);
        Object[][] rows = {
                {Material.GOLD_INGOT, StatType.WINS}, {Material.IRON_SWORD, StatType.GAMES_PLAYED}, {Material.BONE, StatType.LOSSES},
                {Material.SKELETON_SKULL, StatType.ELIMINATIONS}, {Material.TOTEM_OF_UNDYING, StatType.TOTEMS_USED},
                {Material.LADDER, StatType.LEVELS_COMPLETED},
                {Material.NETHER_STAR, StatType.MATCHES_CREATED}, {Material.CLOCK, StatType.TIME_PLAYED},
                {Material.RECOVERY_COMPASS, StatType.BEST_TIME}, {Material.COMPASS, StatType.LAST_TIME},
                {Material.BLAZE_POWDER, StatType.WIN_STREAK}, {Material.BLAZE_ROD, StatType.BEST_WIN_STREAK}};
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 20, 21, 22, 23, 24};
        for (int i = 0; i < rows.length && i < slots.length; i++) {
            StatType t = (StatType) rows[i][1];
            set(slots[i], item((Material) rows[i][0], "menus.profile.stat", null, "stat", lang().format("stats." + t.id()), "value", fmt(t)), null);
        }
        set(slot("profile.close", rows() * 9 - 5), item(Material.BARRIER, "menus.close.name", null), c -> close());
    }

    private long v(StatType t) {
        return stats.getOrDefault(t, 0L);
    }

    private String fmt(StatType t) {
        long v = v(t);
        return switch (t) {
            case BEST_TIME, LAST_TIME -> Text.millis(v);
            case TIME_PLAYED -> Text.time(v);
            default -> String.valueOf(v);
        };
    }
}
