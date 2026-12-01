package io.github.obedsource.dontsplash.creature.cascaron;

/**
 * Builds one Cascaron's pose off the game threads: the base clip (idle / walk / run) chosen from
 * how it moves, the hunting move on top (roar, attack, grab), then its own procedural touches
 * (neck and head turn to what it hears, the pupil slides, the body breathes, the stem on its shell
 * swings with inertia). The result is a matrix per bone and a mask of the bones that changed.
 *
 * <p>The region thread fills {@link #staged}; at dispatch it is copied into {@link #in} and only
 * the worker touches the rest until the frame is handed back.
 */
final class CascaronPose {
    private static final float U = 1f / 16f;
    private static final float DEG = (float) (Math.PI / 180);

    /** Everything the pose depends on, as plain numbers (workers never touch Bukkit objects). */
    static final class Input {
        static final int MAX_MOVES = 8;

        float yaw, pitch, roll, yawVel;       // body, degrees (yawVel per tick)
        float velX, velY, velZ;               // model frame (x = left, z = forward), blocks per tick
        float accX, accY, accZ;
        float speed;                          // horizontal blocks per tick
        float lookYaw, lookPitch;             // relative to the body, degrees
        boolean looking, moving, running;
        float attachY;                        // display mount height above the carrier feet
        int interval = 1;                     // ticks since the previous evaluation
        boolean forceFull;
        // hunting moves queued this frame (clip null = stop the current one)
        final CascaronRig.Clip[] moveClip = new CascaronRig.Clip[MAX_MOVES];
        final float[] moveFade = new float[MAX_MOVES], moveSpeed = new float[MAX_MOVES];
        int moves;

        boolean queue(CascaronRig.Clip clip, float fade, float speed) {
            if (moves >= MAX_MOVES) return false;
            moveClip[moves] = clip;
            moveFade[moves] = fade;
            moveSpeed[moves] = speed;
            moves++;
            return true;
        }

        void copyFrom(Input o) {
            yaw = o.yaw;
            pitch = o.pitch;
            roll = o.roll;
            yawVel = o.yawVel;
            velX = o.velX;
            velY = o.velY;
            velZ = o.velZ;
            accX = o.accX;
            accY = o.accY;
            accZ = o.accZ;
            speed = o.speed;
            lookYaw = o.lookYaw;
            lookPitch = o.lookPitch;
            looking = o.looking;
            moving = o.moving;
            running = o.running;
            attachY = o.attachY;
            interval = o.interval;
            forceFull = o.forceFull;
            System.arraycopy(o.moveClip, 0, moveClip, 0, o.moves);
            System.arraycopy(o.moveFade, 0, moveFade, 0, o.moves);
            System.arraycopy(o.moveSpeed, 0, moveSpeed, 0, o.moves);
            moves = o.moves;
        }

        void clearMoves() {
            for (int i = 0; i < moves; i++) moveClip[i] = null;
            moves = 0;
        }
    }

    // ---- procedural tuning of El Cascaron
    // neck + head share the turn toward the sound (40% / 60%)
    private static final float LOOK_NECK = 0.4f, LOOK_HEAD = 0.6f, LOOK_MAX_YAW = 55f, LOOK_MAX_PITCH = 30f;
    private static final float LOOK_K = 0.09f, LOOK_D = 0.78f;
    // the pupil slides inside the eye (1/16 block)
    private static final float PUPIL_X = 1.1f, PUPIL_Y = 1.0f, PUPIL_RANGE = 60f, PUPIL_K = 0.3f, PUPIL_D = 0.55f;
    // breathing pulse of the body
    private static final float BREATH = 0.018f, BREATH_PERIOD = 3.4f;
    // stem on the right shell: lags behind the body and sways a little
    private static final float STEM_PITCH_VEL = 30f, STEM_PITCH_ACC = 140f, STEM_ROLL_VEL = -25f, STEM_ROLL_ACC = -110f;
    private static final float STEM_TURN = -0.4f, STEM_LIMIT = 16f, STEM_K = 0.1f, STEM_D = 0.84f;
    private static final float STEM_SWAY = 1.4f, STEM_SWAY_PERIOD = 2.4f;

    // springs: 0-1 look yaw/pitch, 2-3 pupil x/y, 4-5 stem pitch/roll
    private static final int SPRINGS = 6;
    private final float[] sx = new float[SPRINGS], sv = new float[SPRINGS], st = new float[SPRINGS];
    private static final float[] SK = {LOOK_K, LOOK_K, PUPIL_K, PUPIL_K, STEM_K, STEM_K};
    private static final float[] SD = {LOOK_D, LOOK_D, PUPIL_D, PUPIL_D, STEM_D, STEM_D};

