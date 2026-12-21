package net.succ.succsquests.logic;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.succ.succsquests.SuccsQuests;

import java.lang.reflect.Method;

/**
 * Game stages. With KubeJS installed, its stages are used (so scripts see them, and its events
 * fire); without it, a stage is a vanilla player tag (see /tag), which is what KubeJS stores too.
 */
public final class Stages {
    private static final boolean KUBEJS = ModList.get() != null && ModList.get().isLoaded("kubejs");
    private static Method getStages, has, add, remove, getAll;
    private static boolean broken;

    private Stages() {}

    private static Object kube(ServerPlayer player) {
        if (!KUBEJS || broken) return null;
        try {
            if (getStages == null) {
                getStages = player.getClass().getMethod("kjs$getStages");
                Class<?> stages = Class.forName("dev.latvian.mods.kubejs.stages.Stages");
                has = stages.getMethod("has", String.class);
                add = stages.getMethod("add", String.class);
                remove = stages.getMethod("remove", String.class);
                getAll = stages.getMethod("getAll");
            }
            return getStages.invoke(player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            SuccsQuests.LOGGER.warn("Couldn't use KubeJS stages, using player tags instead", e);
            broken = true;
            return null;
        }
    }

    public static boolean has(ServerPlayer player, String stage) {
        Object s = kube(player);
        if (s != null) {
            try {
                return (boolean) has.invoke(s, stage);
            } catch (ReflectiveOperationException e) {
                broken = true;
            }
        }
        return player.getTags().contains(stage);
    }

    /** All of the player's stages. */
    public static java.util.Set<String> all(ServerPlayer player) {
        Object s = kube(player);
        if (s != null) {
            try {
                if (getAll.invoke(s) instanceof java.util.Collection<?> c) {
                    java.util.Set<String> out = new java.util.HashSet<>();
                    for (Object o : c) out.add(String.valueOf(o));
                    return out;
                }
            } catch (ReflectiveOperationException e) {
                broken = true;
            }
        }
        return java.util.Set.copyOf(player.getTags());
    }

    public static void set(ServerPlayer player, String stage, boolean on) {
        Object s = kube(player);
        if (s != null) {
            try {
                (on ? add : remove).invoke(s, stage);
                return;
            } catch (ReflectiveOperationException e) {
                broken = true;
            }
        }
        if (on) player.addTag(stage);
        else player.removeTag(stage);
    }
}
