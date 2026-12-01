package io.github.obedsource.dontsplash.creature.cascaron;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.obedsource.dontsplash.config.Settings;
import io.github.obedsource.dontsplash.creature.CreatureHost;
import io.github.obedsource.dontsplash.creature.CreatureType;
import io.github.obedsource.nukycore.NukyCore;
import io.github.obedsource.nukycore.anim.mod.Breathe;
import io.github.obedsource.nukycore.anim.mod.EyeTrack;
import io.github.obedsource.nukycore.anim.mod.Inertia;
import io.github.obedsource.nukycore.anim.mod.LookAt;
import io.github.obedsource.nukycore.engine.EntityBehavior;
import io.github.obedsource.nukycore.engine.ModelEntity;
import io.github.obedsource.nukycore.engine.ModelType;
import io.github.obedsource.nukycore.model.ModelBlueprint;
import io.github.obedsource.nukycore.motion.Capability;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Ravager;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.UUID;
import java.util.function.Supplier;

/** El Cascaron, the NukyHorror creature: model, resource pack and hunting behaviour. */
public final class CascaronType implements CreatureType {
    private final NukyCore core;
    private final Supplier<Settings> settings;
    private final ScreamerMask masks;
    private ModelType type;

    public CascaronType(NukyCore core, Supplier<Settings> settings, ScreamerMask masks) {
        this.core = core;
        this.settings = settings;
        this.masks = masks;
    }

    /** Loads the model and registers it and its pack in NukyCore. */
    public void load(JavaPlugin plugin) throws IOException {
        byte[] bytes;
        try (InputStream in = plugin.getResource("models/cascaron.model.json")) {
            if (in == null) throw new IOException("models/cascaron.model.json missing from the jar");
            bytes = in.readAllBytes();
        }
        JsonObject raw = JsonParser.parseReader(new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject meta = raw.getAsJsonObject("meta");
        float size = meta.get("size").getAsFloat();
        float walkRef = meta.get("walk_ref").getAsFloat(), runRef = meta.get("run_ref").getAsFloat();
        ModelBlueprint bp = core.loadModel(new ByteArrayInputStream(bytes));
        Settings.CreatureSettings s = settings.get().creature;
        type = ModelType.builder("dontsplash_cascaron", bp)
                .carrier(Ravager.class)
                .size(size)
                .hitbox(0.9, 2.2)
                .health(1000)
                .capabilities(Capability.WALK | Capability.SWIM)
                .navigation(ModelType.Navigation.LAYER)
                .layer(s.terrain(), 1)
                .speeds(0, s.wanderSpeed(), s.acceleration())
                .knockbackResistance(s.knockbackResistance())
                .animationRefSpeed(walkRef, runRef)
                .runThreshold((walkRef + runRef) * 0.5)
                .eyeHeight(1.22f)
                .pivotHeight(0.72f)
                .shadow(2.4f)
                .viewRange(2.5f)
                .modifier(() -> new LookAt(new String[]{"neck", "head"}, new float[]{0.4f, 0.6f}, 55f, 30f, 0.09f, 0.78f))
                .modifier(() -> new EyeTrack("pupil", 1.1f, 1.0f, 60f))
                .modifier(() -> new Breathe("body", 0.018f, 3.4f))
                .modifier(() -> new Inertia("stem").pitch(30, 140).roll(-25, -110).turn(-0.4f).limit(16)
                        .spring(0.1f, 0.84f).wobble(1.4f, 2.4f, 0f))
                .build();
        core.registerType(type);
        try (InputStream in = plugin.getResource("pack/nukyhorror_assets.zip")) {
            if (in == null) throw new IOException("pack/nukyhorror_assets.zip missing from the jar");
            core.registerPack(plugin, in.readAllBytes());
        }
    }

    public ModelType modelType() {
        return type;
    }

    @Override
    public String id() {
        return "cascaron";
    }

    @Override
    public String displayName() {
        return "El Cascaron";
    }

    @Override
    public Material egg() {
        return Material.RAVAGER_SPAWN_EGG;
    }

    @Override
    public ModelEntity spawnHunter(Location at, CreatureHost host, Collection<UUID> viewers) {
        ModelEntity e = core.entities().spawn(type, flat(at), new CascaronBehavior(settings, host, masks), viewers);
        prepare(e);
        return e;
    }

    @Override
    public ModelEntity spawnPreview(Location at, Collection<UUID> viewers) {
        ModelEntity e = core.entities().spawn(type, flat(at), new Still(), viewers);
        prepare(e);
        return e;
    }

    @Override
    public void hear(ModelEntity creature, Location at) {
        if (creature.behavior() instanceof CascaronBehavior cb) cb.hear(creature, at.getBlock());
    }

    @Override
    public String describe(ModelEntity creature) {
        return creature.behavior() instanceof CascaronBehavior cb ? cb.describe() : "preview";
    }

    private static Location flat(Location at) {
        Location l = at.clone();
        l.setPitch(0);
        return l;
    }

    private static void prepare(ModelEntity e) {
        if (!e.isSpawned()) return;
        // vanilla collision would step it onto ledges: it never climbs
        AttributeInstance step = e.carrier().getAttribute(Attribute.STEP_HEIGHT);
        if (step != null) step.setBaseValue(0);
        AttributeInstance fall = e.carrier().getAttribute(Attribute.SAFE_FALL_DISTANCE);
        if (fall != null) fall.setBaseValue(64);
    }

    /** Setup preview: no senses, no movement, no sounds, cannot be hurt. */
    private static final class Still implements EntityBehavior {
        @Override
        public void onTick(ModelEntity e) {
            e.motion().stay();
        }

        @Override
        public boolean onDamage(ModelEntity e, EntityDamageEvent event, Entity attacker) {
            return false;
        }
    }
}
