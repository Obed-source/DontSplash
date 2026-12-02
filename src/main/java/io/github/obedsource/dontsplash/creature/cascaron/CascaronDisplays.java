package io.github.obedsource.dontsplash.creature.cascaron;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;
import java.util.function.Consumer;

/**
 * The visible body: one item display per modelled bone, all riding the invisible carrier. The
 * client moves riders with their vehicle, so walking costs one position update for the carrier;
 * only the bones whose matrix changed get a new transformation.
 */
final class CascaronDisplays {
    private static final float VIEW_RANGE = 2.5f;
    private static final float SHADOW_RADIUS = 2.4f;

    private final CascaronRig rig;
    private final ItemDisplay[] parts;
    private final Matrix4f scratch = new Matrix4f();
    /** Runs inside every spawn consumer, before the display is sent to anyone (private creatures hide here). */
    private final Consumer<Entity> prepare;

    CascaronDisplays(CascaronRig rig, Consumer<Entity> prepare) {
        this.rig = rig;
        this.parts = new ItemDisplay[rig.bones];
        this.prepare = prepare;
    }

    void spawn(LivingEntity carrier, NamespacedKey tag, String id) {
        Location at = carrier.getLocation();
        at.setYaw(0);
        at.setPitch(0);
        Transformation hidden = new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.0001f), new AxisAngle4f());
        for (int b = 0; b < rig.bones; b++) {
            final int flags = rig.flags[b];
            if ((flags & CascaronRig.MODEL) == 0) continue;
            ItemStack stack = new ItemStack(Material.PAPER);
            ItemMeta meta = stack.getItemMeta();
            meta.setItemModel(rig.itemModel[b]);
            stack.setItemMeta(meta);
            ItemDisplay d = at.getWorld().spawn(at, ItemDisplay.class, e -> {
                e.setItemStack(stack);
                e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                e.setPersistent(false);
                e.setTransformation(hidden);
                e.setInterpolationDuration(1);
                // width/height 0: the client never frustum-culls a part. The culling box starts at
                // the mount point on top of the carrier, so the long limbs vanished at screen edges.
                e.setDisplayWidth(0f);
                e.setDisplayHeight(0f);
                e.setViewRange(VIEW_RANGE);
                if ((flags & CascaronRig.FULLBRIGHT) != 0) e.setBrightness(new Display.Brightness(15, 15));
                if ((flags & CascaronRig.SHADOW) != 0) {
                    e.setShadowRadius(SHADOW_RADIUS * rig.size);
                    e.setShadowStrength(0.7f);
                }
                e.getPersistentDataContainer().set(tag, PersistentDataType.STRING, id);
                prepare.accept(e);
            });
            parts[b] = d;
            carrier.addPassenger(d);
        }
    }

    boolean valid() {
        for (ItemDisplay d : parts) if (d != null && !d.isValid()) return false;
        return true;
    }

    /** Mount height of the displays above the carrier feet, measured from a live rider. */
    double measureAttach(LivingEntity carrier) {
        for (ItemDisplay d : parts) {
            if (d != null && d.isValid() && carrier.getPassengers().contains(d)) {
                return d.getLocation().getY() - carrier.getLocation().getY();
            }
        }
        return Double.NaN;
    }

    /** The facing lives in the matrices: any entity rotation (teleports copy yaw to riders) would add on top. */
    void resetRotation() {
        for (ItemDisplay d : parts) {
            if (d != null && d.isValid() && (d.getYaw() != 0f || d.getPitch() != 0f)) d.setRotation(0f, 0f);
        }
    }

    void remount(LivingEntity carrier) {
        List<Entity> riders = carrier.getPassengers();
        for (ItemDisplay d : parts) if (d != null && d.isValid() && !riders.contains(d)) carrier.addPassenger(d);
    }

    /** Sends the changed bones. {@code m} is the front matrix buffer (16 floats per bone). */
    void apply(float[] m, long[] dirty, int interpolation) {
        for (int w = 0; w < dirty.length; w++) {
            long bits = dirty[w];
            while (bits != 0) {
                int b = (w << 6) + Long.numberOfTrailingZeros(bits);
                bits &= bits - 1;
                ItemDisplay d = parts[b];
                if (d == null) continue;
                scratch.set(m, b * 16);
                d.setTransformationMatrix(scratch);
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(interpolation);
            }
        }
    }

    void forEach(Consumer<Entity> out) {
        for (ItemDisplay d : parts) if (d != null && d.isValid()) out.accept(d);
    }

    boolean owns(Entity e) {
        for (ItemDisplay d : parts) if (e.equals(d)) return true;
        return false;
    }

    void remove() {
        for (int i = 0; i < parts.length; i++) {
            if (parts[i] != null) parts[i].remove();
            parts[i] = null;
        }
    }

    /** Scale and height of the main body part, for diagnostics. */
    String sample() {
        for (ItemDisplay d : parts) {
            if (d == null || !d.isValid()) continue;
            Transformation t = d.getTransformation();
            return String.format("scale=%.3f ty=%.2f riding=%s", t.getScale().x(), t.getTranslation().y(), d.getVehicle() != null);
        }
        return "no-parts";
    }

    int count() {
        int n = 0;
        for (ItemDisplay d : parts) if (d != null) n++;
        return n;
    }
}