    // ---- clip layers: the base loop, the base fading out, the hunting move (fades the base out)
    private static final int BASE = 0, BASE_FADE = 1, MOVE = 2, LAYERS = 3;
    private final CascaronRig.Clip[] clip = new CascaronRig.Clip[LAYERS];
    private final float[] time = new float[LAYERS], speed = new float[LAYERS], weight = new float[LAYERS],
            target = new float[LAYERS], fadeRate = new float[LAYERS];

    private final CascaronRig rig;
    final Input staged = new Input();
    final Input in = new Input();
    private final float[] pose;
    private float clock;

    /** Back buffer written by the job; swapped with the creature's front buffer when applied. */
    float[] back;
    final long[] dirty;
    private final int[] sent;
    private final float[] root = new float[16];

    CascaronPose(CascaronRig rig) {
        this.rig = rig;
        this.pose = new float[rig.bones * 9];
        this.back = new float[rig.bones * 16];
        this.dirty = new long[(rig.bones + 63) >>> 6];
        this.sent = new int[rig.bones * 12];
    }

    void evaluate() {
        final Input in = this.in;
        final float dt = in.interval / 20f;
        clock += dt;

        // ------------------------------------------------ hunting moves from the region thread
        for (int i = 0; i < in.moves; i++) {
            if (in.moveClip[i] == null) stop(MOVE, in.moveFade[i]);
            else play(MOVE, in.moveClip[i], in.moveFade[i], in.moveSpeed[i]);
        }

        // ------------------------------------------------ base clip from how it moves
        if (!in.moving) {
            setBase(rig.idle, 1f);
        } else {
            float ref = in.running ? rig.runRef : rig.walkRef;
            setBase(in.running ? rig.run : rig.walk, clamp(in.speed / Math.max(0.01f, ref), 0.6f, 3.5f));
        }
        advance(dt);

        // ------------------------------------------------ clips + procedural
        final int n = rig.bones;
        for (int b = 0; b < n; b++) {
            int o = b * 9;
            pose[o] = pose[o + 1] = pose[o + 2] = 0;
            pose[o + 3] = pose[o + 4] = pose[o + 5] = 0;
            pose[o + 6] = pose[o + 7] = pose[o + 8] = 1;
        }
        accumulate();
        for (int i = 0; i < in.interval; i++) {
            for (int s = 0; s < SPRINGS; s++) {
                float v = (sv[s] + (st[s] - sx[s]) * SK[s]) * SD[s];
                sv[s] = v;
                sx[s] += v;
            }
        }
        procedural(in);

        // ------------------------------------------------ matrices
        final float[] r = root;
        identity(r, 0);
        translate(r, 0, 0, -in.attachY, 0);
        rotateY(r, 0, -in.yaw * DEG);
        if (in.pitch != 0 || in.roll != 0) {
            float pivotY = Cascaron.PIVOT_HEIGHT * rig.size;
            translate(r, 0, 0, pivotY, 0);
            rotateX(r, 0, in.pitch * DEG);
            rotateZ(r, 0, in.roll * DEG);
            translate(r, 0, 0, -pivotY, 0);
        }
        scale(r, 0, rig.size, rig.size, rig.size);

        final float[] m = back;
        for (int b = 0; b < n; b++) {
            int o = b * 16, p = b * 3, q = b * 9;
            if (rig.parent[b] < 0) System.arraycopy(r, 0, m, o, 16);
            else System.arraycopy(m, rig.parent[b] * 16, m, o, 16);
            translate(m, o, (rig.pivot[p] + pose[q + 3]) * U, (rig.pivot[p + 1] + pose[q + 4]) * U, (rig.pivot[p + 2] + pose[q + 5]) * U);
            rotateY(m, o, rig.rest[p + 1]);
            rotateX(m, o, rig.rest[p]);
            rotateZ(m, o, rig.rest[p + 2]);
            rotateY(m, o, pose[q + 1]);
            rotateX(m, o, pose[q]);
            rotateZ(m, o, pose[q + 2]);
            if (pose[q + 6] != 1 || pose[q + 7] != 1 || pose[q + 8] != 1) scale(m, o, pose[q + 6], pose[q + 7], pose[q + 8]);
        }

        // ------------------------------------------------ which bones changed (1/1024 precision)
        java.util.Arrays.fill(dirty, 0L);
        for (int b = 0; b < n; b++) {
            if ((rig.flags[b] & CascaronRig.MODEL) == 0) continue;
            int o = b * 16, s = b * 12;
            boolean changed = in.forceFull;
            for (int col = 0; col < 4; col++) {
                for (int row = 0; row < 3; row++) {
                    int qv = Math.round(m[o + col * 4 + row] * 1024f);
                    int si = s + col * 3 + row;
                    if (sent[si] != qv) {
                        sent[si] = qv;
                        changed = true;
                    }
                }
            }
            if (changed) dirty[b >>> 6] |= 1L << (b & 63);
        }
    }

