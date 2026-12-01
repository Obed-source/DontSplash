package io.github.obedsource.dontsplash.creature.cascaron;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Waterlogged;

import java.util.Arrays;

/**
 * How El Cascaron walks: locked to the height it spawned at, it never climbs out of its pool nor
 * drops. Paths come from an A* over the cells of that height (water only, or any floor in
 * "ground" terrain), keeping one free cell on each side for its wide body, then straightened.
 * The carrier is moved by velocity so the client interpolates it smoothly.
 */
final class CascaronWalker {
    private static final int MAX_NODES = 6000;
    private static final int RANGE = 72;
    private static final int CLEARANCE = 1;

    private final boolean waterOnly;
    private boolean init;
    private double layerY;
    private int layerBlockY;

    private int goalX = Integer.MIN_VALUE, goalZ;
    private long[] path = new long[0];   // packed cells, start .. goal
    private int pathLen, pathAt;
    private int repathIn;
    private int stuck;
    private boolean arrived = true;
    private int clearance;

    // A* scratch (open addressing on packed cell keys)
    private static final int CAP = 1 << 17;
    private static final int FULL = (int) (CAP * 0.7);
    private final long[] keys = new long[CAP];
    private final int[] gScore = new int[CAP];
    private final int[] cameFrom = new int[CAP];
    private final byte[] flags = new byte[CAP];   // 1 closed, 2 cell known, 4 cell ok, 8 body known, 16 body fits
    private final int[] heap = new int[MAX_NODES * 8 + 16];
    private final int[] heapF = new int[MAX_NODES * 8 + 16];
    private int used;

    CascaronWalker(boolean waterOnly) {
        this.waterOnly = waterOnly;
    }

    boolean arrived() {
        return arrived;
    }

    void tick(Cascaron e) {
        double movedSq = e.readCarrier();
        if (!init) {
            init = true;
            layerY = e.y;
            layerBlockY = (int) Math.floor(layerY + 0.01);
        }
        World w = e.world();

        double want = 0, dirX = 0, dirZ = 0;
        Location target = e.goal();
        if (target != null && target.getWorld() == w) {
            int gx = (int) Math.floor(target.getX()), gz = (int) Math.floor(target.getZ());
            if (gx != goalX || gz != goalZ || --repathIn <= 0) plan(w, e.x, e.z, gx, gz);
            if (pathAt < pathLen) {
                long c = path[pathAt];
                double tx = unpackX(c) + 0.5, tz = unpackZ(c) + 0.5;
                // the last waypoint is the real target point when it lies in the goal cell
                if (pathAt == pathLen - 1 && Math.floor(target.getX()) == Math.floor(tx) && Math.floor(target.getZ()) == Math.floor(tz)) {
                    tx = target.getX();
                    tz = target.getZ();
                }
                double dx = tx - e.x, dz = tz - e.z;
                double d = Math.sqrt(dx * dx + dz * dz);
                boolean last = pathAt == pathLen - 1;
                double stop = last ? e.stopDistance() : 0.0;
                if (!last && d < 0.9) {
                    pathAt++;
                } else if (d > stop) {
                    double top = e.walkSpeed * e.pace();
                    want = last ? Math.min(top, (d - stop) * 0.35 + 0.01) : top;   // eases off at the end
                    dirX = dx / d;
                    dirZ = dz / d;
                } else {
                    arrived = true;
                }
            } else {
                arrived = true;
            }
        }

        // steering with a strong but finite acceleration
        double accel = e.acceleration;
        double sx = dirX * want - e.vx, sz = dirZ * want - e.vz;
        double sl = Math.sqrt(sx * sx + sz * sz);
        if (sl > accel) {
            sx *= accel / sl;
            sz *= accel / sl;
        }
        e.vx += sx;
        e.vz += sz;
        if (want == 0) {
            e.vx *= 0.6;
            e.vz *= 0.6;
        }
        // hold the layer: any drift up or down is pulled straight back
        e.vy = Math.max(-0.25, Math.min(0.25, layerY - e.y));

        if (want > 0.02 && movedSq < want * want * 0.05) {
            if (++stuck > 12) {
                stuck = 0;
                if (pathAt < pathLen - 1) repathIn = 0;   // blocked on the way: plan again from here
                else arrived = true;                      // pressed against the edge: as close as it gets
            }
        } else if (stuck > 0) stuck--;

        // ------------------------------------------------ facing
        double hs = Math.sqrt(e.vx * e.vx + e.vz * e.vz);
        float face = e.yaw;
        if (hs > 0.03) {
            face = (float) Math.toDegrees(Math.atan2(-e.vx, e.vz));
        } else {
            Location lp = e.lookTarget();
            if (lp != null) {
                float toward = (float) Math.toDegrees(Math.atan2(-(lp.getX() - e.x), lp.getZ() - e.z));
                if (Math.abs(wrapDeg(toward - e.yaw)) > 25) face = toward;
            }
        }
        float dyaw = wrapDeg(face - e.yaw);
        float step = Math.max(-16f, Math.min(16f, dyaw * 0.25f));
        e.yaw = wrapDeg(e.yaw + step);
        e.yawVel += (step - e.yawVel) * 0.5f;
        e.pitch *= 0.8f;
        e.roll += (Math.max(-10f, Math.min(10f, e.yawVel * 1.2f)) - e.roll) * 0.2f;

        e.moving = hs > 0.02;
        e.running = hs > e.runThreshold;
        e.driveCarrier();
    }

