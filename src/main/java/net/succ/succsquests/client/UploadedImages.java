package net.succ.succsquests.client;

import net.minecraft.resources.ResourceLocation;
import net.succ.succsquests.SuccsQuests;

/** Images uploaded in game. Filled in by the upload/download code (see ClientUploads). */
public final class UploadedImages {
    private UploadedImages() {}

    /** succsquests:textures/uploaded/<name>.png */
    public static boolean isUploaded(ResourceLocation texture) {
        return texture.getNamespace().equals(SuccsQuests.MODID) && texture.getPath().startsWith("textures/uploaded/");
    }

    public static String nameOf(ResourceLocation texture) {
        return texture.getPath().substring("textures/uploaded/".length()).replaceFirst("\\.png$", "");
    }

    public static ResourceLocation texture(String name) {
        return SuccsQuests.id("textures/uploaded/" + name + ".png");
    }

    public static boolean ready(ResourceLocation texture) {
        return ClientUploads.ready(texture);
    }
}
