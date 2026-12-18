package com.kykymberz.cloned.entity;

import com.kykymberz.cloned.horror.Places;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

class FollowOwnerGoal extends Goal {
    private static final double START = 5.0;
    private static final double STOP = 3.0;
    private static final double TELEPORT = 26.0;

    private final CloneEntity clone;
    private int repath;

    FollowOwnerGoal(CloneEntity clone) {
        this.clone = clone;
        setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        ServerPlayer owner = target();
        return owner != null && clone.distanceToSqr(owner) > START * START;
    }

    @Override
    public boolean canContinueToUse() {
        ServerPlayer owner = target();
        return owner != null && clone.distanceToSqr(owner) > STOP * STOP;
    }

    private ServerPlayer target() {
        if (clone.getMode() != CloneEntity.Mode.COMPANION) {
            return null;
        }
        ServerPlayer owner = clone.getOwner();
        return owner == null || owner.isSpectator() ? null : owner;
    }

    @Override
    public void start() {
        repath = 0;
    }

    @Override
    public void stop() {
        clone.getNavigation().stop();
    }

    @Override
    public void tick() {
        ServerPlayer owner = target();
        if (owner == null || --repath > 0) {
            return;
        }
        repath = adjustedTickDelay(8);
        double distance = Math.sqrt(clone.distanceToSqr(owner));
        if (distance > TELEPORT && owner.onGround()) {
            BlockPos spot = Places.find((ServerLevel) clone.level(), owner.blockPosition(), 3, 8, clone.getRandom(), 12);
            if (spot != null) {
                clone.getNavigation().stop();
                clone.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, clone.getYRot(), clone.getXRot());
                return;
            }
        }
        double speed = owner.isCrouching() ? 0.45 : distance > 9.0 || owner.isSprinting() ? 1.35 : 1.0;
        clone.getNavigation().moveTo(owner, speed);
    }
}