    static float wrapDeg(float deg) {
        deg %= 360f;
        if (deg >= 180f) deg -= 360f;
        if (deg < -180f) deg += 360f;
        return deg;
    }

    // ================================================================== planning

    private void plan(World w, double x, double z, int gx, int gz) {
        goalX = gx;
        goalZ = gz;
        repathIn = 60;
        arrived = false;
        int sx = (int) Math.floor(x), sz = (int) Math.floor(z);
        // first with room for the whole body; if that finds nothing, squeeze through single cells
        int found = -1;
        for (int c = CLEARANCE; c >= 0 && found < 0; c--) {
            clearance = c;
            clear();
            int s = slot(pack(sx, sz));
            if (s >= 0) flags[s] |= 8 | 16;      // wherever it stands is a valid start
            found = astar(w, sx, sz, gx, gz);
        }
        if (found < 0) {
            pathLen = pathAt = 0;
            arrived = true;
            return;
        }
        int n = 0;
        long[] tmp = new long[256];
        for (int i = found; i >= 0 && n < MAX_NODES; i = cameFrom[i]) {
            if (n == tmp.length) tmp = Arrays.copyOf(tmp, n * 2);
            tmp[n++] = keys[i];
            if (cameFrom[i] == i) break;
        }
        long[] raw = new long[n];
        for (int i = 0; i < n; i++) raw[i] = tmp[n - 1 - i];
        // string-pull into straight runs
        long[] out = new long[n];
        int m = 0, anchor = 0;
        out[m++] = raw[0];
        for (int i = 2; i < n; i++) {
            if (!clearLine(w, raw[anchor], raw[i])) {
                out[m++] = raw[i - 1];
                anchor = i - 1;
            }
        }
        if (n > 1) out[m++] = raw[n - 1];
        path = out;
        pathLen = m;
        pathAt = m > 1 ? 1 : 0;
    }

