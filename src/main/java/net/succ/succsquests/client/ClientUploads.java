package net.succ.succsquests.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import net.succ.succsquests.SuccsQuests;
import net.succ.succsquests.network.Payloads;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Client side of uploaded pictures: downloads them from the server when first needed and turns
 * them into textures, and uploads pictures dropped on the quest book in edit mode.
 */
public final class ClientUploads {
    private enum State { REQUESTED, READY, MISSING }

    public record Uploaded(boolean ok, String name, String message, int width, int height) {}

    private static final Map<String, State> states = new HashMap<>();
    private static final Map<String, ByteArrayOutputStream> incoming = new HashMap<>();
    private static final Map<String, Consumer<Uploaded>> waiting = new HashMap<>();
    private static final Map<String, int[]> uploadSizes = new HashMap<>();
    private static List<String> known = List.of();

    private ClientUploads() {}

    /** Ready to draw? The first call asks the server for the picture. */
    public static boolean ready(ResourceLocation texture) {
        String name = UploadedImages.nameOf(texture);
        State state = states.get(name);
        if (state == null) {
            states.put(name, State.REQUESTED);
            PacketDistributor.sendToServer(new Payloads.RequestImage(name));
            return false;
        }
        return state == State.READY;
    }

    /** "succsquests:uploaded/<name>" for every uploaded picture, for suggestions. */
    public static Collection<String> knownImages() {
        return known.stream().map(n -> SuccsQuests.MODID + ":uploaded/" + n).toList();
    }

    public static void onList(List<String> names) {
        known = List.copyOf(names);
    }

    public static void onChunk(String name, int index, int total, byte[] data) {
        if (total == 0) {
            states.put(name, State.MISSING);
            return;
        }
        if (index == 0) incoming.put(name, new ByteArrayOutputStream());
        ByteArrayOutputStream out = incoming.get(name);
        if (out == null) return;
        out.writeBytes(data);
        if (index < total - 1) return;
        incoming.remove(name);
        try {
            NativeImage image = NativeImage.read(new ByteArrayInputStream(out.toByteArray()));
            Minecraft.getInstance().getTextureManager().register(UploadedImages.texture(name), new DynamicTexture(image));
            states.put(name, State.READY);
        } catch (IOException e) {
            SuccsQuests.LOGGER.warn("Couldn't read uploaded picture {}", name, e);
            states.put(name, State.MISSING);
        }
    }

    /**
     * Turns what a drop gave us into a real file: on Wayland it can be a file:// link, URL-encoded,
     * or have a stray line ending.
     */
    static Path normalize(Path dropped) {
        String s = dropped.toString().strip();
        if (s.startsWith("file:")) {
            try {
                return Path.of(java.net.URI.create(s.replace(" ", "%20")));
            } catch (RuntimeException e) {
                s = java.net.URLDecoder.decode(s.replaceFirst("^file:(//)?", ""), java.nio.charset.StandardCharsets.UTF_8);
            }
        }
        return Path.of(s);
    }

    /** Sends a picture to the server; done gets the stored name (it may differ) or an error. */
    private static final java.util.regex.Pattern URL = java.util.regex.Pattern.compile("https?:/+[^\\s\"'<>]+");

    /**
     * Uploads something dropped on the book: a picture file, or a link to one (browsers and Discord
     * drop a link or an <img> tag, which is downloaded first). PNGs are sent as they are; JPEG, GIF
     * and BMP are turned into PNG.
     */
    public static void upload(Path dropped, Consumer<Uploaded> done) {
        String text = dropped.toString().strip();
        SuccsQuests.LOGGER.info("Uploading dropped {}", text.length() > 300 ? text.substring(0, 300) + "..." : text);
        if (!text.startsWith("file:")) {
            var m = URL.matcher(text);
            if (m.find()) {
                String url = m.group().replace("&amp;", "&").replaceFirst("^(https?):/+", "$1://");
                download(url, done);
                return;
            }
        }
        Path file = normalize(dropped);
        String fileName = file.getFileName() == null ? "image" : file.getFileName().toString();
        try {
            if (!Files.isRegularFile(file)) {
                done.accept(new Uploaded(false, fileName, "Couldn't find that file.", 0, 0));
                return;
            }
            if (Files.size(file) > 16L * 1024 * 1024) {
                done.accept(new Uploaded(false, fileName, "That picture is too big (4 MB at most).", 0, 0));
                return;
            }
            send(fileName, Files.readAllBytes(file), done);
        } catch (IOException e) {
            done.accept(new Uploaded(false, fileName, "Couldn't read that picture: " + e.getMessage(), 0, 0));
        }
    }