    // ================================================================== procedural

    private void procedural(Input in) {
        // neck and head toward what it heard
        float yaw = in.looking ? clamp(in.lookYaw, -LOOK_MAX_YAW, LOOK_MAX_YAW) : 0f;
        float pitch = in.looking ? clamp(in.lookPitch, -LOOK_MAX_PITCH, LOOK_MAX_PITCH) : 0f;
        st[0] = yaw;
        st[1] = pitch;
        float ly = sx[0] * DEG, lp = sx[1] * DEG;
        addRot(rig.neck, lp * LOOK_NECK, -ly * LOOK_NECK, 0);
        addRot(rig.head, lp * LOOK_HEAD, -ly * LOOK_HEAD, 0);

        // pupil (positive relative yaw = target on the model's right, -X)
        st[2] = in.looking ? clamp(in.lookYaw / PUPIL_RANGE, -1, 1) * PUPIL_X : 0;
        st[3] = in.looking ? clamp(-in.lookPitch / PUPIL_RANGE, -1, 1) * PUPIL_Y : 0;
        addPos(rig.pupil, -sx[2], sx[3], 0);

        // breathing, volume preserving
        float b = wave(clock, BREATH_PERIOD) * BREATH;
        int o = rig.body * 9 + 6;
        pose[o] *= 1f - b * 0.5f;
        pose[o + 1] *= 1f + b;
        pose[o + 2] *= 1f - b * 0.5f;

        // stem: swings against the motion, settles on its spring
        float tx = in.velZ * STEM_PITCH_VEL + in.accZ * STEM_PITCH_ACC - in.velY * Math.abs(STEM_PITCH_VEL) * 0.5f;
        float tz = in.velX * STEM_ROLL_VEL + in.accX * STEM_ROLL_ACC + in.yawVel * STEM_TURN;
        tx += wave(clock, STEM_SWAY_PERIOD) * STEM_SWAY * 0.5f;
        tz += wave(clock * 1.31f, STEM_SWAY_PERIOD) * STEM_SWAY;
        st[4] = clamp(tx, -STEM_LIMIT, STEM_LIMIT);
        st[5] = clamp(tz, -STEM_LIMIT, STEM_LIMIT);
        addRot(rig.stem, clamp(sx[4], -STEM_LIMIT, STEM_LIMIT) * DEG, 0, clamp(sx[5], -STEM_LIMIT, STEM_LIMIT) * DEG);
    }

    private void addRot(int bone, float x, float y, float z) {
        int o = bone * 9;
        pose[o] += x;
        pose[o + 1] += y;
        pose[o + 2] += z;
    }

    private void addPos(int bone, float x, float y, float z) {
        int o = bone * 9 + 3;
        pose[o] += x;
        pose[o + 1] += y;
        pose[o + 2] += z;
    }

    // ================================================================== clip layers

    private void play(int layer, CascaronRig.Clip c, float fadeSeconds, float spd) {
        if (clip[layer] != c) weight[layer] = 0f;
        clip[layer] = c;
        time[layer] = 0;
        speed[layer] = spd <= 0 ? 1f : spd;
        target[layer] = 1f;
        fadeRate[layer] = fadeSeconds <= 0 ? 1000f : 1f / fadeSeconds;
        if (fadeSeconds <= 0) weight[layer] = 1f;
    }

    private void stop(int layer, float fadeSeconds) {
        if (clip[layer] == null) return;
        target[layer] = 0;
        fadeRate[layer] = fadeSeconds <= 0 ? 1000f : 1f / fadeSeconds;
    }

