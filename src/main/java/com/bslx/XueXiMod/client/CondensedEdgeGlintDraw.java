package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.animation.core.math.OpenMatrix4f;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutFrame;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutMatrices;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutScope;
import com.bslx.XueXiMod.shu.technique.effects.SwordLightEffect;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** 凝锋持剑亮线的唯一挂载入口。离手后由飞行网格接管，不在剑上继续留光。 */
public final class CondensedEdgeGlintDraw {
    private static final RenderType COLOR = CondensedEdgeV8Material.of(CondensedEdgeV8Mesh.GLINT);

    private CondensedEdgeGlintDraw() {
    }

    public static void draw(PoseStack pose, MultiBufferSource.BufferSource buffers, boolean firstPerson, int packedLight) {
        SpaceCutFrame frame = SpaceCutScope.current();
        if (pose == null || buffers == null || frame == null || frame.swordHand() == null
                || !SwordLightEffect.HAND_ID.equals(frame.actionId()) || !CondensedEdgeV8Mesh.available()) {
            return;
        }
        double scale = scale(frame.elapsedSeconds());
        if (scale <= 0.001D) {
            return;
        }
        OpenMatrix4f placed = firstPerson
                ? SpaceCutMatrices.placeCamera(frame.swordHand())
                : SpaceCutMatrices.placeModel(frame.swordHand());
        CondensedEdgeV8Mesh mesh = CondensedEdgeV8Mesh.current();
        pose.pushPose();
        try {
            SpaceCutMatrices.apply(pose, placed);
            pose.translate(0.0F, 12.4F / 16.0F, -0.98F / 16.0F);
            mesh.drawGlint(pose, (ResourceLocation texture) ->
                    CondensedEdgeV8Mesh.GLINT.equals(texture) ? buffers.getBuffer(COLOR) : null, scale, packedLight);
        } finally {
            pose.popPose();
        }
        buffers.endBatch(COLOR);
    }

    private static double scale(double seconds) {
        if (!Double.isFinite(seconds) || seconds < 0.180D || seconds >= 0.300D) {
            return 0.0D;
        }
        if (seconds < 0.225D) {
            return 0.25D * (seconds - 0.180D) / 0.045D;
        }
        if (seconds < 0.265D) {
            return 0.25D + 0.57D * (seconds - 0.225D) / 0.040D;
        }
        if (seconds < 0.285D) {
            return 0.82D + 0.18D * (seconds - 0.265D) / 0.020D;
        }
        return 1.0D;
    }
}
