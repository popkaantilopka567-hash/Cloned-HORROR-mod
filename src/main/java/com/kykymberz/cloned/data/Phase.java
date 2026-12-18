package com.kykymberz.cloned.data;

import java.util.Locale;

public enum Phase {
    /** Обычный клон: ходит рядом, повторяет голос и чат. */
    NORMAL,
    /** На клоне растут чёрные пятна. */
    SPOTS,
    /** Клон пропал. Тишина. */
    GONE,
    /** Клон вернулся, чтобы пугать. */
    HAUNT;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public boolean hasCompanion() {
        return this == NORMAL || this == SPOTS;
    }

    public static Phase byKey(String key) {
        for (Phase phase : values()) {
            if (phase.key().equals(key)) {
                return phase;
            }
        }
        return NORMAL;
    }
}
