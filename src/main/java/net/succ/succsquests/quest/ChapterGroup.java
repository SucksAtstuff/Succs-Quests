package net.succ.succsquests.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** A heading in the chapter list that chapters can belong to (FTB Quests' chapter groups). */
public record ChapterGroup(String id, String title) {
    public static final Codec<ChapterGroup> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(ChapterGroup::id),
            Codec.STRING.optionalFieldOf("title", "").forGetter(ChapterGroup::title)
    ).apply(i, ChapterGroup::new));
}
