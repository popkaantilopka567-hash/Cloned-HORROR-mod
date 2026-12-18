package com.kykymberz.cloned.voice;

/** Обработка голоса. 48 кГц, моно, 16 бит — формат Simple Voice Chat. */
public final class AudioEffects {
    public static final int SAMPLE_RATE = 48000;
    public static final int FRAME = 960;

    private AudioEffects() {}

    /** Дополнить тишиной до целого числа кадров по 20 мс. */
    public static short[] padToFrame(short[] audio) {
        int length = (audio.length + FRAME - 1) / FRAME * FRAME;
        return length == audio.length ? audio : java.util.Arrays.copyOf(audio, length);
    }

    /** rate меньше 1 — голос ниже и медленнее. */
    public static short[] resample(short[] audio, double rate) {
        if (audio.length < 2 || rate == 1.0) {
            return audio;
        }
        short[] out = new short[(int) ((audio.length - 1) / rate)];
        for (int i = 0; i < out.length; i++) {
            double position = i * rate;
            int index = (int) position;
            double part = position - index;
            out[i] = (short) Math.round(audio[index] * (1.0 - part) + audio[index + 1] * part);
        }
        return out;
    }

    /** Далёкое эхо: глухой голос, повторы и длинный хвост реверберации. */
    public static short[] distantEcho(short[] audio) {
        int tail = SAMPLE_RATE * 4;
        float[] dry = new float[audio.length + tail];
        // два фильтра нижних частот подряд: высокие частоты «съедает» расстояние
        float k = (float) (1.0 - Math.exp(-2.0 * Math.PI * 1400.0 / SAMPLE_RATE));
        float a = 0.0F;
        float b = 0.0F;
        float peakIn = 1.0F;
        for (int i = 0; i < audio.length; i++) {
            a += k * (audio[i] - a);
            b += k * (a - b);
            dry[i] = b;
            peakIn = Math.max(peakIn, Math.abs((float) audio[i]));
        }

        float[] echo = dry.clone();
        int delay = (int) (SAMPLE_RATE * 0.38);
        for (int i = delay; i < echo.length; i++) {
            echo[i] += echo[i - delay] * 0.55F;
        }

        float[] wet = new float[echo.length];
        int[] combs = {1687, 1931, 2053, 2251};
        for (int size : combs) {
            float[] buffer = new float[size];
            float damp = 0.0F;
            for (int i = 0, p = 0; i < echo.length; i++) {
                float value = buffer[p];
                damp += 0.6F * (value - damp);
                buffer[p] = echo[i] + damp * 0.86F;
                wet[i] += value * 0.25F;
                p = p + 1 == size ? 0 : p + 1;
            }
        }
        int[] allPasses = {347, 113};
        for (int size : allPasses) {
            float[] buffer = new float[size];
            for (int i = 0, p = 0; i < wet.length; i++) {
                float delayed = buffer[p];
                float value = wet[i] + delayed * 0.5F;
                buffer[p] = value;
                wet[i] = delayed - value * 0.5F;
                p = p + 1 == size ? 0 : p + 1;
            }
        }

        float peak = 1.0F;
        int fade = SAMPLE_RATE / 2;
        for (int i = 0; i < wet.length; i++) {
            wet[i] = echo[i] * 0.35F + wet[i] * 0.65F;
            wet[i] *= Math.min(1.0F, (wet.length - i) / (float) fade);
            peak = Math.max(peak, Math.abs(wet[i]));
        }
        // громкость остаётся привязанной к тому, как громко говорил игрок
        float gain = Math.min(peakIn * 0.8F, 26000.0F) / peak;
        short[] out = new short[wet.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = (short) (wet[i] * gain);
        }
        return out;
    }
}