    /** A* toward the goal; when it is unreachable, the node that got closest. */
    private int astar(World w, int sx, int sz, int gx, int gz) {
        int start = slot(pack(sx, sz));
        if (start < 0) return -1;
        gScore[start] = 0;
        cameFrom[start] = start;
        int heapN = 0;
        heap[heapN] = start;
        heapF[heapN++] = h(sx, sz, gx, gz);
        int best = start, bestH = h(sx, sz, gx, gz);
        int expanded = 0;
        while (heapN > 0 && expanded < MAX_NODES) {
            int cur = heap[0];
            heapN--;
            heap[0] = heap[heapN];
            heapF[0] = heapF[heapN];
            down(0, heapN);
            if ((flags[cur] & 1) != 0) continue;
            flags[cur] |= 1;
            expanded++;
            int cx = unpackX(keys[cur]), cz = unpackZ(keys[cur]);
            int hc = h(cx, cz, gx, gz);
            if (hc < bestH) {
                bestH = hc;
                best = cur;
            }
            if (cx == gx && cz == gz) return cur;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    int nx = cx + dx, nz = cz + dz;
                    if (Math.abs(nx - sx) > RANGE || Math.abs(nz - sz) > RANGE) continue;
                    if (!fits(w, nx, nz)) continue;
                    if (dx != 0 && dz != 0 && (!fits(w, cx + dx, cz) || !fits(w, cx, cz + dz))) continue;
                    int ni = slot(pack(nx, nz));
                    if (ni < 0 || (flags[ni] & 1) != 0) continue;
                    int g = gScore[cur] + (dx != 0 && dz != 0 ? 14 : 10);
                    if (gScore[ni] != Integer.MAX_VALUE && g >= gScore[ni]) continue;
                    gScore[ni] = g;
                    cameFrom[ni] = cur;
                    if (heapN >= heap.length) break;
                    heap[heapN] = ni;
                    heapF[heapN] = g + h(nx, nz, gx, gz);
                    up(heapN++);
                }
            }
        }
        return best == start ? -1 : best;
    }

    private static int h(int x, int z, int gx, int gz) {
        int dx = Math.abs(x - gx), dz = Math.abs(z - gz);
        return 10 * Math.max(dx, dz) + 4 * Math.min(dx, dz);
    }

    private boolean clearLine(World w, long a, long b) {
        int x0 = unpackX(a), z0 = unpackZ(a), x1 = unpackX(b), z1 = unpackZ(b);
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(z1 - z0)) * 2;
        for (int i = 1; i < steps; i++) {
            double fx = x0 + 0.5 + (x1 - x0) * (double) i / steps, fz = z0 + 0.5 + (z1 - z0) * (double) i / steps;
            if (!fits(w, (int) Math.floor(fx), (int) Math.floor(fz))) return false;
        }
        return true;
    }

    // ------------------------------------------------ cells

    /** Whether the cell may be stood on: in water, or (ground terrain) any open cell with a floor. */
    private boolean walkable(World w, int x, int y, int z) {
        Block b = w.getBlockAt(x, y, z);
        if (waterOnly) {
            return b.getType() == Material.WATER
                    || (b.getBlockData() instanceof Waterlogged wl && wl.isWaterlogged() && b.isPassable());
        }
        if (!b.isPassable() || b.getType() == Material.LAVA) return false;
        if (!w.getBlockAt(x, y + 1, z).isPassable()) return false;
        Block under = w.getBlockAt(x, y - 1, z);
        return !under.isPassable() || under.getType() == Material.WATER;
    }

    /** The body fits here: every cell within the clearance margin is walkable (cached). */
    private boolean fits(World w, int x, int z) {
        int i = slot(pack(x, z));
        if (i < 0) return false;
        byte fl = flags[i];
        if ((fl & 8) != 0) return (fl & 16) != 0;
        boolean ok = true;
        for (int dx = -clearance; dx <= clearance && ok; dx++) {
            for (int dz = -clearance; dz <= clearance && ok; dz++) ok = cell(w, x + dx, z + dz);
        }
        i = slot(pack(x, z));
        if (i < 0) return false;
        flags[i] |= (byte) (8 | (ok ? 16 : 0));
        return ok;
    }

    private boolean cell(World w, int x, int z) {
        int i = slot(pack(x, z));
        if (i < 0) return false;
        byte fl = flags[i];
        if ((fl & 2) != 0) return (fl & 4) != 0;
        boolean ok = w.isChunkLoaded(x >> 4, z >> 4) && walkable(w, x, layerBlockY, z);
        flags[i] |= (byte) (2 | (ok ? 4 : 0));
        return ok;
    }

    private void clear() {
        Arrays.fill(keys, Long.MIN_VALUE);
        Arrays.fill(flags, (byte) 0);
        Arrays.fill(gScore, Integer.MAX_VALUE);
        used = 0;
    }

    /** Index of the cell, inserting it; -1 when the table is full (search too big). */
    private int slot(long key) {
        int mask = CAP - 1;
        int i = hash(key) & mask;
        while (keys[i] != Long.MIN_VALUE && keys[i] != key) i = (i + 1) & mask;
        if (keys[i] == Long.MIN_VALUE) {
            if (used >= FULL) return -1;
            keys[i] = key;
            used++;
        }
        return i;
    }

    private static long pack(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    private static int unpackX(long key) {
        return (int) (key >> 32);
    }

    private static int unpackZ(long key) {
        return (int) key;
    }

    private static int hash(long key) {
        key = (key ^ (key >>> 33)) * 0xff51afd7ed558ccdL;
        key = (key ^ (key >>> 33)) * 0xc4ceb9fe1a85ec53L;
        return (int) (key ^ (key >>> 33));
    }

    private void up(int i) {
        while (i > 0) {
            int p = (i - 1) >> 1;
            if (heapF[p] <= heapF[i]) break;
            swap(i, p);
            i = p;
        }
    }

    private void down(int i, int n) {
        while (true) {
            int l = i * 2 + 1, r = l + 1, m = i;
            if (l < n && heapF[l] < heapF[m]) m = l;
            if (r < n && heapF[r] < heapF[m]) m = r;
            if (m == i) return;
            swap(i, m);
            i = m;
        }
    }

    private void swap(int a, int b) {
        int t = heap[a];
        heap[a] = heap[b];
        heap[b] = t;
        t = heapF[a];
        heapF[a] = heapF[b];
        heapF[b] = t;
    }
}
