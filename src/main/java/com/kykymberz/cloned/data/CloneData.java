package com.kykymberz.cloned.data;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Прогресс каждого игрока. Лежит в файле data/cloned.dat внутри мира. */
public class CloneData extends SavedData {
    private static final SavedData.Factory<CloneData> FACTORY = new SavedData.Factory<>(CloneData::new, CloneData::load);

    private final Map<UUID, PlayerRecord> players = new HashMap<>();

    public static CloneData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "cloned");
    }

    public PlayerRecord record(UUID player) {
        setDirty();
        return players.computeIfAbsent(player, id -> new PlayerRecord());
    }

    private static CloneData load(CompoundTag tag, HolderLookup.Provider registries) {
        CloneData data = new CloneData();
        CompoundTag list = tag.getCompound("players");
        for (String key : list.getAllKeys()) {
            data.players.put(UUID.fromString(key), PlayerRecord.load(list.getCompound(key), registries));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag list = new CompoundTag();
        players.forEach((id, record) -> list.put(id.toString(), record.save()));
        tag.put("players", list);
        return tag;
    }
}
