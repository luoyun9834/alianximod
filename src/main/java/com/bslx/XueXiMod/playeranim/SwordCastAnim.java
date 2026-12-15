package com.bslx.XueXiMod.playeranim;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.animation.runtime.OriginalHumanoid;
import com.bslx.XueXiMod.shu.technique.effects.FirePickLampEffect;
import com.bslx.XueXiMod.shu.technique.effects.SwordGuardEffect;
import com.bslx.XueXiMod.shu.technique.effects.SwordLightEffect;
import com.bslx.XueXiMod.shu.technique.effects.TideSeverEffect;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.CooperativeActionIds;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** 剑术主动作的占有。断潮和斩击自计时；多轴骨骼仍读原秒制钟，这里不再启一个。 */
public final class SwordCastAnim {
    public static final ResourceLocation TIDEBREAK =
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "sword/tidebreak");
    public static final ResourceLocation OBLIQUE =
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "sword/oblique_slash");
    public static final ResourceLocation SPACE_CUT =
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "sword/space_cut");
    public static final ResourceLocation SWORD_GUARD =
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "sword/sword_guard");
    public static final ResourceLocation PICK_LAMP =
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "sword/fire_pick_lamp");
    public static final ResourceLocation CONDENSED_EDGE =
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "sword/condensed_edge");
    public static final ResourceLocation COOPERATIVE_SLASH =
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "sword/cooperative_slash");
    public static final ResourceLocation COOPERATIVE_SPIN =
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "sword/cooperative_spin");
    public static final float TIDEBREAK_SECONDS = 1.6F;
    public static final float TIDEBREAK_HAND_SECONDS = 1.5F;
    public static final float OBLIQUE_SECONDS = 0.55F;
    public static final float SPACE_CUT_SECONDS = 0.5F;
    public static final float SWORD_GUARD_SECONDS = 0.82F;
    public static final float PICK_LAMP_SECONDS = 1.2F;
    public static final float CONDENSED_EDGE_SECONDS = 0.7F;
    public static final float SPACE_CUT_NOTICE = 0.15F;
    public static final float SWORD_GUARD_NOTICE = 0.12F;
    public static final float PICK_LAMP_NOTICE = 0.48F;
    public static final float CONDENSED_EDGE_NOTICE = 0.3F;
    public static final int TIDEBREAK_TICKS = 32;
    public static final int OBLIQUE_TICKS = 11;

    private SwordCastAnim() {
    }

    public static boolean timed(ResourceLocation actionId) {
        return TIDEBREAK.equals(actionId) || OBLIQUE.equals(actionId);
    }

    /** 这四条仍由原骨骼时钟采样，主动作层只占有，不读玩家动画文件。 */
    public static boolean isBodyClaim(ResourceLocation claimId) {
        return SPACE_CUT.equals(claimId) || SWORD_GUARD.equals(claimId)
                || PICK_LAMP.equals(claimId) || CONDENSED_EDGE.equals(claimId);
    }

    public static boolean usesSharedBodyClock(ResourceLocation legacyAction) {
        return isBodyClaim(claimFor(legacyAction));
    }

    public static boolean swordClaim(ResourceLocation claimId) {
        return timed(claimId) || isBodyClaim(claimId) || TideSeverPlayerAnim.ID.equals(claimId)
                || COOPERATIVE_SLASH.equals(claimId) || COOPERATIVE_SPIN.equals(claimId);
    }

    public static ResourceLocation claimFor(ResourceLocation legacyAction) {
        if (OriginalHumanoid.SPACE_CUT_ID.equals(legacyAction)) {
            return SPACE_CUT;
        }
        if (SwordGuardEffect.CROSS_GUARD_ID.equals(legacyAction)) {
            return SWORD_GUARD;
        }
        if (FirePickLampEffect.RISE_ACTION_ID.equals(legacyAction)) {
            return PICK_LAMP;
        }
        if (SwordLightEffect.HAND_ID.equals(legacyAction)) {
            return CONDENSED_EDGE;
        }
        if (TideSeverEffect.REVERSE_UPCUT_ID.equals(legacyAction)) {
            return TideSeverPlayerAnim.ID;
        }
        if (CooperativeActionIds.OBLIQUE_SLASH.equals(legacyAction)) {
            return COOPERATIVE_SLASH;
        }
        if (CooperativeActionIds.SPIN.equals(legacyAction)) {
            return COOPERATIVE_SPIN;
        }
        return null;
    }

    public static ResourceLocation legacyOf(ResourceLocation claimId) {
        if (SPACE_CUT.equals(claimId)) {
            return OriginalHumanoid.SPACE_CUT_ID;
        }
        if (SWORD_GUARD.equals(claimId)) {
            return SwordGuardEffect.CROSS_GUARD_ID;
        }
        if (PICK_LAMP.equals(claimId)) {
            return FirePickLampEffect.RISE_ACTION_ID;
        }
        if (CONDENSED_EDGE.equals(claimId)) {
            return SwordLightEffect.HAND_ID;
        }
        if (TideSeverPlayerAnim.ID.equals(claimId)) {
            return TideSeverEffect.REVERSE_UPCUT_ID;
        }
        if (COOPERATIVE_SLASH.equals(claimId)) {
            return CooperativeActionIds.OBLIQUE_SLASH;
        }
        if (COOPERATIVE_SPIN.equals(claimId)) {
            return CooperativeActionIds.SPIN;
        }
        return null;
    }

    public static float bodySeconds(ResourceLocation legacyAction) {
        ResourceLocation claim = claimFor(legacyAction);
        if (SPACE_CUT.equals(claim)) {
            return SPACE_CUT_SECONDS;
        }
        if (SWORD_GUARD.equals(claim)) {
            return SWORD_GUARD_SECONDS;
        }
        if (PICK_LAMP.equals(claim)) {
            return PICK_LAMP_SECONDS;
        }
        if (CONDENSED_EDGE.equals(claim)) {
            return CONDENSED_EDGE_SECONDS;
        }
        return 0.0F;
    }

    /** 原骨骼时钟已经打开后才占有。不取消那个时钟，也不改原事件帧。 */
    public static void claimBody(ServerPlayer player, ResourceLocation legacyAction) {
        ResourceLocation claim = claimFor(legacyAction);
        if (player == null || !isBodyClaim(claim)) {
            return;
        }
        int lengthTicks = Math.max(1, (int) Math.ceil(bodySeconds(legacyAction) * 20.0D - 1.0E-4D));
        play(player, claim, lengthTicks);
    }

    public static float seconds(ResourceLocation actionId) {
        if (TIDEBREAK.equals(actionId)) {
            return TIDEBREAK_SECONDS;
        }
        if (OBLIQUE.equals(actionId)) {
            return OBLIQUE_SECONDS;
        }
        return 0.0F;
    }

    public static void playTidebreak(ServerPlayer player) {
        play(player, TIDEBREAK, TIDEBREAK_TICKS);
    }

    public static void playOblique(ServerPlayer player) {
        play(player, OBLIQUE, OBLIQUE_TICKS);
    }

    private static void play(ServerPlayer player, ResourceLocation actionId, int lengthTicks) {
        PlayerAnimServer.play(
                player,
                actionId,
                PlayerAnimLayer.ACTION,
                0,
                0,
                lengthTicks,
                0,
                false,
                null);
    }
}
