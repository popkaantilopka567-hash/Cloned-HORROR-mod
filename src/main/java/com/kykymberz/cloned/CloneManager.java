package com.kykymberz.cloned;

import com.kykymberz.cloned.data.CloneData;
import com.kykymberz.cloned.data.Phase;
import com.kykymberz.cloned.data.PlayerRecord;
import com.kykymberz.cloned.entity.CloneEntity;
import com.kykymberz.cloned.horror.HauntDirector;
import com.kykymberz.cloned.horror.Places;
import com.kykymberz.cloned.horror.TextCorruptor;
import com.kykymberz.cloned.voice.VoiceMimic;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

/** Следит за фазами, создаёт клона и повторяет сообщения. Всё здесь выполняется в потоке сервера. */
public final class CloneManager {
    public static final CloneManager INSTANCE = new CloneManager();

    private record Task(long time, Runnable action) {}

    private final Map<UUID, CloneEntity> companions = new HashMap<>();
    private final Map<UUID, CloneEntity> stalkers = new HashMap<>();
    /** Добавлять можно из любого потока. */
    private final Queue<Task> incoming = new ConcurrentLinkedQueue<>();
    private final List<Task> waiting = new ArrayList<>();
    private volatile long time;

    private CloneManager() {}

    /** Выполнить действие в потоке сервера через указанное число тиков. */
    public void later(int ticks, Runnable action) {
        incoming.add(new Task(time + ticks, action));
    }

