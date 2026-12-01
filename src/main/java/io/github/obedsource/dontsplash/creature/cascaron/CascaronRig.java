package io.github.obedsource.dontsplash.creature.cascaron;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.NamespacedKey;

import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * El Cascaron's skeleton and clips, read once from {@code models/cascaron.model.json}. Bones are
 * ordered so every parent comes before its children. Only this model is accepted: the bones and
 * clips the creature code drives must all be there.
 */
final class CascaronRig {
    static final int MODEL = 1, FULLBRIGHT = 1 << 1, SHADOW = 1 << 2;

    final int bones;
    final String[] names;
    final int[] parent;
    final float[] pivot;              // 3 per bone, 1/16 block, relative to the parent pivot
    final float[] rest;               // 3 per bone, radians, applied Ry * Rx * Rz
    final NamespacedKey[] itemModel;
    final int[] flags;

    /** Model scale (meta.size) and the speeds (blocks/tick) at which walk and run play at 1x. */
    final float size, walkRef, runRef;

    // bones the code moves or reads
    final int body, neck, head, eye, pupil, stem, handR;

    // clips: base loop, one-shots on spawn and the hunting moves
    final Clip idle, walk, run, spawn, roar, attack, grab;

    private CascaronRig(JsonObject root) {
        JsonObject meta = root.getAsJsonObject("meta");
        size = meta.get("size").getAsFloat();
        walkRef = meta.get("walk_ref").getAsFloat();
        runRef = meta.get("run_ref").getAsFloat();
        String ns = root.has("namespace") ? root.get("namespace").getAsString() : "minecraft";
        String shadow = root.has("shadow_bone") ? root.get("shadow_bone").getAsString() : null;

        JsonArray list = root.getAsJsonArray("bones");
        bones = list.size();
        names = new String[bones];
        parent = new int[bones];
        pivot = new float[bones * 3];
        rest = new float[bones * 3];
        itemModel = new NamespacedKey[bones];
        flags = new int[bones];
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < bones; i++) {
            JsonObject b = list.get(i).getAsJsonObject();
            names[i] = b.get("name").getAsString();
            JsonElement p = b.get("parent");
            if (p == null || p.isJsonNull()) {
                parent[i] = -1;
            } else {
                Integer pi = index.get(p.getAsString());
                if (pi == null) throw new IllegalArgumentException("bone " + names[i] + " listed before its parent " + p.getAsString());
                parent[i] = pi;
            }
            read3(b.getAsJsonArray("pivot"), pivot, i * 3, 1f);
            read3(b.getAsJsonArray("rot"), rest, i * 3, (float) (Math.PI / 180));
            JsonElement m = b.get("model");
            if (m != null && !m.isJsonNull()) {
                String key = m.getAsString();
                itemModel[i] = key.contains(":") ? NamespacedKey.fromString(key) : new NamespacedKey(ns, key);
                flags[i] |= MODEL;
            }
            if (b.has("fullbright") && b.get("fullbright").getAsBoolean()) flags[i] |= FULLBRIGHT;
            if (names[i].equals(shadow)) flags[i] |= SHADOW;
            index.put(names[i], i);
        }
        body = bone(index, "body");
        neck = bone(index, "neck");
        head = bone(index, "head");
        eye = bone(index, "eye");
        pupil = bone(index, "pupil");
        stem = bone(index, "stem");
        handR = bone(index, "hand_r");

