package com.kykymberz.cloned.data;

import com.kykymberz.cloned.ClonedConfig;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/** Всё, что клон знает об одном игроке. */
public class PlayerRecord {
    public static final int DAY = 24000;
    public static final int SPOT_STAGES = 4;
    private static final int MAX_BLOCKS = 64;
    private static final int MAX_MESSAGES = 40;

    public Phase phase = Phase.NORMAL;
    public long ticksInPhase;
    /** Через сколько тиков появятся пятна; -1 — ещё не выбрано. */
    public long spotsAfter = -1;
    public boolean introduced;
    public int nextEventIn = 600;
    /** Только в памяти: прошлое значение времени мира, чтобы учитывать пропуск ночи во сне. */
    public long lastDayTime = -1;

    private final List<BlockState> blocks = new ArrayList<>();
    private final List<String> messages = new ArrayList<>();

    public void setPhase(Phase newPhase) {
        phase = newPhase;
        ticksInPhase = 0;
        if (newPhase == Phase.NORMAL) {
            spotsAfter = -1;
        }
        if (newPhase == Phase.HAUNT) {
            nextEventIn = 400;
        }
    }

    public void chooseSpotsTime(RandomSource random) {
        if (spotsAfter < 0) {
            double min = ClonedConfig.MIN_DAYS_BEFORE_SPOTS.get();
            double max = Math.max(min, ClonedConfig.MAX_DAYS_BEFORE_SPOTS.get());
            spotsAfter = (long) ((min + random.nextDouble() * (max - min)) * DAY);
        }
    }

    /** Текущая фаза закончилась? */
    public boolean isPhaseOver() {
        return switch (phase) {
            case NORMAL -> spotsAfter >= 0 && ticksInPhase >= spotsAfter;
            case SPOTS -> ticksInPhase >= ClonedConfig.DAYS_WITH_SPOTS.get() * DAY;
            case GONE -> ticksInPhase >= ClonedConfig.QUIET_DAYS.get() * DAY;
            case HAUNT -> false;
        };
    }

    /** 0 — пятен нет, 4 — клон почти полностью чёрный. */
    public int spotStage() {
        if (phase != Phase.SPOTS) {
            return 0;
        }
        double total = Math.max(1.0, ClonedConfig.DAYS_WITH_SPOTS.get() * DAY);
        return Mth.clamp(1 + (int) (ticksInPhase / total * SPOT_STAGES), 1, SPOT_STAGES);
    }

    public void rememberBlock(BlockState state) {
        blocks.add(state);
        if (blocks.size() > MAX_BLOCKS) {
            blocks.remove(0);
        }
    }

    public void rememberMessage(String message) {
        messages.add(message);
        if (messages.size() > MAX_MESSAGES) {
            messages.remove(0);
        }
    }

    public List<BlockState> blocks() {
        return blocks;
    }

    public List<String> messages() {
        return messages;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("phase", phase.key());
        tag.putLong("ticks", ticksInPhase);
        tag.putLong("spotsAfter", spotsAfter);
        tag.putBoolean("introduced", introduced);
        tag.putInt("nextEvent", nextEventIn);
        ListTag blockList = new ListTag();
        for (BlockState state : blocks) {
            blockList.add(NbtUtils.writeBlockState(state));
        }
        tag.put("blocks", blockList);
        ListTag messageList = new ListTag();
        for (String message : messages) {
            messageList.add(StringTag.valueOf(message));
        }
        tag.put("messages", messageList);
        return tag;
    }

    public static PlayerRecord load(CompoundTag tag, HolderLookup.Provider registries) {
        PlayerRecord record = new PlayerRecord();
        record.phase = Phase.byKey(tag.getString("phase"));
        record.ticksInPhase = tag.getLong("ticks");
        record.spotsAfter = tag.getLong("spotsAfter");
        record.introduced = tag.getBoolean("introduced");
        record.nextEventIn = tag.getInt("nextEvent");
        ListTag blockList = tag.getList("blocks", Tag.TAG_COMPOUND);
        for (int i = 0; i < blockList.size(); i++) {
            BlockState state = NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), blockList.getCompound(i));
            if (!state.isAir()) {
                record.blocks.add(state);
            }
        }
        ListTag messageList = tag.getList("messages", Tag.TAG_STRING);
        for (int i = 0; i < messageList.size(); i++) {
            record.messages.add(messageList.getString(i));
        }
        return record;
    }
}