    // ------------------------------------------------------------------- тики

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        time++;
        runTasks();
        MinecraftServer server = event.getServer();
        CloneData data = CloneData.get(server);
        for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
            tickPlayer(server, player, data.record(player.getUUID()));
        }
        VoiceMimic.INSTANCE.tick();
    }

    private void runTasks() {
        for (Task task = incoming.poll(); task != null; task = incoming.poll()) {
            waiting.add(task);
        }
        List<Task> ready = new ArrayList<>();
        for (Iterator<Task> it = waiting.iterator(); it.hasNext(); ) {
            Task task = it.next();
            if (task.time() <= time) {
                ready.add(task);
                it.remove();
            }
        }
        for (Task task : ready) {
            task.action().run();
        }
    }

    private void tickPlayer(MinecraftServer server, ServerPlayer player, PlayerRecord record) {
        record.chooseSpotsTime(player.getRandom());
        record.ticksInPhase += elapsedTime(server, record);
        if (record.isPhaseOver()) {
            changePhase(player, record, Phase.values()[record.phase.ordinal() + 1]);
        }
        VoiceMimic.INSTANCE.setPhase(player.getUUID(), record.phase);

        if (record.phase.hasCompanion()) {
            if (time % 20 == 0) {
                keepCompanion(player, record);
            }
        } else if (record.phase == Phase.HAUNT) {
            HauntDirector.tick(player, record);
        }
    }

    /** Обычно 1 тик; после сна — сразу вся пропущенная ночь. */
    private static long elapsedTime(MinecraftServer server, PlayerRecord record) {
        long now = server.overworld().getDayTime();
        long delta = record.lastDayTime < 0 ? 1 : now - record.lastDayTime;
        record.lastDayTime = now;
        return delta < 1 || delta > PlayerRecord.DAY ? 1 : delta;
    }

    // ------------------------------------------------------------------- фазы

    public void changePhase(ServerPlayer player, PlayerRecord record, Phase phase) {
        Phase old = record.phase;
        record.setPhase(phase);
        record.chooseSpotsTime(player.getRandom());
        VoiceMimic.INSTANCE.setPhase(player.getUUID(), phase);

        if (phase == Phase.SPOTS && old == Phase.NORMAL) {
            player.playNotifySound(SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 0.7F, 0.7F);
        }
        if (!phase.hasCompanion()) {
            CloneEntity clone = companions.remove(player.getUUID());
            if (clone != null && !clone.isRemoved() && clone.level() instanceof ServerLevel level) {
                clone.vanish(level);
            }
            if (old.hasCompanion()) {
                announce(player, "multiplayer.player.left");
                player.playNotifySound(SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 1.0F, 0.5F);
                record.introduced = false;
            }
        }
        if (phase != Phase.HAUNT) {
            CloneEntity stalker = stalkers.remove(player.getUUID());
            if (stalker != null) {
                stalker.discard();
            }
        }
    }

    private void announce(ServerPlayer player, String key) {
        Component message = Component.translatable(key, CloneEntity.nameOf(player)).withStyle(ChatFormatting.YELLOW);
        player.server.getPlayerList().broadcastSystemMessage(message, false);
    }

    // ------------------------------------------------------------------- клон

    private void keepCompanion(ServerPlayer player, PlayerRecord record) {
        CloneEntity clone = companions.get(player.getUUID());
        if (clone == null || clone.isRemoved() || clone.level() != player.level()) {
            if (clone != null) {
                clone.discard();
                companions.remove(player.getUUID());
            }
            // даём игроку осмотреться после входа
            if (player.isSpectator() || !player.isAlive() || player.tickCount < 100) {
                return;
            }
            ServerLevel level = player.serverLevel();
            BlockPos pos = Places.find(level, player.blockPosition(), 4, 10, player.getRandom(), 16);
            if (pos == null) {
                return;
            }
            clone = CloneEntity.spawn(level, player, CloneEntity.Mode.COMPANION, Vec3.atBottomCenterOf(pos));
            if (clone == null) {
                return;
            }
            companions.put(player.getUUID(), clone);
            if (!record.introduced) {
                record.introduced = true;
                announce(player, "multiplayer.player.joined");
            }
        }
        clone.setSpots(record.spotStage());
    }

    @Nullable
    public CloneEntity getCompanion(UUID player) {
        CloneEntity clone = companions.get(player);
        return clone == null || clone.isRemoved() ? null : clone;
    }

    public boolean spawnStalker(ServerPlayer player, CloneEntity.Mode mode, Vec3 pos) {
        CloneEntity current = stalkers.get(player.getUUID());
        if (current != null && !current.isRemoved()) {
            return false;
        }
        CloneEntity stalker = CloneEntity.spawn(player.serverLevel(), player, mode, pos);
        if (stalker == null) {
            return false;
        }
        stalkers.put(player.getUUID(), stalker);
        return true;
    }

    // -------------------------------------------------------------------- чат

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onChat(ServerChatEvent event) {
        ServerPlayer player = event.getPlayer();
        String text = event.getRawText();
        player.server.execute(() -> repeatMessage(player, text));
    }

    private void repeatMessage(ServerPlayer player, String text) {
        if (!ClonedConfig.COPY_CHAT.get() || text.isBlank()) {
            return;
        }
        PlayerRecord record = CloneData.get(player.server).record(player.getUUID());
        RandomSource random = player.getRandom();
        switch (record.phase) {
            case NORMAL, SPOTS -> {
                record.rememberMessage(text);
                later(20 + random.nextInt(30), () -> {
                    // клон мог исчезнуть, пока «печатал»
                    if (record.phase.hasCompanion()) {
                        say(player, CloneEntity.nameOf(player), Component.literal(text));
                    }
                });
            }
            case GONE -> { }
            case HAUNT -> {
                record.rememberMessage(text);
                later(40 + random.nextInt(120), () -> sayCorrupted(player, text));
            }
        }
    }

    public boolean sendOldMessage(ServerPlayer player, PlayerRecord record) {
        List<String> messages = record.messages();
        if (!ClonedConfig.COPY_CHAT.get() || messages.isEmpty()) {
            return false;
        }
        sayCorrupted(player, messages.get(player.getRandom().nextInt(messages.size())));
        return true;
    }

    private void sayCorrupted(ServerPlayer player, String text) {
        RandomSource random = player.getRandom();
        say(player, TextCorruptor.corruptName(player.getGameProfile().getName(), random), TextCorruptor.corrupt(text, random));
    }

    private static void say(ServerPlayer player, Component name, Component text) {
        player.server.getPlayerList().broadcastSystemMessage(Component.translatable("chat.type.text", name, text), false);
    }

    // ------------------------------------------------------------ прочие события

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onBlockPlaced(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockState state = event.getPlacedBlock();
        // без сундуков, дверей и ценных блоков, чтобы не получилось дюпа
        if (state.hasBlockEntity() || state.is(BlockTags.BEACON_BASE_BLOCKS) || !state.isCollisionShapeFullBlock(level, event.getPos())) {
            return;
        }
        CloneData.get(player.server).record(player.getUUID()).rememberBlock(state);
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        CloneEntity companion = companions.remove(id);
        if (companion != null) {
            companion.discard();
        }
        CloneEntity stalker = stalkers.remove(id);
        if (stalker != null) {
            stalker.discard();
        }
        if (event.getEntity() instanceof ServerPlayer player) {
            CloneData.get(player.server).record(id).lastDayTime = -1;
        }
        VoiceMimic.INSTANCE.forget(id);
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        companions.clear();
        stalkers.clear();
        incoming.clear();
        waiting.clear();
        VoiceMimic.INSTANCE.clear();
    }
}
