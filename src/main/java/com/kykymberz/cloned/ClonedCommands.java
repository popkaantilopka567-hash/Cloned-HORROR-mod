package com.kykymberz.cloned;

import com.kykymberz.cloned.data.CloneData;
import com.kykymberz.cloned.data.Phase;
import com.kykymberz.cloned.data.PlayerRecord;
import com.kykymberz.cloned.horror.HauntDirector;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Locale;

/** /cloned — чтобы проверять мод, не ожидая несколько дней. Нужны права оператора или читы. */
public final class ClonedCommands {
    private ClonedCommands() {}

    public static void register(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> phases = Commands.literal("phase");
        for (Phase phase : Phase.values()) {
            phases.then(Commands.literal(phase.key()).executes(context -> setPhase(context.getSource(), phase)));
        }
        LiteralArgumentBuilder<CommandSourceStack> events = Commands.literal("event");
        for (HauntDirector.Event haunt : HauntDirector.Event.values()) {
            events.then(Commands.literal(haunt.key()).executes(context -> runEvent(context.getSource(), haunt)));
        }
        event.getDispatcher().register(Commands.literal("cloned")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("status").executes(context -> status(context.getSource())))
                .then(phases)
                .then(events));
    }

    private static PlayerRecord recordOf(ServerPlayer player) {
        return CloneData.get(player.server).record(player.getUUID());
    }

    private static int setPhase(CommandSourceStack source, Phase phase) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        CloneManager.INSTANCE.changePhase(player, recordOf(player), phase);
        source.sendSuccess(() -> Component.translatable("commands.cloned.phase", phase.key()), false);
        return 1;
    }

    private static int runEvent(CommandSourceStack source, HauntDirector.Event event) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (HauntDirector.run(event, player, recordOf(player))) {
            source.sendSuccess(() -> Component.translatable("commands.cloned.event", event.key()), false);
            return 1;
        }
        source.sendFailure(Component.translatable("commands.cloned.event.failed", event.key()));
        return 0;
    }

    private static int status(CommandSourceStack source) throws CommandSyntaxException {
        PlayerRecord record = recordOf(source.getPlayerOrException());
        String days = String.format(Locale.ROOT, "%.2f", record.ticksInPhase / (double) PlayerRecord.DAY);
        source.sendSuccess(() -> Component.translatable("commands.cloned.status",
                record.phase.key(), days, record.blocks().size(), record.messages().size()), false);
        return 1;
    }
}
