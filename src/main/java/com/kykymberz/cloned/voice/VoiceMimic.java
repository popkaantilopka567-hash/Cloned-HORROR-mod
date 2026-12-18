package com.kykymberz.cloned.voice;

import com.kykymberz.cloned.CloneManager;
import com.kykymberz.cloned.Cloned;
import com.kykymberz.cloned.ClonedConfig;
import com.kykymberz.cloned.data.Phase;
import com.kykymberz.cloned.entity.CloneEntity;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.audiochannel.AudioChannel;
import de.maxhenkel.voicechat.api.audiochannel.EntityAudioChannel;
import de.maxhenkel.voicechat.api.audiochannel.LocationalAudioChannel;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;
import de.maxhenkel.voicechat.api.opus.OpusEncoderMode;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Запоминает фразы игрока и проигрывает их его же голосом.
 * Записи живут только в памяти сервера: на диск и в сеть, кроме самого голосового чата, они не попадают.
 */
public final class VoiceMimic {
    public static final VoiceMimic INSTANCE = new VoiceMimic();

    private static final long SILENCE_MS = 500;
    /** Сколько раз фраза ждёт своей очереди (раз в 5 тиков), прежде чем клон её забудет. */
    private static final int MAX_WAITS = 240;

    private final Map<UUID, PhraseRecorder> recorders = new ConcurrentHashMap<>();
    @Nullable
    private volatile VoicechatServerApi api;

    private VoiceMimic() {}

    void setApi(@Nullable VoicechatServerApi api) {
        this.api = api;
        if (api == null) {
            clear();
        }
    }

    public void setPhase(UUID player, Phase phase) {
        recorders.computeIfAbsent(player, id -> new PhraseRecorder()).phase = phase;
    }

    public void forget(UUID player) {
        PhraseRecorder recorder = recorders.remove(player);
        if (recorder != null) {
            recorder.close();
        }
    }

    public void clear() {
        List.copyOf(recorders.keySet()).forEach(this::forget);
    }

    // ----------------------------------------------------------------- запись

    /** Вызывается из потока голосового чата. */
    void onMicrophone(MicrophonePacketEvent event) {
        VoicechatConnection sender = event.getSenderConnection();
        VoicechatServerApi voice = api;
        if (sender == null || voice == null || !ClonedConfig.COPY_VOICE.get()) {
            return;
        }
        UUID id = sender.getPlayer().getUuid();
        PhraseRecorder recorder = recorders.get(id);
        if (recorder == null || recorder.phase == Phase.GONE) {
            return;
        }
        byte[] data = event.getPacket().getOpusEncodedData();
        if (data == null || data.length == 0) {
            // пустой пакет означает, что игрок отпустил кнопку
            finishPhrase(id, recorder);
            return;
        }
        synchronized (recorder) {
            if (!recorder.hasDecoder()) {
                recorder.setDecoder(voice.createDecoder());
            }
            int maxFrames = ClonedConfig.MAX_PHRASE_SECONDS.get() * AudioEffects.SAMPLE_RATE / AudioEffects.FRAME;
            recorder.add(recorder.decoder(), data, sender.isInGroup(), maxFrames, System.currentTimeMillis());
        }
    }

    /** Каждый тик сервера: игрок замолчал — фраза закончена. */
    public void tick() {
        long now = System.currentTimeMillis();
        recorders.forEach((id, recorder) -> {
            if (recorder.isSilentSince(now, SILENCE_MS)) {
                finishPhrase(id, recorder);
            }
        });
    }

    private void finishPhrase(UUID id, PhraseRecorder recorder) {
        PhraseRecorder.Phrase phrase = recorder.finish();
        if (phrase == null || recorder.phase == Phase.GONE) {
            return;
        }
        recorder.remember(phrase);
        if (recorder.phase == Phase.HAUNT) {
            playEcho(id, phrase, 30);
        } else {
            CloneManager.INSTANCE.later(12, () -> whenQuiet(id, 0, () -> playFromClone(id, phrase)));
        }
    }

    // -------------------------------------------------------- воспроизведение

