package net.succ.succsquests.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * A picture on a chapter's map, like FTB Quests' chapter images. Position and size are in grid
 * units; order below 0 draws behind the quests. image is a texture ("ns:path", ".png" optional)
 * or an uploaded image ("succsquests:uploaded/name").
 *
 * @param click a quest id to open, or a link, when the picture is clicked (empty: nothing)
 * @param dev   only shown while editing
 */
public record ChapterImage(String id, String image, double x, double y, double width, double height, double rotation,
                           int order, int alpha, int color, String click, boolean dev) {
    public static final Codec<ChapterImage> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("id", "").xmap(s -> s.isEmpty() ? Ids.random() : s, s -> s).forGetter(ChapterImage::id),
            Codec.STRING.fieldOf("image").forGetter(ChapterImage::image),
            Codec.DOUBLE.optionalFieldOf("x", 0.0).forGetter(ChapterImage::x),
            Codec.DOUBLE.optionalFieldOf("y", 0.0).forGetter(ChapterImage::y),
            Codec.DOUBLE.optionalFieldOf("width", 1.0).forGetter(ChapterImage::width),
            Codec.DOUBLE.optionalFieldOf("height", 1.0).forGetter(ChapterImage::height),
            Codec.DOUBLE.optionalFieldOf("rotation", 0.0).forGetter(ChapterImage::rotation),
            Codec.INT.optionalFieldOf("order", 0).forGetter(ChapterImage::order),
            Codec.INT.optionalFieldOf("alpha", 255).forGetter(ChapterImage::alpha),
            Codec.INT.optionalFieldOf("color", 0xFFFFFF).forGetter(ChapterImage::color),
            Codec.STRING.optionalFieldOf("click", "").forGetter(ChapterImage::click),
            Codec.BOOL.optionalFieldOf("dev", false).forGetter(ChapterImage::dev)
    ).apply(i, ChapterImage::new));

    public ChapterImage at(double nx, double ny) {
        return new ChapterImage(id, image, nx, ny, width, height, rotation, order, alpha, color, click, dev);
    }

    public ChapterImage resized(double w, double h) {
        return new ChapterImage(id, image, x, y, w, h, rotation, order, alpha, color, click, dev);
    }

    public ChapterImage rotated(double r) {
        return new ChapterImage(id, image, x, y, width, height, r, order, alpha, color, click, dev);
    }

    public ChapterImage withOrder(int o) {
        return new ChapterImage(id, image, x, y, width, height, rotation, o, alpha, color, click, dev);
    }
}
