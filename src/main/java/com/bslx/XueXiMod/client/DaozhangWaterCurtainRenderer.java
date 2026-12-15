package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.npc.daozhang.DaozhangWaterCurtainEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 道长水帘使用现有垂丝贴图和分件。宽、高、朝向和年龄都只取实体同步值。 */
public class DaozhangWaterCurtainRenderer extends EntityRenderer<DaozhangWaterCurtainEntity> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("xueximod", "textures/entity/xueximod/waterfall_runtime_middle.png");

    public DaozhangWaterCurtainRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(DaozhangWaterCurtainEntity curtain, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffer, int packedLight) {
        float turn = Mth.rotLerp(partialTick, curtain.yRotO, yaw) * ((float) Math.PI / 180.0F);
        Vec3 facing = curtain.facing();
        float aheadX = facing == null ? 0.0F : (float) facing.x;
        float aheadZ = facing == null ? 0.0F : (float) facing.z;
        if (aheadX * aheadX + aheadZ * aheadZ < 1.0E-8F) {
            aheadX = -Mth.sin(turn);
            aheadZ = Mth.cos(turn);
        }
        WaterCurtainRenderer.render(curtain.curtainAcross(), curtain.curtainHeight(), curtain.getId(),
                curtain.livedTicks(), curtain.lifetimeTicks(), false, partialTick,
                aheadX, aheadZ, pose, buffer);
        super.render(curtain, yaw, partialTick, pose, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(DaozhangWaterCurtainEntity curtain) {
        return TEXTURE;
    }
}