    /** Downloads a picture link in the background, then uploads it. */
    private static void download(String url, Consumer<Uploaded> done) {
        String path = url.replaceFirst("[?#].*$", "");
        String fileName = path.substring(path.lastIndexOf('/') + 1);
        if (fileName.isBlank()) fileName = "image";
        String name = fileName;
        java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try {
                var client = java.net.http.HttpClient.newBuilder().followRedirects(java.net.http.HttpClient.Redirect.NORMAL)
                        .connectTimeout(java.time.Duration.ofSeconds(10)).build();
                var request = java.net.http.HttpRequest.newBuilder(java.net.URI.create(url)).timeout(java.time.Duration.ofSeconds(20))
                        .header("User-Agent", "Minecraft quest book").GET().build();
                var response = client.send(request, java.net.http.HttpResponse.BodyHandlers.ofInputStream());
                if (response.statusCode() != 200) throw new IOException("the site answered " + response.statusCode());
                try (var in = response.body()) {
                    byte[] data = in.readNBytes(16 * 1024 * 1024 + 1);
                    if (data.length > 16 * 1024 * 1024) throw new IOException("it's too big");
                    return data;
                }
            } catch (IOException | InterruptedException | IllegalArgumentException e) {
                throw new java.util.concurrent.CompletionException(e);
            }
        }).whenComplete((data, error) -> Minecraft.getInstance().execute(() -> {
            if (error != null) {
                Throwable cause = error.getCause() != null ? error.getCause() : error;
                SuccsQuests.LOGGER.warn("Couldn't download dropped picture {}", url, cause);
                done.accept(new Uploaded(false, name, "Couldn't download that picture: " + cause.getMessage(), 0, 0));
            } else {
                send(name, data, done);
            }
        }));
    }

    /** Checks (and if needed converts to PNG) a picture and sends it to the server in pieces. */
    private static void send(String fileName, byte[] data, Consumer<Uploaded> done) {
        byte[] png = data;
        if (net.succ.succsquests.logic.ImageStore.pngSize(png) == null) {
            png = toPng(data);
            if (png == null) {
                done.accept(new Uploaded(false, fileName, "That isn't a picture this can read (PNG, JPEG, GIF or BMP).", 0, 0));
                return;
            }
        }
        // Too big: shrink it until it fits (2048 pixels, 4 MB)
        for (int max = 2048; max >= 256; max /= 2) {
            int[] size = net.succ.succsquests.logic.ImageStore.pngSize(png);
            if (png.length <= 4 * 1024 * 1024 && size[0] <= 2048 && size[1] <= 2048) break;
            byte[] smaller = shrink(png, Math.min(max, Math.max(size[0], size[1]) - 1));
            if (smaller == null) break;
            png = smaller;
        }
        if (png.length > 4 * 1024 * 1024) {
            done.accept(new Uploaded(false, fileName, "That picture is too big (4 MB at most).", 0, 0));
            return;
        }
        int w, h;
        try (NativeImage image = NativeImage.read(new ByteArrayInputStream(png))) {
            w = image.getWidth();
            h = image.getHeight();
        } catch (IOException e) {
            done.accept(new Uploaded(false, fileName, "Couldn't read that picture: " + e.getMessage(), 0, 0));
            return;
        }
        if (w > 2048 || h > 2048) {
            done.accept(new Uploaded(false, fileName, "Pictures can be at most 2048x2048 pixels (this is " + w + "x" + h + ").", 0, 0));
            return;
        }
        String name = fileName.replaceFirst("(?i)\\.(png|jpe?g|gif|bmp|webp)$", "");
        waiting.put(name, done);
        uploadSizes.put(name, new int[]{w, h});
        int chunk = 30_000, total = Math.max(1, (png.length + chunk - 1) / chunk);
        for (int i = 0; i < total; i++) {
            PacketDistributor.sendToServer(new Payloads.UploadChunk(name, i, total,
                    Arrays.copyOfRange(png, i * chunk, Math.min(png.length, (i + 1) * chunk))));
        }
    }

    /** The picture scaled so its longer side is at most max pixels, as PNG. */
    @org.jetbrains.annotations.Nullable
    private static byte[] shrink(byte[] png, int max) {
        try {
            java.awt.image.BufferedImage image = javax.imageio.ImageIO.read(new ByteArrayInputStream(png));
            if (image == null) return null;
            double scale = (double) max / Math.max(image.getWidth(), image.getHeight());
            int w = Math.max(1, (int) Math.round(image.getWidth() * scale)), h = Math.max(1, (int) Math.round(image.getHeight() * scale));
            java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics2D g = out.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(image, 0, 0, w, h, null);
            g.dispose();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            javax.imageio.ImageIO.write(out, "png", bytes);
            return bytes.toByteArray();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    @org.jetbrains.annotations.Nullable
    private static byte[] toPng(byte[] data) {
        try {
            java.awt.image.BufferedImage image = javax.imageio.ImageIO.read(new ByteArrayInputStream(data));
            if (image == null) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            javax.imageio.ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    public static void onResult(String name, boolean ok, String message) {
        // The server may have renamed it; match the upload that's waiting (one at a time per name)
        String key = waiting.containsKey(name) ? name : waiting.keySet().stream().filter(name::startsWith).findFirst()
                .orElse(waiting.keySet().stream().findFirst().orElse(null));
        if (key == null) return;
        Consumer<Uploaded> done = waiting.remove(key);
        int[] size = uploadSizes.remove(key);
        if (ok) states.remove(name); // download it fresh, in case it replaced an older one
        done.accept(new Uploaded(ok, name, message, size == null ? 1 : size[0], size == null ? 1 : size[1]));
    }

    /** Forget everything when leaving a server. */
    public static void clear() {
        var textures = Minecraft.getInstance().getTextureManager();
        for (var e : new ArrayList<>(states.entrySet())) {
            if (e.getValue() == State.READY) textures.release(UploadedImages.texture(e.getKey()));
        }
        states.clear();
        incoming.clear();
        waiting.clear();
        known = List.of();
    }
}
