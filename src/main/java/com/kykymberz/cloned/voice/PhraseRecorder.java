package com.kykymberz.cloned.voice;

import com.kykymberz.cloned.data.Phase;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** Собирает кадры микрофона одного игрока в целую фразу. Доступ только под synchronized(this). */
final class PhraseRecorder {
    record Phrase(short[] audio, boolean inGroup) {}

    private static final int MIN_FRAMES = 10; // 0,2 с — короче это щелчок, а не слово
    private static final int REMEMBERED = 10;

    volatile Phase phase = Phase.NORMAL;

    private final List<short[]> frames = new ArrayList<>();
    private final List<Phrase> remembered = new ArrayList<>();
    @Nullable
    private OpusDecoder decoder;
    private boolean inGroup;
    private long lastPacket;
    private long deafUntil;
    private long speakingUntil;

    synchronized void add(OpusDecoder freshDecoder, byte[] data, boolean group, int maxFrames, long now) {
        if (now < deafUntil) {
            return;
        }
        lastPacket = now;
        inGroup |= group;
        if (frames.size() < maxFrames) {
            short[] decoded = freshDecoder.decode(data);
            if (decoded != null) {
                frames.add(decoded);
            }
        }
    }

    synchronized boolean hasDecoder() {
        return decoder != null && !decoder.isClosed();
    }

    synchronized OpusDecoder decoder() {
        return decoder;
    }

    synchronized void setDecoder(OpusDecoder decoder) {
        this.decoder = decoder;
    }

    synchronized boolean isSilentSince(long now, long millis) {
        return !frames.isEmpty() && now - lastPacket > millis;
    }

    /** Закончить фразу. null, если она слишком короткая. */
    @Nullable
    synchronized Phrase finish() {
        int count = frames.size();
        int length = 0;
        for (short[] frame : frames) {
            length += frame.length;
        }
        short[] audio = new short[length];
        int offset = 0;
        for (short[] frame : frames) {
            System.arraycopy(frame, 0, audio, offset, frame.length);
            offset += frame.length;
        }
        Phrase phrase = new Phrase(audio, inGroup);
        frames.clear();
        inGroup = false;
        if (hasDecoder()) {
            decoder.resetState();
        }
        return count < MIN_FRAMES ? null : phrase;
    }

    /** Клон сейчас говорит сам или слушает игрока — новую фразу начинать рано. */
    synchronized boolean isBusy(long now) {
        return now < speakingUntil || !frames.isEmpty();
    }

    synchronized void startSpeaking(long now, long millis, boolean deaf) {
        speakingUntil = now + millis;
        if (deaf) {
            deafUntil = now + millis;
        }
    }

    synchronized void remember(Phrase phrase) {
        remembered.add(phrase);
        if (remembered.size() > REMEMBERED) {
            remembered.remove(0);
        }
    }

    synchronized List<Phrase> remembered() {
        return List.copyOf(remembered);
    }

    synchronized void close() {
        frames.clear();
        remembered.clear();
        if (hasDecoder()) {
            decoder.close();
        }
        decoder = null;
    }
}
