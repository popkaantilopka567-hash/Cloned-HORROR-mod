package com.kykymberz.cloned.horror;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.RandomSource;

/** Искажает слова игрока. */
public final class TextCorruptor {
    private static final String FROM = "аеорсухкнвтмaeopcyxkhbtmiзчsl";
    private static final String TO = "aeopcyxkhbtmаеорсухкнвтм134$1";
    private static final String NOISE = "?#%&/|_";

    private TextCorruptor() {}

    /** Только буквы, без цветов: удобно проверять и писать на табличках. */
    public static String scramble(String text, RandomSource random) {
        String[] words = text.trim().split("\\s+");
        StringBuilder out = new StringBuilder();
        for (String word : words) {
            if (!out.isEmpty()) {
                out.append(random.nextInt(8) == 0 ? "... " : " ");
            }
            out.append(scrambleWord(word, random));
        }
        return out.toString();
    }

    private static String scrambleWord(String word, RandomSource random) {
        int[] points = word.codePoints().toArray();
        switch (random.nextInt(6)) {
            case 0 -> {
                return new StringBuilder(word).reverse().toString();
            }
            case 1 -> {
                // заикание: «при-при-привет»
                int length = Math.min(points.length, 1 + random.nextInt(3));
                String start = new String(points, 0, length);
                return start + "-" + start + "-" + word;
            }
            case 2 -> {
                // последний звук тянется
                String last = new String(points, points.length - 1, 1);
                return word + last.repeat(2 + random.nextInt(4));
            }
            default -> {
                StringBuilder out = new StringBuilder();
                for (int point : points) {
                    int index = FROM.indexOf(Character.toLowerCase(point));
                    int roll = random.nextInt(10);
                    if (roll < 4 && index >= 0) {
                        out.append(TO.charAt(index));
                    } else if (roll == 4) {
                        out.append(NOISE.charAt(random.nextInt(NOISE.length())));
                    } else {
                        out.appendCodePoint(point);
                    }
                }
                return out.toString();
            }
        }
    }

    /** Искажённый текст, часть слов «мельтешит» нечитаемыми символами. */
    public static MutableComponent corrupt(String text, RandomSource random) {
        MutableComponent out = Component.empty();
        for (String word : scramble(text, random).split(" ")) {
            MutableComponent part = Component.literal(word + " ");
            if (random.nextInt(5) == 0) {
                part.withStyle(ChatFormatting.OBFUSCATED);
            } else if (random.nextInt(4) == 0) {
                part.withStyle(ChatFormatting.DARK_RED);
            }
            out.append(part);
        }
        return out;
    }

    /** Ник, в котором одна буква постоянно меняется. */
    public static MutableComponent corruptName(String name, RandomSource random) {
        int broken = random.nextInt(Math.max(1, name.length()));
        MutableComponent out = Component.empty();
        for (int i = 0; i < name.length(); i++) {
            MutableComponent letter = Component.literal(String.valueOf(name.charAt(i)));
            out.append(i == broken ? letter.withStyle(ChatFormatting.OBFUSCATED) : letter);
        }
        return out.append("?");
    }
}
