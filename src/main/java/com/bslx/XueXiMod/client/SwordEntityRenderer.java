package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.technique.release.entity.ReleaseEntities;
import com.bslx.XueXiMod.shu.technique.sword.SwordEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * FIXED item model tip defaults to +Y. Map +Y to entity forward, then apply yaw/pitch
 * so the tip matches entity facing (hover/fly = look or trajectory; planted = embed dir).
 */
public class SwordEntityRenderer extends EntityRenderer<SwordEntity> {
    private final ItemRenderer itemRenderer;

    public SwordEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public boolean shouldRender(SwordEntity entity, Frustum camera, double camX, double camY, double camZ) {
        return entity.distanceToSqr(camX, camY, camZ) <= 64.0 * 64.0
                && super.shouldRender(entity, camera, camX, camY, camZ);
    }

    @Override
    public void render(SwordEntity entity, float entityYaw, float partialTicks, PoseStack pose,
                       MultiBufferSource buffer, int packedLight) {
        if (SwordFlightVisual.rendersMount(entity)) {
            SwordFlightVisual.render(entity, partialTicks, pose, buffer, packedLight, this.itemRenderer);
        } else {
            SwordArrayVisual.render(entity, partialTicks, pose, buffer, packedLight, this.itemRenderer);
        }
        super.render(entity, entityYaw, partialTicks, pose, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(SwordEntity entity) {
        return new ResourceLocation("minecraft", "textures/misc/white.png");
    }

    @Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ClientRegistration {
        @SubscribeEvent
        public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(ReleaseEntities.SWORD.get(), SwordEntityRenderer::new);
        }
    }
}
