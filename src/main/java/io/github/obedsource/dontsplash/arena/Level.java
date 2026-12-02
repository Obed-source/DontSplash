package io.github.obedsource.dontsplash.arena;

import org.bukkit.Location;
import org.bukkit.World;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * One level of an arena: a creature hearing zone (x/z rectangle, any height), where the level
 * starts, where it ends (the goal, which is also the next level's start) and where its creature
 * waits. Levels are numbered from 1.
 */
public final class Level {
    private final int number;
    private double minX, minZ, maxX, maxZ;
    private boolean hasZone;
    private Location start;
    private Location goal;
    private Location creatureSpawn;
    private String creatureType = "cascaron";
    private boolean push;
    /** True platforms in the order they were picked (that order is the lighting order). */
    private final List<Platform> truePlatforms = new CopyOnWriteArrayList<>();
    private final List<Platform> falsePlatforms = new CopyOnWriteArrayList<>();
    private int nextPlatformId = 1;

    public Level(int number) {
        this.number = number;
    }

    public int number() {
        return number;
    }

    public void zone(double x1, double z1, double x2, double z2) {
        minX = Math.min(x1, x2);
        maxX = Math.max(x1, x2) + 1;      // block coordinates: the far block is inside too
        minZ = Math.min(z1, z2);
        maxZ = Math.max(z1, z2) + 1;
        hasZone = true;
    }

    public boolean hasZone() {
        return hasZone;
    }

    public double minX() {
        return minX;
    }

    public double minZ() {
        return minZ;
    }

    public double maxX() {
        return maxX;
    }

    public double maxZ() {
        return maxZ;
    }

    public boolean inZone(Location l) {
        return hasZone && l.getX() >= minX && l.getX() < maxX && l.getZ() >= minZ && l.getZ() < maxZ;
    }

    public Location start() {
        return start == null ? null : start.clone();
    }

    public void start(Location l) {
        this.start = l == null ? null : l.clone();
    }

    public Location goal() {
        return goal == null ? null : goal.clone();
    }

    public void goal(Location l) {
        this.goal = l == null ? null : l.clone();
    }

    public Location creatureSpawn() {
        return creatureSpawn == null ? null : creatureSpawn.clone();
    }

    public void creatureSpawn(Location l) {
        this.creatureSpawn = l == null ? null : l.clone();
    }

    public String creatureType() {
        return creatureType;
    }

    public void creatureType(String id) {
        this.creatureType = id;
    }

    public boolean push() {
        return push;
    }

    public void push(boolean on) {
        this.push = on;
    }

    // ================================================================== platforms

    public List<Platform> truePlatforms() {
        return Collections.unmodifiableList(truePlatforms);
    }

    public List<Platform> falsePlatforms() {
        return Collections.unmodifiableList(falsePlatforms);
    }

    /** A level with platforms: its true ones light up, and its runners get darkness instead of the hazards. */
    public boolean hasPlatforms() {
        return !truePlatforms.isEmpty() || !falsePlatforms.isEmpty();
    }

    /** The platform that has this block, or null. */
    public Platform platformAt(String world, int x, int y, int z) {
        for (Platform p : truePlatforms) if (p.world().equals(world) && p.contains(x, y, z)) return p;
        for (Platform p : falsePlatforms) if (p.world().equals(world) && p.contains(x, y, z)) return p;
        return null;
    }

    /** A fresh platform id, unique in the level. */
    public int nextPlatformId() {
        return nextPlatformId++;
    }

    /** Next id that would be handed out (kept in the arena file). */
    public int peekNextPlatformId() {
        return nextPlatformId;
    }

    public void addPlatform(Platform p) {
        (p.kind() == Platform.Kind.TRUE ? truePlatforms : falsePlatforms).add(p);
        nextPlatformId = Math.max(nextPlatformId, p.id() + 1);
    }

    public boolean removePlatform(Platform p) {
        return truePlatforms.remove(p) || falsePlatforms.remove(p);
    }

    /** Lighting position of a true platform, 1 = first. Removing one renumbers the ones after it. */
    public int order(Platform p) {
        return truePlatforms.indexOf(p) + 1;
    }

    /** Everything a level needs to be playable. */
    public boolean complete() {
        return hasZone && start != null && goal != null && creatureSpawn != null;
    }

    public World world() {
        return start != null ? start.getWorld() : goal != null ? goal.getWorld() : null;
    }

    /** Horizontal center of the zone (for distances and messages). */
    public Location center(World w) {
        return new Location(w, (minX + maxX) / 2, start != null ? start.getY() : 64, (minZ + maxZ) / 2);
    }
}
