package net.succ.succsquests.client.edit;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.succ.succsquests.quest.Quest;
import org.jetbrains.annotations.Nullable;

/** Copies a quest with fresh ids for it and all its tasks and rewards (progress is stored by id). */
public final class Copies {
    private Copies() {}

    @Nullable
    public static Quest withNewIds(Quest quest, HolderLookup.Provider registries) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        JsonElement json = Quest.CODEC.encodeStart(ops, quest).result().orElse(null);
        if (json == null || !json.isJsonObject()) return null;
        JsonObject o = json.getAsJsonObject();
        o.remove("id");
        for (String list : new String[]{"tasks", "rewards"}) {
            if (o.has(list)) o.getAsJsonArray(list).forEach(e -> e.getAsJsonObject().remove("id"));
        }
        // Decoding generates new ids for everything that has none
        return Quest.CODEC.parse(ops, o).result().orElse(null);
    }
}
