package com.bslx.XueXiMod.shu.technique.effects;

import com.bslx.XueXiMod.player.ManaPaymentReceipt;
import com.bslx.XueXiMod.shu.technique.enchant.EnchantmentSnapshot;
import com.bslx.XueXiMod.shu.technique.release.ChainRole;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseInput;
import com.bslx.XueXiMod.shu.technique.release.ReleaseKind;
import com.bslx.XueXiMod.shu.technique.release.ReleaseTag;
import com.bslx.XueXiMod.shu.technique.release.Trajectory;
import com.bslx.XueXiMod.shu.technique.release.conditional.ConditionalEffect;
import com.bslx.XueXiMod.shu.technique.release.conditional.ConditionalResult;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/** 曳棘走可失败条件释放。每段真实成功后才留下这一段的法力和冷却。 */
public final class RoseThornDrawRelease implements ReleaseDefinition, ConditionalEffect {
    @Override
    public String id() {
        return RoseThornBalance.DRAW_ID;
    }

    @Override
    public ReleaseKind kind() {
        return ReleaseKind.ACTION;
    }

    @Override
    public ReleaseTag tag() {
        return ReleaseTag.TRIGGER;
    }

    @Override
    public Trajectory trajectory() {
        return Trajectory.STRAIGHT;
    }

    @Override
    public boolean moving() {
        return false;
    }

    @Override
    public int lifetimeTicks() {
        return 1;
    }

    @Override
    public float speed() {
        return 0f;
    }

    @Override
    public float thickness() {
        return 0f;
    }

    @Override
    public ChainRole role() {
        return ChainRole.ACTION;
    }

    @Override
    public int explicitManaCost() {
        return 2;
    }

    @Override
    public ConditionalEffect conditionalEffect() {
        return this;
    }

    @Override
    public boolean supportsStructuralPlanCache() {
        return true;
    }

    @Override
    public ConditionalResult attempt(ServerPlayer caster, UUID operationId, EnchantmentSnapshot contact,
                                     ReleaseInput input) {
        return attempt(caster, operationId, contact, input, null);
    }

    @Override
    public ConditionalResult attempt(ServerPlayer caster, UUID operationId, EnchantmentSnapshot contact,
                                     ReleaseInput input,
                                     ManaPaymentReceipt receipt) {
        if (caster == null || receipt == null) {
            return ConditionalResult.rejected("没有可牵引的目标");
        }
        if (!RoseThornDrawEffect.commit(caster, operationId)) {
            return ConditionalResult.rejected("这次没有拉动");
        }
        return ConditionalResult.committed();
    }
}