    /** Клон не перебивает игрока и не говорит две фразы сразу. */
    private void whenQuiet(UUID id, int waits, Runnable action) {
        PhraseRecorder recorder = recorders.get(id);
        if (recorder == null || waits > MAX_WAITS) {
            return;
        }
        if (recorder.isBusy(System.currentTimeMillis())) {
            CloneManager.INSTANCE.later(5, () -> whenQuiet(id, waits + 1, action));
        } else {
            action.run();
        }
    }

    private void playFromClone(UUID id, PhraseRecorder.Phrase phrase) {
        VoicechatServerApi voice = api;
        CloneEntity clone = CloneManager.INSTANCE.getCompanion(id);
        if (voice == null || clone == null) {
            return;
        }
        EntityAudioChannel channel = voice.createEntityAudioChannel(UUID.randomUUID(), voice.fromEntity(clone));
        if (channel == null) {
            return;
        }
        // чем больше пятен, тем ниже голос; без пятен он не меняется совсем
        play(voice, channel, id, AudioEffects.resample(phrase.audio(), 1.0 - 0.04 * clone.getSpots()), phrase.inGroup());
    }

    private void playEcho(UUID id, PhraseRecorder.Phrase phrase, int delay) {
        CompletableFuture.supplyAsync(() -> AudioEffects.distantEcho(phrase.audio()))
                .thenAccept(audio -> CloneManager.INSTANCE.later(delay,
                        () -> whenQuiet(id, 0, () -> playFarAway(id, audio, phrase.inGroup()))))
                .exceptionally(error -> {
                    Cloned.LOGGER.error("Could not process voice echo", error);
                    return null;
                });
    }

    private void playFarAway(UUID id, short[] audio, boolean onlyOwner) {
        VoicechatServerApi voice = api;
        var server = ServerLifecycleHooks.getCurrentServer();
        ServerPlayer player = server == null ? null : server.getPlayerList().getPlayer(id);
        PhraseRecorder recorder = recorders.get(id);
        if (voice == null || player == null || recorder == null || recorder.phase != Phase.HAUNT) {
            return;
        }
        RandomSource random = player.getRandom();
        double angle = random.nextDouble() * Math.PI * 2.0;
        double distance = 28.0 + random.nextDouble() * 14.0;
        LocationalAudioChannel channel = voice.createLocationalAudioChannel(UUID.randomUUID(),
                voice.fromServerLevel(player.serverLevel()),
                voice.createPosition(player.getX() + Math.cos(angle) * distance, player.getEyeY() + 4.0, player.getZ() + Math.sin(angle) * distance));
        if (channel == null) {
            return;
        }
        channel.setDistance(80.0F);
        play(voice, channel, id, audio, onlyOwner);
    }

    private void play(VoicechatServerApi voice, AudioChannel channel, UUID owner, short[] audio, boolean onlyOwner) {
        if (onlyOwner) {
            // сказанное в закрытой группе не должны услышать посторонние
            channel.setFilter(listener -> listener.getUuid().equals(owner));
        }
        short[] padded = AudioEffects.padToFrame(audio);
        PhraseRecorder recorder = recorders.get(owner);
        if (recorder != null) {
            long millis = padded.length * 1000L / AudioEffects.SAMPLE_RATE + 300;
            recorder.startSpeaking(System.currentTimeMillis(), millis, ClonedConfig.PREVENT_FEEDBACK.get());
        }
        OpusEncoder encoder = voice.createEncoder(OpusEncoderMode.VOIP);
        voice.createAudioPlayer(channel, encoder, padded).startPlaying();
    }

    /** Случайная фраза, сказанная раньше. */
    public boolean echoOldPhrase(ServerPlayer player) {
        PhraseRecorder recorder = recorders.get(player.getUUID());
        if (api == null || recorder == null || recorder.phase != Phase.HAUNT || !ClonedConfig.COPY_VOICE.get()) {
            return false;
        }
        List<PhraseRecorder.Phrase> phrases = recorder.remembered();
        if (phrases.isEmpty()) {
            return false;
        }
        playEcho(player.getUUID(), phrases.get(player.getRandom().nextInt(phrases.size())), 1);
        return true;
    }
}
