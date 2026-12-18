package com.kykymberz.cloned.horror;

import com.kykymberz.cloned.data.PlayerRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Странные постройки и блоки игрока в случайных местах. Существующие блоки не ломаются. */
public final class StrangeBuilder {
    /** Отправить клиентам, но не дёргать соседние блоки. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final int KINDS = 7;

    private StrangeBuilder() {}

    // ------------------------------------------------------------ блоки игрока

    public static boolean phantomBlocks(ServerLevel level, ServerPlayer player, PlayerRecord record) {
        List<BlockState> known = record.blocks();
        if (known.isEmpty()) {
            return false;
        }
        RandomSource random = level.getRandom();
        int count = 1 + random.nextInt(5);
        int placed = 0;
        for (int i = 0; i < count * 3 && placed < count; i++) {
            BlockPos pos = Places.find(level, player.blockPosition(), 8, 40, random, 4);
            if (pos == null || Places.isInView(player, pos)) {
                continue;
            }
            // иногда блок просто висит в воздухе
            if (random.nextInt(4) == 0) {
                pos = pos.above(2 + random.nextInt(2));
            }
            if (Places.isFree(level, pos)) {
                level.setBlock(pos, pick(known, random), FLAGS);
                placed++;
            }
        }
        return placed > 0;
    }

    // --------------------------------------------------------------- постройки

    public static boolean structure(ServerLevel level, ServerPlayer player, PlayerRecord record) {
        RandomSource random = level.getRandom();
        for (int attempt = 0; attempt < 12; attempt++) {
            BlockPos base = Places.find(level, player.blockPosition(), 20, 48, random, 4);
            if (base == null || Places.isInView(player, base)) {
                continue;
            }
            Plan plan = new Plan(record.blocks(), random);
            plan.draw(random.nextInt(KINDS), base);
            if (plan.build(level, player, record)) {
                return true;
            }
        }
        return false;
    }

    private static BlockState pick(List<BlockState> states, RandomSource random) {
        return states.get(random.nextInt(states.size()));
    }

    private static final class Plan {
        private final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        private final List<BlockState> palette;
        private final RandomSource random;
        private final Direction facing;
        private BlockPos sign;

        Plan(List<BlockState> known, RandomSource random) {
            this.random = random;
            this.facing = Direction.Plane.HORIZONTAL.getRandomDirection(random);
            this.palette = known.size() >= 3 ? known : List.of(
                    Blocks.COBBLESTONE.defaultBlockState(),
                    Blocks.MOSSY_COBBLESTONE.defaultBlockState(),
                    Blocks.NETHERRACK.defaultBlockState());
        }

        private void put(BlockPos pos) {
            blocks.put(pos, pick(palette, random));
        }

        void draw(int kind, BlockPos base) {
            Direction side = facing.getClockWise();
            switch (kind) {
                case 0 -> { // столб
                    int height = 5 + random.nextInt(6);
                    for (int y = 0; y < height; y++) {
                        put(base.above(y));
                    }
                    blocks.put(base.above(height), Blocks.REDSTONE_TORCH.defaultBlockState());
                }
                case 1 -> { // крест
                    for (int y = 0; y < 6; y++) {
                        blocks.put(base.above(y), Blocks.NETHERRACK.defaultBlockState());
                    }
                    for (int i = -2; i <= 2; i++) {
                        blocks.put(base.above(4).relative(side, i), Blocks.NETHERRACK.defaultBlockState());
                    }
                }
                case 2 -> { // комната без входа
                    for (int x = -2; x <= 2; x++) {
                        for (int z = -2; z <= 2; z++) {
                            for (int y = 0; y <= 4; y++) {
                                BlockPos pos = base.offset(x, y, z);
                                boolean wall = Math.abs(x) == 2 || Math.abs(z) == 2 || y == 0 || y == 4;
                                if (wall) {
                                    put(pos);
                                } else {
                                    blocks.put(pos, Blocks.AIR.defaultBlockState());
                                }
                            }
                        }
                    }
                    blocks.put(base.offset(1, 1, 1), Blocks.REDSTONE_TORCH.defaultBlockState());
                    sign = base.above();
                }
                case 3 -> { // лестница в никуда
                    int length = 6 + random.nextInt(5);
                    for (int i = 0; i < length; i++) {
                        for (int y = 0; y <= i; y++) {
                            put(base.relative(facing, i).above(y));
                        }
                    }
                }
                case 4 -> { // дверь посреди поля
                    for (int y = 0; y < 3; y++) {
                        put(base.relative(side).above(y));
                        put(base.relative(side.getOpposite()).above(y));
                    }
                    put(base.above(2));
                    BlockState door = Blocks.DARK_OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, facing);
                    blocks.put(base, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
                    blocks.put(base.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
                }
                case 5 -> { // могила
                    put(base);
                    put(base.above());
                    blocks.put(base.relative(facing), Blocks.COARSE_DIRT.defaultBlockState());
                    blocks.put(base.relative(facing, 2), Blocks.COARSE_DIRT.defaultBlockState());
                    sign = base.relative(facing, 3);
                }
                default -> { // круг
                    put(base);
                    sign = base.above();
                    for (int i = 0; i < 8; i++) {
                        double angle = Math.PI * i / 4.0;
                        BlockPos pos = base.offset((int) Math.round(Math.cos(angle) * 3), 0, (int) Math.round(Math.sin(angle) * 3));
                        blocks.put(pos, pick(palette, random));
                        blocks.put(pos.above(), Blocks.REDSTONE_TORCH.defaultBlockState());
                    }
                }
            }
            if (sign != null) {
                int rotation = random.nextInt(16);
                blocks.put(sign, Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, rotation));
            }
        }

        boolean build(ServerLevel level, ServerPlayer player, PlayerRecord record) {
            Map<BlockPos, BlockState> supports = new LinkedHashMap<>();
            for (Map.Entry<BlockPos, BlockState> entry : blocks.entrySet()) {
                BlockPos pos = entry.getKey();
                if (!Places.isFree(level, pos)) {
                    return false;
                }
                // на склоне опускаем основание до земли
                BlockPos below = pos.below();
                if (blocks.containsKey(below) || !touchesGround(pos)) {
                    continue;
                }
                int depth = 0;
                while (Places.isFree(level, below)) {
                    if (++depth > 3) {
                        return false;
                    }
                    supports.put(below, pick(palette, random));
                    below = below.below();
                }
                if (!level.getFluidState(below).isEmpty()) {
                    return false;
                }
            }
            supports.forEach((pos, state) -> level.setBlock(pos, state, FLAGS));
            blocks.forEach((pos, state) -> level.setBlock(pos, state, FLAGS));
            if (sign != null) {
                writeSign(level, player, record);
            }
            return true;
        }

        /** Нижний слой плана стоит на земле, а перекладины и потолки — нет. */
        private boolean touchesGround(BlockPos pos) {
            int lowest = blocks.keySet().iterator().next().getY();
            return pos.getY() <= lowest;
        }

        private void writeSign(ServerLevel level, ServerPlayer player, PlayerRecord record) {
            if (!(level.getBlockEntity(sign) instanceof SignBlockEntity entity)) {
                return;
            }
            String name = player.getGameProfile().getName();
            List<String> messages = record.messages();
            String words = messages.isEmpty() || random.nextInt(3) == 0
                    ? name + "?"
                    : TextCorruptor.scramble(messages.get(random.nextInt(messages.size())), random);
            SignText text = new SignText();
            for (int line = 0; line < 4 && line * 14 < words.length(); line++) {
                text = text.setMessage(line, Component.literal(words.substring(line * 14, Math.min(words.length(), line * 14 + 14))));
            }
            entity.setText(text, true);
            entity.setText(text, false);
            entity.setWaxed(true);
        }
    }
}
