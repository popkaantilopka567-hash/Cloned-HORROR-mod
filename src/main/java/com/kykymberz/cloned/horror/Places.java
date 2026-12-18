package com.kykymberz.cloned.horror;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/** Поиск подходящих мест рядом с игроком. Никогда не загружает новые чанки. */
public final class Places {
    private Places() {}

    @Nullable
    public static BlockPos find(ServerLevel level, BlockPos center, int min, int max, RandomSource random, int tries) {
        boolean surface = level.canSeeSky(center.above()) && !level.dimensionType().hasCeiling();
        for (int i = 0; i < tries; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double radius = min + random.nextDouble() * (max - min);
            int x = center.getX() + (int) Math.round(Math.cos(angle) * radius);
            int z = center.getZ() + (int) Math.round(Math.sin(angle) * radius);
            BlockPos pos = surface ? surfaceAt(level, x, z) : nearHeight(level, x, center.getY(), z, 6);
            if (pos != null && canStand(level, pos)) {
                return pos;
            }
        }
        return null;
    }

    @Nullable
    public static BlockPos surfaceAt(ServerLevel level, int x, int z) {
        if (!level.hasChunk(x >> 4, z >> 4)) {
            return null;
        }
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    @Nullable
    private static BlockPos nearHeight(ServerLevel level, int x, int y, int z, int range) {
        if (!level.hasChunk(x >> 4, z >> 4)) {
            return null;
        }
        for (int dy = 0; dy <= range; dy++) {
            BlockPos up = new BlockPos(x, y + dy, z);
            if (canStand(level, up)) {
                return up;
            }
            BlockPos down = new BlockPos(x, y - dy, z);
            if (canStand(level, down)) {
                return down;
            }
        }
        return null;
    }

    public static boolean canStand(ServerLevel level, BlockPos pos) {
        BlockPos floor = pos.below();
        return level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)
                && isPassable(level, pos)
                && isPassable(level, pos.above());
    }

    private static boolean isPassable(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
    }

    /** Можно ли поставить сюда блок, ничего не сломав: только воздух, трава и подобное. */
    public static boolean isFree(ServerLevel level, BlockPos pos) {
        if (!level.isInWorldBounds(pos) || !level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        return state.canBeReplaced() && state.getFluidState().isEmpty();
    }

    /** Точка находится примерно в поле зрения игрока (стены не учитываются). */
    public static boolean isInView(ServerPlayer player, BlockPos pos) {
        Vec3 direction = Vec3.atCenterOf(pos).subtract(player.getEyePosition()).normalize();
        return player.getViewVector(1.0F).dot(direction) > 0.5;
    }
}
