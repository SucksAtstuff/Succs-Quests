package net.succ.succsquests.logic;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.succ.succsquests.SuccsQuests;
import net.succ.succsquests.data.QuestFiles;
import net.succ.succsquests.network.Payloads;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Pictures uploaded in game, stored in config/succsquests/images/<name>.png (so a modpack ships them
 * with its quests) and sent to players when their client needs one. Only ops can upload.
 */
public final class ImageStore {
    public static final int MAX_BYTES = 4 * 1024 * 1024;
    public static final int MAX_SIZE = 2048;
    /** Client -> server pieces (servers accept about 32 KB per packet). */
    public static final int UPLOAD_CHUNK = 30_000;
    private static final int DOWNLOAD_CHUNK = 500_000;
    private static final Map<UUID, ByteArrayOutputStream> uploads = new HashMap<>();

    private ImageStore() {}

    public static Path dir() {
        return QuestFiles.dir().resolve("images");
    }

    /** Lowercase letters, digits, _ and -, at most 40 characters. */
    public static String cleanName(String name) {
        String n = name.toLowerCase(Locale.ROOT).replaceFirst("\\.png$", "").replaceAll("[^a-z0-9_\\-]", "_");
        if (n.length() > 40) n = n.substring(0, 40);
        return n.isEmpty() ? "image" : n;
    }

    public static List<String> names() {
        if (!Files.isDirectory(dir())) return List.of();
        try (Stream<Path> files = Files.list(dir())) {
            return files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".png")).map(n -> n.substring(0, n.length() - 4)).sorted().toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    public static void upload(ServerPlayer player, String name, int index, int total, byte[] data) {
        if (!player.hasPermissions(2)) {
            reply(player, name, false, "Only ops can upload pictures.");
            return;
        }
        if (index == 0) uploads.put(player.getUUID(), new ByteArrayOutputStream());
        ByteArrayOutputStream out = uploads.get(player.getUUID());
        if (out == null || total <= 0 || total > MAX_BYTES / UPLOAD_CHUNK + 2) return;
        out.writeBytes(data);
        if (out.size() > MAX_BYTES) {
            uploads.remove(player.getUUID());
            reply(player, name, false, "That picture is too big (4 MB at most).");
            return;
        }
        if (index < total - 1) return;
        uploads.remove(player.getUUID());
        byte[] png = out.toByteArray();
        int[] size = pngSize(png);
        if (size == null) {
            reply(player, name, false, "That file isn't a PNG picture.");
            return;
        }
        if (size[0] > MAX_SIZE || size[1] > MAX_SIZE || size[0] <= 0 || size[1] <= 0) {
            reply(player, name, false, "Pictures can be at most " + MAX_SIZE + "x" + MAX_SIZE + " pixels.");
            return;
        }
        try {
            Files.createDirectories(dir());
            String clean = cleanName(name);
            String unique = clean;
            // Same name, different picture: add a number
            for (int n = 2; Files.exists(dir().resolve(unique + ".png")) && !Arrays.equals(Files.readAllBytes(dir().resolve(unique + ".png")), png); n++) {
                unique = clean + "_" + n;
            }
            Files.write(dir().resolve(unique + ".png"), png);
            reply(player, unique, true, "");
            sendList(player.server.getPlayerList().getPlayers());
        } catch (IOException e) {
            SuccsQuests.LOGGER.error("Couldn't save an uploaded picture", e);
            reply(player, name, false, "Couldn't save the picture: " + e.getMessage());
        }
    }

    /** Sends a stored picture to a player, in pieces; total 0 means it doesn't exist. */
    public static void send(ServerPlayer player, String name) {
        Path file = dir().resolve(cleanName(name) + ".png");
        if (!net.succ.succsquests.network.Network.canSend(player, Payloads.ImageChunk.TYPE)) return;
        try {
            byte[] png = Files.exists(file) ? Files.readAllBytes(file) : new byte[0];
            int total = (png.length + DOWNLOAD_CHUNK - 1) / DOWNLOAD_CHUNK;
            if (total == 0) {
                PacketDistributor.sendToPlayer(player, new Payloads.ImageChunk(name, 0, 0, new byte[0]));
                return;
            }
            for (int i = 0; i < total; i++) {
                byte[] part = Arrays.copyOfRange(png, i * DOWNLOAD_CHUNK, Math.min(png.length, (i + 1) * DOWNLOAD_CHUNK));
                PacketDistributor.sendToPlayer(player, new Payloads.ImageChunk(name, i, total, part));
            }
        } catch (IOException e) {
            SuccsQuests.LOGGER.error("Couldn't read picture {}", file, e);
        }
    }

    public static void sendList(List<ServerPlayer> players) {
        List<String> names = names();
        for (ServerPlayer p : players) {
            if (net.succ.succsquests.network.Network.canSend(p, Payloads.ImageList.TYPE)) PacketDistributor.sendToPlayer(p, new Payloads.ImageList(names));
        }
    }

    public static void forget(UUID player) {
        uploads.remove(player);
    }

    private static void reply(ServerPlayer player, String name, boolean ok, String message) {
        if (net.succ.succsquests.network.Network.canSend(player, Payloads.UploadResult.TYPE)) PacketDistributor.sendToPlayer(player, new Payloads.UploadResult(name, ok, message));
        else if (!ok) player.sendSystemMessage(Component.literal(message).withStyle(ChatFormatting.RED));
    }

    /** Width and height from a PNG's header, or null if it isn't a PNG. */
    public static int[] pngSize(byte[] b) {
        byte[] sig = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
        if (b.length < 24) return null;
        for (int i = 0; i < 8; i++) if (b[i] != sig[i]) return null;
        if (b[12] != 'I' || b[13] != 'H' || b[14] != 'D' || b[15] != 'R') return null;
        int w = ((b[16] & 255) << 24) | ((b[17] & 255) << 16) | ((b[18] & 255) << 8) | (b[19] & 255);
        int h = ((b[20] & 255) << 24) | ((b[21] & 255) << 16) | ((b[22] & 255) << 8) | (b[23] & 255);
        return new int[]{w, h};
    }
}
