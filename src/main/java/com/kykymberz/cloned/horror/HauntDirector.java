package com.kykymberz.cloned.horror;

import com.kykymberz.cloned.CloneManager;
import com.kykymberz.cloned.ClonedConfig;
import com.kykymberz.cloned.data.PlayerRecord;
import com.kykymberz.cloned.entity.CloneEntity;
import com.kykymberz.cloned.voice.VoiceMimic;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/** Выбирает, чем напугать игрока после исчезновения клона. */
public final class HauntDirector {
    public enum Event {
        BLOCKS(25), STRUCTURE(14), SOUND(28), STARE(16), BEHIND(8), CHASE(5), VOICE(8), CHAT(8);

        private final int weight;

        Event(int weight) {
            this.weight = weight;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private HauntDirector() {}

    public static void tick(ServerPlayer player, PlayerRecord record) {
        if (--record.nextEventIn > 0 || !player.isAlive() || player.isSpectator()) {
            return;
        }
        RandomSource random = player.getRandom();
        int min = ClonedConfig.MIN_EVENT_SECONDS.get();
        int max = Math.max(min, ClonedConfig.MAX_EVENT_SECONDS.get());
        record.nextEventIn = (min + random.nextInt(max - min + 1)) * 20;
        // если событию сейчас негде случиться, пробуем другое
        for (int i = 0; i < 5; i++) {
            if (run(roll(random), player, record)) {
                return;
            }
        }
    }

    private static Event roll(RandomSource random) {
        int total = 0;
        for (Event event : Event.values()) {
            total += event.weight;
        }
        int value = random.nextInt(total);
        for (Event event : Event.values()) {
            value -= event.weight;
            if (value < 0) {
                return event;
            }
        }
        return Event.SOUND;
    }

    /** Возвращает true, если событие произошло. */
    public static boolean run(Event event, ServerPlayer player, PlayerRecord record) {
        ServerLevel level = player.serverLevel();
        return switch (event) {
            case BLOCKS -> ClonedConfig.PHANTOM_BLOCKS.get() && StrangeBuilder.phantomBlocks(level, player, record);
            case STRUCTURE -> ClonedConfig.STRUCTURES.get() && StrangeBuilder.structure(level, player, record);
            case SOUND -> surfaceCaveSound(level, player);
            case STARE -> stalk(level, player, CloneEntity.Mode.STARE, 24, 44);
            case BEHIND -> standBehind(level, player);
            case CHASE -> stalk(level, player, CloneEntity.Mode.CHASE, 18, 28);
            case VOICE -> VoiceMimic.INSTANCE.echoOldPhrase(player);
            case CHAT -> CloneManager.INSTANCE.sendOldMessage(player, record);
        };
    }

    /** Пещерные звуки, но только под открытым небом. */
    private static boolean surfaceCaveSound(ServerLevel level, ServerPlayer player) {
        if (!level.canSeeSky(player.blockPosition().above())) {
            return false;
        }
        RandomSource random = player.getRandom();
        double angle = random.nextDouble() * Math.PI * 2.0;
        player.connection.send(new ClientboundSoundPacket(
                SoundEvents.AMBIENT_CAVE, SoundSource.AMBIENT,
                player.getX() + Math.cos(angle) * 10.0, player.getEyeY(), player.getZ() + Math.sin(angle) * 10.0,
                2.0F, 0.6F + random.nextFloat() * 0.4F, random.nextLong()));
        return true;
    }

    private static boolean stalk(ServerLevel level, ServerPlayer player, CloneEntity.Mode mode, int min, int max) {
        if (!ClonedConfig.STALKER.get()) {
            return false;
        }
        BlockPos pos = Places.find(level, player.blockPosition(), min, max, player.getRandom(), 20);
        if (pos == null || !CloneManager.INSTANCE.spawnStalker(player, mode, Vec3.atBottomCenterOf(pos))) {
            return false;
        }
        if (mode == CloneEntity.Mode.CHASE) {
            player.playNotifySound(SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 1.0F, 0.5F);
        }
        return true;
    }

    private static boolean standBehind(ServerLevel level, ServerPlayer player) {
        if (!ClonedConfig.STALKER.get()) {
            return false;
        }
        Vec3 view = player.getViewVector(1.0F);
        Vec3 flat = new Vec3(view.x, 0.0, view.z);
        if (flat.lengthSqr() < 0.01) {
            return false;
        }
        Vec3 target = player.position().subtract(flat.normalize().scale(3.0));
        for (int dy = 1; dy >= -1; dy--) {
            BlockPos pos = BlockPos.containing(target.x, target.y + dy, target.z);
            if (Places.canStand(level, pos)) {
                return CloneManager.INSTANCE.spawnStalker(player, CloneEntity.Mode.BEHIND, Vec3.atBottomCenterOf(pos));
            }
        }
        return false;
    }
}
