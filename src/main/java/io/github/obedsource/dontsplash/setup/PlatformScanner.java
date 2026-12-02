package io.github.obedsource.dontsplash.setup;

import io.github.obedsource.dontsplash.arena.Level;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Finds a whole platform from one clicked block: a breadth-first flood fill over the solid blocks
 * at the clicked height, through the 4 side neighbours (+x, -x, +z, -z). Iterative (a queue, never
 * recursion) and every cell is visited once. Platforms are separated by water or air, so
 * connectivity is what tells one from another; one that keeps going past the allowed radius is
 * touching a wall or a floor and is refused instead of swallowing the map.
 */
final class PlatformScanner {
    enum Status { OK, INVALID_START, OUT_OF_ZONE, TOO_WIDE, TOO_MANY }

    record Result(Status status, int[] x, int[] y, int[] z) {
        int size() {
            return x == null ? 0 : x.length;
        }
    }

    private PlatformScanner() {
    }

    /** Solid ground of a platform: anything you can stand on, never air, water, lava or light. */
    static boolean valid(Block b) {
        Material m = b.getType();
        return m.isSolid() && !b.isLiquid() && m != Material.LIGHT && m != Material.BARRIER;
    }

    /**
     * @param radius   furthest any block may be from the start on x or z
     * @param maxBlocks most blocks one platform may have
     */
    static Result scan(Block start, Level level, int radius, int maxBlocks) {
        if (!valid(start)) return new Result(Status.INVALID_START, null, null, null);
        if (!inside(level, start.getX(), start.getZ())) return new Result(Status.OUT_OF_ZONE, null, null, null);
        World w = start.getWorld();
        int y = start.getY(), sx = start.getX(), sz = start.getZ();
        Set<Long> seen = new HashSet<>();
        ArrayDeque<long[]> queue = new ArrayDeque<>();
        List<int[]> found = new ArrayList<>();
        seen.add(key(sx, sz));
        queue.add(new long[]{sx, sz});
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!queue.isEmpty()) {
            long[] c = queue.poll();
            int cx = (int) c[0], cz = (int) c[1];
            found.add(new int[]{cx, cz});
            if (found.size() > maxBlocks) return new Result(Status.TOO_MANY, null, null, null);
            for (int[] d : dirs) {
                int nx = cx + d[0], nz = cz + d[1];
                if (!seen.add(key(nx, nz))) continue;
                // never leave the level's zone, never load chunks outside it
                if (!inside(level, nx, nz)) continue;
                if (!w.isChunkLoaded(nx >> 4, nz >> 4)) continue;
                if (!valid(w.getBlockAt(nx, y, nz))) continue;
                if (Math.abs(nx - sx) > radius || Math.abs(nz - sz) > radius) {
                    return new Result(Status.TOO_WIDE, null, null, null);
                }
                queue.add(new long[]{nx, nz});
            }
        }
        int n = found.size();
        int[] xs = new int[n], ys = new int[n], zs = new int[n];
        for (int i = 0; i < n; i++) {
            xs[i] = found.get(i)[0];
            ys[i] = y;
            zs[i] = found.get(i)[1];
        }
        return new Result(Status.OK, xs, ys, zs);
    }

    private static boolean inside(Level l, int x, int z) {
        return l.hasZone() && x + 0.5 >= l.minX() && x + 0.5 < l.maxX() && z + 0.5 >= l.minZ() && z + 0.5 < l.maxZ();
    }

    private static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }
}