        JsonObject anims = root.getAsJsonObject("animations");
        if (anims == null) throw new IllegalArgumentException("the Cascaron model has no animations");
        idle = clip(anims, "idle", index);
        walk = clip(anims, "walk", index);
        run = clip(anims, "run", index);
        spawn = clip(anims, "spawn", index);
        roar = clip(anims, "roar", index);
        attack = clip(anims, "attack", index);
        grab = clip(anims, "grab", index);
    }

    static CascaronRig load(byte[] json) {
        JsonObject root = JsonParser.parseReader(new InputStreamReader(new ByteArrayInputStream(json), StandardCharsets.UTF_8))
                .getAsJsonObject();
        return new CascaronRig(root);
    }

    int parts() {
        int n = 0;
        for (int f : flags) if ((f & MODEL) != 0) n++;
        return n;
    }

    private static int bone(Map<String, Integer> index, String name) {
        Integer i = index.get(name);
        if (i == null) throw new IllegalArgumentException("the Cascaron model has no bone '" + name + "'");
        return i;
    }

    private static void read3(JsonArray a, float[] out, int o, float mul) {
        for (int i = 0; i < 3; i++) out[o + i] = a == null ? 0 : a.get(i).getAsFloat() * mul;
    }

    // ================================================================== clips

    private static Clip clip(JsonObject anims, String name, Map<String, Integer> bones) {
        JsonElement el = anims.get(name);
        if (el == null) throw new IllegalArgumentException("the Cascaron model has no '" + name + "' animation");
        JsonObject o = el.getAsJsonObject();
        float length = o.get("length").getAsFloat();
        String loopName = o.has("loop") ? o.get("loop").getAsString() : "once";
        byte loop = switch (loopName) {
            case "loop" -> Clip.LOOP;
            case "hold" -> Clip.HOLD;
            default -> Clip.ONCE;
        };
        List<int[]> channels = new ArrayList<>();      // bone, type, start, count
        List<Float> times = new ArrayList<>();
        List<Float> vals = new ArrayList<>();
        List<Byte> interp = new ArrayList<>();
        for (Map.Entry<String, JsonElement> be : o.getAsJsonObject("bones").entrySet()) {
            Integer bone = bones.get(be.getKey());
            if (bone == null) throw new IllegalArgumentException("animation " + name + " moves unknown bone " + be.getKey());
            JsonObject chans = be.getValue().getAsJsonObject();
            String[] kinds = {"rotation", "position", "scale"};
            for (int t = 0; t < kinds.length; t++) {
                if (!chans.has(kinds[t])) continue;
                float mul = t == Clip.ROT ? (float) (Math.PI / 180) : 1f;
                List<JsonObject> keys = new ArrayList<>();
                for (JsonElement k : chans.getAsJsonArray(kinds[t])) keys.add(k.getAsJsonObject());
                keys.sort((a, b) -> Float.compare(a.get("t").getAsFloat(), b.get("t").getAsFloat()));
                channels.add(new int[]{bone, t, times.size(), keys.size()});
                for (JsonObject k : keys) {
                    times.add(k.get("t").getAsFloat());
                    JsonArray v = k.getAsJsonArray("v");
                    for (int i = 0; i < 3; i++) vals.add(v.get(i).getAsFloat() * mul);
                    String im = k.has("i") ? k.get("i").getAsString() : "linear";
                    interp.add(switch (im) {
                        case "smooth", "catmullrom" -> Clip.SMOOTH;
                        case "step" -> Clip.STEP;
                        default -> Clip.LINEAR;
                    });
                }
            }
        }
        int c = channels.size();
        int[] cb = new int[c], cs = new int[c], cc = new int[c];
        byte[] ct = new byte[c];
        for (int i = 0; i < c; i++) {
            int[] ch = channels.get(i);
            cb[i] = ch[0];
            ct[i] = (byte) ch[1];
            cs[i] = ch[2];
            cc[i] = ch[3];
        }
        float[] kt = new float[times.size()];
        for (int i = 0; i < kt.length; i++) kt[i] = times.get(i);
        float[] kv = new float[vals.size()];
        for (int i = 0; i < kv.length; i++) kv[i] = vals.get(i);
        byte[] ki = new byte[interp.size()];
        for (int i = 0; i < ki.length; i++) ki[i] = interp.get(i);
        return new Clip(length, loop, cb, ct, cs, cc, kt, kv, ki);
    }

    /**
     * One keyframe animation as flat arrays. Rotations in radians, positions in 1/16 block,
     * scales as multipliers.
     */
    static final class Clip {
        static final byte ROT = 0, POS = 1, SCALE = 2;
        static final byte LINEAR = 0, SMOOTH = 1, STEP = 2;
        static final byte ONCE = 0, LOOP = 1, HOLD = 2;

        final float length;
        final byte loop;
        private final int[] chBone;
        private final byte[] chType;
        private final int[] chStart, chCount;
        private final float[] keyTime, keyVal;
        private final byte[] keyInterp;

        Clip(float length, byte loop, int[] chBone, byte[] chType, int[] chStart, int[] chCount,
             float[] keyTime, float[] keyVal, byte[] keyInterp) {
            this.length = Math.max(0.05f, length);
            this.loop = loop;
            this.chBone = chBone;
            this.chType = chType;
            this.chStart = chStart;
            this.chCount = chCount;
            this.keyTime = keyTime;
            this.keyVal = keyVal;
            this.keyInterp = keyInterp;
        }

        private float localTime(float t) {
            if (loop == LOOP) {
                t %= length;
                return t < 0 ? t + length : t;
            }
            return Math.min(Math.max(t, 0), length);
        }

        /** Adds the clip, weighted, into the pose (9 floats per bone: rot xyz, pos xyz, scale xyz). */
        void accumulate(float time, float weight, float[] pose) {
            float t = localTime(time);
            for (int c = 0; c < chBone.length; c++) {
                int s = chStart[c], n = chCount[c];
                int lo = 0, hi = n - 1;
                while (lo < hi) {
                    int mid = (lo + hi + 1) >>> 1;
                    if (keyTime[s + mid] <= t) lo = mid;
                    else hi = mid - 1;
                }
                int a = s + lo;
                int b = Math.min(a + 1, s + n - 1);
                float f;
                if (a == b || keyTime[b] <= keyTime[a]) {
                    f = 0;
                } else {
                    f = (t - keyTime[a]) / (keyTime[b] - keyTime[a]);
                    if (f < 0) f = 0;
                    byte mode = keyInterp[b];
                    if (mode == STEP) f = 0;
                    else if (mode == SMOOTH) f = f * f * (3 - 2 * f);
                }
                if (t < keyTime[s]) {
                    a = b = s;
                    f = 0;
                }
                int base = chBone[c] * 9 + chType[c] * 3;
                for (int i = 0; i < 3; i++) {
                    float va = keyVal[a * 3 + i];
                    float v = va + (keyVal[b * 3 + i] - va) * f;
                    if (chType[c] == SCALE) pose[base + i] *= 1f + (v - 1f) * weight;
                    else pose[base + i] += v * weight;
                }
            }
        }
    }
}
