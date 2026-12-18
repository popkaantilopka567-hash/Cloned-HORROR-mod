package com.kykymberz.cloned.entity;

import com.kykymberz.cloned.Cloned;
import com.kykymberz.cloned.ClonedConfig;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;

public class CloneEntity extends PathfinderMob {
    public enum Mode {
        /** Ходит за игроком и копирует его. */
        COMPANION,
        /** Стоит вдалеке и смотрит. */
        STARE,
        /** Стоит за спиной и ждёт, пока игрок обернётся. */
        BEHIND,
        /** Бежит на игрока. */
        CHASE
    }

    private static final EntityDataAccessor<Optional<UUID>> OWNER =
            SynchedEntityData.defineId(CloneEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Integer> SPOTS =
            SynchedEntityData.defineId(CloneEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> STALKER =
            SynchedEntityData.defineId(CloneEntity.class, EntityDataSerializers.BOOLEAN);

    private static final EquipmentSlot[] COPIED_SLOTS = {
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private Mode mode = Mode.COMPANION;
    private int age;
    private int watchedTicks;
    private int vanishIn = -1;
    private boolean ownerWasSwinging;

    public CloneEntity(EntityType<? extends CloneEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        for (EquipmentSlot slot : COPIED_SLOTS) {
            setDropChance(slot, 0.0F);
        }
        if (getNavigation() instanceof GroundPathNavigation ground) {
            ground.setCanOpenDoors(true);
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 64.0)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    /** Подготовить клона до добавления в мир. */
    public void setup(ServerPlayer owner, Mode mode) {
        this.mode = mode;
        entityData.set(OWNER, Optional.of(owner.getUUID()));
        entityData.set(STALKER, mode != Mode.COMPANION);
        if (mode == Mode.COMPANION) {
            setCustomName(nameOf(owner));
            setCustomNameVisible(true);
        }
    }

    /** Ник клона: «Steve?». */
    public static Component nameOf(ServerPlayer owner) {
        return Component.literal(owner.getGameProfile().getName() + "?");
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER, Optional.empty());
        builder.define(SPOTS, 0);
        builder.define(STALKER, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        goalSelector.addGoal(2, new FollowOwnerGoal(this));
    }

    @Nullable
    public UUID getOwnerId() {
        return entityData.get(OWNER).orElse(null);
    }

    @Nullable
    public ServerPlayer getOwner() {
        UUID id = getOwnerId();
        if (id == null || getServer() == null) {
            return null;
        }
        ServerPlayer player = getServer().getPlayerList().getPlayer(id);
        return player != null && player.level() == level() ? player : null;
    }

    public Mode getMode() {
        return mode;
    }

    public int getSpots() {
        return entityData.get(SPOTS);
    }

    public void setSpots(int stage) {
        if (getSpots() != stage) {
            entityData.set(SPOTS, stage);
        }
    }

    public boolean isStalker() {
        return entityData.get(STALKER);
    }

    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
        if (level() instanceof ServerLevel serverLevel) {
            serverStep(serverLevel);
        }
    }

    private void serverStep(ServerLevel level) {
        ServerPlayer owner = getOwner();
        if (owner == null || (mode != Mode.COMPANION && !owner.isAlive())) {
            discard();
            return;
        }
        age++;
        if (vanishIn >= 0 && vanishIn-- == 0) {
            vanish(level);
            return;
        }
        if (distanceToSqr(owner) < 64 * 64) {
            getLookControl().setLookAt(owner, 40.0F, 40.0F);
        }
        switch (mode) {
            case COMPANION -> copyOwner(owner);
            case STARE -> stare(level, owner);
            case BEHIND -> waitBehind(level, owner);
            case CHASE -> chase(level, owner);
        }
    }

    // ---------------------------------------------------------------- спутник

    private void copyOwner(ServerPlayer owner) {
        boolean crouch = owner.isCrouching();
        if (crouch != isCrouching()) {
            setShiftKeyDown(crouch);
            setPose(crouch ? Pose.CROUCHING : Pose.STANDING);
        }
        if (owner.swinging && !ownerWasSwinging && distanceToSqr(owner) < 32 * 32) {
            swing(owner.swingingArm == null ? InteractionHand.MAIN_HAND : owner.swingingArm);
        }
        ownerWasSwinging = owner.swinging;
        if (age % 10 == 1) {
            for (EquipmentSlot slot : COPIED_SLOTS) {
                ItemStack wanted = owner.getItemBySlot(slot);
                if (!ItemStack.matches(wanted, getItemBySlot(slot))) {
                    setItemSlot(slot, wanted.copy());
                }
            }
        }
    }

    // ------------------------------------------------------------- преследователь

    private void stare(ServerLevel level, ServerPlayer owner) {
        getNavigation().stop();
        if (isSeenBy(owner, 0.97)) {
            watchedTicks++;
        }
        if (distanceToSqr(owner) < 12 * 12 || watchedTicks > 70 || age > 20 * 40) {
            if (watchedTicks > 0) {
                owner.playNotifySound(SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 1.0F, 0.6F);
            }
            vanish(level);
        }
    }

    private void waitBehind(ServerLevel level, ServerPlayer owner) {
        getNavigation().stop();
        if (vanishIn >= 0) {
            return;
        }
        if (isSeenBy(owner, 0.65)) {
            owner.playNotifySound(SoundEvents.GHAST_SCREAM, SoundSource.HOSTILE, 1.0F, 0.5F);
            owner.playNotifySound(SoundEvents.ENDERMAN_STARE, SoundSource.HOSTILE, 1.0F, 0.6F);
            vanishIn = 12;
        } else if (age > 20 * 15 || distanceToSqr(owner) > 12 * 12) {
            discard();
        }
    }

    private void chase(ServerLevel level, ServerPlayer owner) {
        if (age % 5 == 1) {
            getNavigation().moveTo(owner, 1.45);
        }
        if (age % 12 == 0) {
            owner.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1.5F, 1.2F);
        }
        if (distanceToSqr(owner) < 1.8 * 1.8) {
            owner.playNotifySound(SoundEvents.GHAST_SCREAM, SoundSource.HOSTILE, 1.2F, 0.5F);
            owner.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 120, 0, false, false));
            owner.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false));
            float damage = ClonedConfig.CATCH_DAMAGE.get().floatValue();
            if (damage > 0.0F) {
                owner.hurt(damageSources().mobAttack(this), damage);
            }
            vanish(level);
        } else if (age > 20 * 20) {
            vanish(level);
        }
    }

    /** Видит ли игрок клона: направление взгляда плюс отсутствие стен. */
    public boolean isSeenBy(ServerPlayer player, double minDot) {
        Vec3 direction = getEyePosition().subtract(player.getEyePosition()).normalize();
        return player.getViewVector(1.0F).dot(direction) > minDot && player.hasLineOfSight(this);
    }

    public void vanish(ServerLevel level) {
        level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.9, getZ(), 40, 0.3, 0.6, 0.3, 0.01);
        discard();
    }

    // ----------------------------------------------------------------- прочее

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurt(source, amount);
        }
        if (isStalker() && source.getEntity() instanceof ServerPlayer && level() instanceof ServerLevel serverLevel) {
            vanish(serverLevel);
        }
        return false;
    }

    @Override
    public boolean startRiding(Entity vehicle, boolean force) {
        return false;
    }

    @Override
    public boolean canUsePortal(boolean allowPassengers) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    /** Создать клона в точке. Возвращает null, если мир отказался его принять. */
    @Nullable
    public static CloneEntity spawn(ServerLevel level, ServerPlayer owner, Mode mode, Vec3 pos) {
        CloneEntity clone = new CloneEntity(Cloned.CLONE.get(), level);
        clone.setup(owner, mode);
        double dx = owner.getX() - pos.x;
        double dz = owner.getZ() - pos.z;
        float yaw = (float) (Math.atan2(dz, dx) * 180.0 / Math.PI) - 90.0F;
        clone.moveTo(pos.x, pos.y, pos.z, yaw, 0.0F);
        clone.setYHeadRot(yaw);
        clone.setYBodyRot(yaw);
        return level.addFreshEntity(clone) ? clone : null;
    }
}