    /** Switches the base loop with a cross-fade; only updates the speed when it already plays. */
    private void setBase(CascaronRig.Clip c, float spd) {
        if (clip[BASE] == c) {
            speed[BASE] = spd;
            return;
        }
        clip[BASE_FADE] = clip[BASE];
        time[BASE_FADE] = time[BASE];
        speed[BASE_FADE] = speed[BASE];
        weight[BASE_FADE] = weight[BASE];
        target[BASE_FADE] = 0;
        fadeRate[BASE_FADE] = 4f;
        clip[BASE] = c;
        time[BASE] = 0;
        speed[BASE] = spd;
        weight[BASE] = 0f;
        target[BASE] = 1f;
        fadeRate[BASE] = 4f;   // 0.25 s cross-fade
    }

    private void advance(float dt) {
        for (int l = 0; l < LAYERS; l++) {
            CascaronRig.Clip c = clip[l];
            if (c == null) continue;
            time[l] += dt * speed[l];
            if (c.loop == CascaronRig.Clip.ONCE && time[l] >= c.length && target[l] > 0) {
                target[l] = 0;
                fadeRate[l] = Math.max(fadeRate[l], 6f);
            }
            float w = weight[l], t = target[l], step = fadeRate[l] * dt;
            if (w < t) w = Math.min(t, w + step);
            else if (w > t) w = Math.max(t, w - step);
            weight[l] = w;
            if (w <= 0f && t <= 0f) clip[l] = null;
        }
    }

    private void accumulate() {
        float keep = 1f - (clip[MOVE] != null ? weight[MOVE] : 0f);
        for (int l = 0; l < LAYERS; l++) {
            if (clip[l] == null) continue;
            float w = weight[l];
            if (l < MOVE) w *= keep;
            if (w <= 0.0001f) continue;
            clip[l].accumulate(time[l], w, pose);
        }
    }

    // ================================================================== small math (column-major 4x4, M = M * X)

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    private static float wave(float t, float period) {
        return (float) Math.sin(t * Math.PI * 2 / period);
    }

    private static void identity(float[] m, int o) {
        java.util.Arrays.fill(m, o, o + 16, 0f);
        m[o] = m[o + 5] = m[o + 10] = m[o + 15] = 1;
    }

    private static void translate(float[] m, int o, float x, float y, float z) {
        m[o + 12] += m[o] * x + m[o + 4] * y + m[o + 8] * z;
        m[o + 13] += m[o + 1] * x + m[o + 5] * y + m[o + 9] * z;
        m[o + 14] += m[o + 2] * x + m[o + 6] * y + m[o + 10] * z;
    }

    private static void rotateX(float[] m, int o, float rad) {
        if (rad == 0f) return;
        float c = (float) Math.cos(rad), s = (float) Math.sin(rad);
        for (int r = 0; r < 3; r++) {
            float a = m[o + 4 + r], b = m[o + 8 + r];
            m[o + 4 + r] = a * c + b * s;
            m[o + 8 + r] = b * c - a * s;
        }
    }

    private static void rotateY(float[] m, int o, float rad) {
        if (rad == 0f) return;
        float c = (float) Math.cos(rad), s = (float) Math.sin(rad);
        for (int r = 0; r < 3; r++) {
            float a = m[o + r], b = m[o + 8 + r];
            m[o + r] = a * c - b * s;
            m[o + 8 + r] = a * s + b * c;
        }
    }

    private static void rotateZ(float[] m, int o, float rad) {
        if (rad == 0f) return;
        float c = (float) Math.cos(rad), s = (float) Math.sin(rad);
        for (int r = 0; r < 3; r++) {
            float a = m[o + r], b = m[o + 4 + r];
            m[o + r] = a * c + b * s;
            m[o + 4 + r] = b * c - a * s;
        }
    }

    private static void scale(float[] m, int o, float x, float y, float z) {
        for (int r = 0; r < 3; r++) {
            m[o + r] *= x;
            m[o + 4 + r] *= y;
            m[o + 8 + r] *= z;
        }
    }

    /** World offset of a point given in a bone's local 1/16 units, from a finished matrix buffer. */
    static void transformPoint(float[] m, int bone, float x, float y, float z, float[] out) {
        int o = bone * 16;
        out[0] = m[o] * x + m[o + 4] * y + m[o + 8] * z + m[o + 12];
        out[1] = m[o + 1] * x + m[o + 5] * y + m[o + 9] * z + m[o + 13];
        out[2] = m[o + 2] * x + m[o + 6] * y + m[o + 10] * z + m[o + 14];
    }
}
