package com.kykymberz.cloned.client;

import com.kykymberz.cloned.entity.CloneEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** Рисует клона моделью игрока и с его настоящим скином (широкие и тонкие руки). */
public class CloneRenderer extends HumanoidMobRenderer<CloneEntity, PlayerModel<CloneEntity>> {
    private final PlayerModel<CloneEntity> wide;
    private final PlayerModel<CloneEntity> slim;

    public CloneRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        wide = model;
        slim = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        addLayer(new SpotsLayer(this));
        addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                context.getModelManager()));
    }

    private static PlayerSkin skinOf(CloneEntity clone) {
        UUID owner = clone.getOwnerId();
        if (owner == null) {
            return DefaultPlayerSkin.get(clone.getUUID());
        }
        // сначала сам игрок: так подхватываются и моды на скины
        if (clone.level().getPlayerByUUID(owner) instanceof AbstractClientPlayer player) {
            return player.getSkin();
        }
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        PlayerInfo info = connection == null ? null : connection.getPlayerInfo(owner);
        return info == null ? DefaultPlayerSkin.get(owner) : info.getSkin();
    }

    @Override
    public ResourceLocation getTextureLocation(CloneEntity clone) {
        return skinOf(clone).texture();
    }

    @Override
    public void render(CloneEntity clone, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        model = skinOf(clone).model() == PlayerSkin.Model.SLIM ? slim : wide;
        model.crouching = clone.isCrouching();
        boolean rightHanded = clone.getMainArm() == HumanoidArm.RIGHT;
        model.rightArmPose = armPose(rightHanded ? clone.getMainHandItem() : clone.getOffhandItem());
        model.leftArmPose = armPose(rightHanded ? clone.getOffhandItem() : clone.getMainHandItem());
        super.render(clone, yaw, partialTick, pose, buffers, light);
    }

    private static HumanoidModel.ArmPose armPose(ItemStack stack) {
        return stack.isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
    }

    @Override
    public Vec3 getRenderOffset(CloneEntity clone, float partialTick) {
        return clone.isCrouching() ? new Vec3(0.0, -0.125, 0.0) : super.getRenderOffset(clone, partialTick);
    }

    @Override
    protected void scale(CloneEntity clone, PoseStack pose, float partialTick) {
        pose.scale(0.9375F, 0.9375F, 0.9375F);
    }
}
