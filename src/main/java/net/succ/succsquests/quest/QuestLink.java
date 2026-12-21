package net.succ.succsquests.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Optional;

/** A quest from another chapter shown on this chapter's map too (FTB Quests' quest links). */
public record QuestLink(String id, String quest, double x, double y, double size, Optional<Quest.Shape> shape) {
    public static final Codec<QuestLink> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("id", "").xmap(s -> s.isEmpty() ? Ids.random() : s, s -> s).forGetter(QuestLink::id),
            Codec.STRING.fieldOf("quest").forGetter(QuestLink::quest),
            Codec.DOUBLE.optionalFieldOf("x", 0.0).forGetter(QuestLink::x),
            Codec.DOUBLE.optionalFieldOf("y", 0.0).forGetter(QuestLink::y),
            Codec.DOUBLE.optionalFieldOf("size", 1.0).forGetter(QuestLink::size),
            Quest.Shape.CODEC.optionalFieldOf("shape").forGetter(QuestLink::shape)
    ).apply(i, QuestLink::new));

    public QuestLink at(double nx, double ny) {
        return new QuestLink(id, quest, nx, ny, size, shape);
    }
}
