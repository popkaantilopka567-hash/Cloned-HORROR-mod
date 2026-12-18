package com.kykymberz.cloned.client;

import com.kykymberz.cloned.Cloned;
import com.kykymberz.cloned.data.PlayerRecord;
import com.kykymberz.cloned.entity.CloneEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** Чёрные пятна поверх скина, а у преследователя — ещё и светящиеся глаза. */
public class SpotsLayer extends RenderLayer<CloneEntity, PlayerModel<CloneEntity>> {
    private static final ResourceLocation[] SPOTS = new ResourceLocation[PlayerRecord.SPOT_STAGES];
    private static final ResourceLocation EYES = Cloned.id("textures/entity/eyes.png");
    private static final int FULL_BRIGHT = 15728880;

    static {
        for (int i = 0; i < SPOTS.length; i++) {
            SPOTS[i] = Cloned.id("textures/entity/spots_" + (i + 1) + ".png");
        }
    }

    public SpotsLayer(RenderLayerParent<CloneEntity, PlayerModel<CloneEntity>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, CloneEntity clone, float limbSwing,
                       float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch) {
        int stage = clone.isStalker() ? SPOTS.length : clone.getSpots();
        if (stage <= 0 || clone.isInvisible()) {
            return;
        }
        renderColoredCutoutModel(getParentModel(), SPOTS[Math.min(stage, SPOTS.length) - 1], pose, buffers, light, clone, -1);
        if (clone.isStalker()) {
            getParentModel().renderToBuffer(pose, buffers.getBuffer(RenderType.eyes(EYES)), FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        }
    }
}
