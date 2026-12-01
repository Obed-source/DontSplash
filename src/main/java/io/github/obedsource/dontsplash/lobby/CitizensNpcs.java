package io.github.obedsource.dontsplash.lobby;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.logging.Logger;

/**
 * Citizens player NPCs, used only when the server has no Mannequin (before 1.21.9). Everything
 * goes through reflection, so Citizens stays optional: no compile dependency, nothing loaded when
 * it is not installed. NPCs live in an in-memory registry: never written to Citizens' saves.
 */
final class CitizensNpcs {
    private final Logger log;
    private ClassLoader loader;
    private Object registry;
    private Class<?> npcClass, registryClass, metaStoreClass, metadataEnum;

    CitizensNpcs(Logger log) {
        this.log = log;
    }

    static boolean present() {
        return Bukkit.getPluginManager().isPluginEnabled("Citizens");
    }

    boolean init() {
        if (registry != null) return true;
        try {
            Plugin citizens = Bukkit.getPluginManager().getPlugin("Citizens");
            if (citizens == null || !citizens.isEnabled()) return false;
            loader = citizens.getClass().getClassLoader();
            Class<?> api = cls("net.citizensnpcs.api.CitizensAPI");
            npcClass = cls("net.citizensnpcs.api.npc.NPC");
            registryClass = cls("net.citizensnpcs.api.npc.NPCRegistry");
            metaStoreClass = cls("net.citizensnpcs.api.npc.MetadataStore");
            try {
                metadataEnum = cls("net.citizensnpcs.api.npc.NPC$Metadata");
            } catch (ClassNotFoundException ex) {
                metadataEnum = null;
            }
            try {
                registry = api.getMethod("createInMemoryNPCRegistry", String.class).invoke(null, "DontSplash");
            } catch (NoSuchMethodException ex) {
                registry = api.getMethod("getNPCRegistry").invoke(null);
            }
            return registry != null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            log.warning("Citizens is installed but could not be used for NPCs: " + ex);
            registry = null;
            return false;
        }
    }

    private Class<?> cls(String name) throws ClassNotFoundException {
        return Class.forName(name, true, loader);
    }

    /** Creates (not spawns) a player NPC with a skin, a hidden name plate and look-close. */
    Object create(String name, String skinName, String skinValue, String skinSignature, double lookRange) {
        if (!init()) return null;
        try {
            Object npc = registryClass.getMethod("createNPC", EntityType.class, String.class)
                    .invoke(registry, EntityType.PLAYER, name.length() > 16 ? name.substring(0, 16) : name);
            meta(npc, "NAMEPLATE_VISIBLE", "nameplate-visible", false);
            meta(npc, "COLLIDABLE", "collidable", false);
            meta(npc, "SHOULD_SAVE", "should-save", false);
            try {
                npcClass.getMethod("setProtected", boolean.class).invoke(npc, true);
            } catch (NoSuchMethodException ignored) {
                // protected by default
            }
            Object skin = trait(npc, "net.citizensnpcs.trait.SkinTrait");
            if (skin != null) {
                if (skinValue != null && !skinValue.isBlank()) {
                    invoke(skin, "setSkinPersistent", new Class<?>[]{String.class, String.class, String.class},
                            name, skinSignature == null ? "" : skinSignature, skinValue);
                } else if (skinName != null && !skinName.isBlank()) {
                    invoke(skin, "setSkinName", new Class<?>[]{String.class}, skinName);
                }
            }
            if (lookRange > 0) {
                Object look = trait(npc, "net.citizensnpcs.trait.LookClose");
                if (look != null) {
                    invoke(look, "lookClose", new Class<?>[]{boolean.class}, true);
                    if (!invoke(look, "setRange", new Class<?>[]{double.class}, lookRange)) {
                        invoke(look, "setRange", new Class<?>[]{int.class}, (int) Math.round(lookRange));
                    }
                }
            }
            return npc;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            log.warning("Could not create the Citizens NPC " + name + ": " + ex);
            return null;
        }
    }

    private void meta(Object npc, String enumName, String key, Object value) {
        try {
            Object store = npcClass.getMethod("data").invoke(npc);
            if (metadataEnum != null) {
                try {
                    @SuppressWarnings({"unchecked", "rawtypes"})
                    Object e = Enum.valueOf((Class) metadataEnum, enumName);
                    metaStoreClass.getMethod("setPersistent", metadataEnum, Object.class).invoke(store, e, value);
                    return;
                } catch (IllegalArgumentException | NoSuchMethodException ignored) {
                    // fall back to the string key
                }
            }
            metaStoreClass.getMethod("setPersistent", String.class, Object.class).invoke(store, key, value);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // an older Citizens without that setting
        }
    }

    private Object trait(Object npc, String name) {
        try {
            Class<?> t = cls(name);
            return npcClass.getMethod("getOrAddTrait", Class.class).invoke(npc, t);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return null;
        }
    }

    private static boolean invoke(Object target, String name, Class<?>[] types, Object... args) {
        try {
            Method m = target.getClass().getMethod(name, types);
            m.invoke(target, args);
            return true;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return false;
        }
    }

    boolean spawn(Object npc, Location at) {
        try {
            return Boolean.TRUE.equals(npcClass.getMethod("spawn", Location.class).invoke(npc, at));
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return false;
        }
    }

    boolean spawned(Object npc) {
        try {
            return Boolean.TRUE.equals(npcClass.getMethod("isSpawned").invoke(npc));
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return false;
        }
    }

    Entity entity(Object npc) {
        try {
            return (Entity) npcClass.getMethod("getEntity").invoke(npc);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return null;
        }
    }

    void destroy(Object npc) {
        try {
            npcClass.getMethod("destroy").invoke(npc);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Citizens already gone (shutdown order)
        }
    }
}
