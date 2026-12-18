package com.kykymberz.cloned;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Файл config/cloned-common.toml, также открывается из списка модов. */
public final class ClonedConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.DoubleValue MIN_DAYS_BEFORE_SPOTS;
    public static final ModConfigSpec.DoubleValue MAX_DAYS_BEFORE_SPOTS;
    public static final ModConfigSpec.DoubleValue DAYS_WITH_SPOTS;
    public static final ModConfigSpec.DoubleValue QUIET_DAYS;

    public static final ModConfigSpec.BooleanValue COPY_VOICE;
    public static final ModConfigSpec.IntValue MAX_PHRASE_SECONDS;
    public static final ModConfigSpec.BooleanValue PREVENT_FEEDBACK;
    public static final ModConfigSpec.BooleanValue COPY_CHAT;

    public static final ModConfigSpec.IntValue MIN_EVENT_SECONDS;
    public static final ModConfigSpec.IntValue MAX_EVENT_SECONDS;
    public static final ModConfigSpec.BooleanValue STRUCTURES;
    public static final ModConfigSpec.BooleanValue PHANTOM_BLOCKS;
    public static final ModConfigSpec.BooleanValue STALKER;
    public static final ModConfigSpec.DoubleValue CATCH_DAMAGE;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.push("timing");
        MIN_DAYS_BEFORE_SPOTS = b.comment("Minimum in-game days before black spots appear on the clone")
                .defineInRange("minDaysBeforeSpots", 2.0, 0.0, 1000.0);
        MAX_DAYS_BEFORE_SPOTS = b.comment("Maximum in-game days before black spots appear (a random value between the two is used)")
                .defineInRange("maxDaysBeforeSpots", 4.0, 0.0, 1000.0);
        DAYS_WITH_SPOTS = b.comment("How many in-game days the clone lives after the spots appear")
                .defineInRange("daysWithSpots", 2.0, 0.0, 1000.0);
        QUIET_DAYS = b.comment("Silence between the disappearance of the clone and the first haunting, in in-game days")
                .defineInRange("quietDays", 0.5, 0.0, 1000.0);
        b.pop();

        b.push("mimic");
        COPY_VOICE = b.comment("The clone repeats what the player says in Simple Voice Chat")
                .define("copyVoice", true);
        MAX_PHRASE_SECONDS = b.comment("Longest phrase the clone can repeat, in seconds")
                .defineInRange("maxPhraseSeconds", 15, 1, 60);
        PREVENT_FEEDBACK = b.comment("Do not listen to the player while the clone is talking. Protects from an endless loop when playing with speakers")
                .define("preventFeedback", true);
        COPY_CHAT = b.comment("The clone repeats chat messages")
                .define("copyChat", true);
        b.pop();

        b.push("haunting");
        MIN_EVENT_SECONDS = b.comment("Minimum time between strange events, in seconds")
                .defineInRange("minEventSeconds", 90, 5, 86400);
        MAX_EVENT_SECONDS = b.comment("Maximum time between strange events, in seconds")
                .defineInRange("maxEventSeconds", 300, 5, 86400);
        STRUCTURES = b.comment("Strange structures may appear. Only air, grass and similar blocks are ever replaced")
                .define("structures", true);
        PHANTOM_BLOCKS = b.comment("Blocks the player has placed may appear in random places")
                .define("phantomBlocks", true);
        STALKER = b.comment("The clone comes back to scare the player")
                .define("stalker", true);
        CATCH_DAMAGE = b.comment("Damage dealt when the clone catches the player (0 = only scares)")
                .defineInRange("catchDamage", 2.0, 0.0, 100.0);
        b.pop();

        SPEC = b.build();
    }

    private ClonedConfig() {}
}
