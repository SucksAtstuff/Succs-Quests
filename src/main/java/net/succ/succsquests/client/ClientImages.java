package net.succ.succsquests.client;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Pictures used in quest descriptions and on chapter maps. A picture is a texture from a mod or
 * resource pack ("ns:textures/x.png", or FTB's short form "ns:item/x"), or an image uploaded in
 * game ("succsquests:uploaded/name"), which is downloaded from the server when first needed.
 */
public final class ClientImages {
    private static final Map<ResourceLocation, Boolean> EXISTS = new HashMap<>();

    private ClientImages() {}

    /** The texture for an image path, or null if it isn't a valid path. */
    @Nullable
    public static ResourceLocation resolve(String path) {
        if (path == null || path.isBlank()) return null;
        String p = path.trim();
        if (!p.contains(":")) p = "minecraft:" + p;
        if (!p.endsWith(".png")) p = p.replaceFirst(":", ":textures/") + ".png";
        return ResourceLocation.tryParse(p);
    }

    /** Whether the texture can be drawn now. Uploaded images are requested from the server the first time. */
    public static boolean available(ResourceLocation texture) {
        if (UploadedImages.isUploaded(texture)) return UploadedImages.ready(texture);
        return EXISTS.computeIfAbsent(texture, rl -> Minecraft.getInstance().getResourceManager().getResource(rl).isPresent());
    }

    public static void clear() {
        EXISTS.clear();
    }
}
