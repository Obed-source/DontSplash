package io.github.obedsource.dontsplash.arena;

import org.bukkit.World;
import org.bukkit.block.data.BlockData;

/**
 * One platform of a level, as picked in setup: every block of one connected, one-block-high
 * surface. True platforms light up in the order they were picked; false ones keep their look
 * (block displays) but have nothing to stand on: in the world their blocks are water (when the
 * platform sits at water level) or air. Only coordinates and block data strings are kept, never
 * Bukkit blocks, so it survives restarts.
 */
public final class Platform {
    public enum Kind { TRUE, FALSE }

    private final int id;
    private final Kind kind;
    private final String world;
    private final int[] x, y, z;
    /** FALSE only: block data of every block as it was before (for the look and the restore). */
    private final String[] original;
    /** FALSE only: the blocks become water (true) or air. */
    private final boolean water;

    public Platform(int id, Kind kind, String world, int[] x, int[] y, int[] z, String[] original, boolean water) {
        this.id = id;
        this.kind = kind;
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.original = original;
        this.water = water;
    }

    public int id() {
        return id;
    }

    public Kind kind() {
        return kind;
    }

    public String world() {
        return world;
    }

    public int size() {
        return x.length;
    }

    public int x(int i) {
        return x[i];
    }

    public int y(int i) {
        return y[i];
    }

    public int z(int i) {
        return z[i];
    }

    /** Block data string of block i before it was processed (FALSE platforms). */
    public String original(int i) {
        return original == null ? null : original[i];
    }

    public BlockData originalData(int i, org.bukkit.Server server) {
        String s = original(i);
        if (s == null) return null;
        try {
            return server.createBlockData(s);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public boolean water() {
        return water;
    }

    public boolean contains(int bx, int by, int bz) {
        for (int i = 0; i < x.length; i++) if (x[i] == bx && y[i] == by && z[i] == bz) return true;
        return false;
    }

    public World bukkitWorld() {
        return org.bukkit.Bukkit.getWorld(world);
    }

    /** "x,y,z x,y,z ..." for the arena file. */
    String blocksString() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < x.length; i++) {
            if (i > 0) sb.append(' ');
            sb.append(x[i]).append(',').append(y[i]).append(',').append(z[i]);
        }
        return sb.toString();
    }

    static int[][] parseBlocks(String s) {
        String[] parts = s == null || s.isBlank() ? new String[0] : s.trim().split("\\s+");
        int[][] out = new int[3][parts.length];
        for (int i = 0; i < parts.length; i++) {
            String[] c = parts[i].split(",");
            out[0][i] = Integer.parseInt(c[0]);
            out[1][i] = Integer.parseInt(c[1]);
            out[2][i] = Integer.parseInt(c[2]);
        }
        return out;
    }
}
