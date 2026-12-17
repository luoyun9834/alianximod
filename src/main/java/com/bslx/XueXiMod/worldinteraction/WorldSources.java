package com.bslx.XueXiMod.worldinteraction;

import com.bslx.XueXiMod.shu.technique.release.ReleaseBatch;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.enchant.resource.ResourceEnchantLoad;
import com.bslx.XueXiMod.shu.technique.enchant.resource.ResourceEnchantSlice;
import com.bslx.XueXiMod.shu.technique.release.fire.ResourceEffectKeys;
import com.bslx.XueXiMod.shu.technique.release.bind.PublicationAttempt;
import com.bslx.XueXiMod.shu.technique.release.bind.ReleaseExecutionContext;
import com.bslx.XueXiMod.shu.technique.release.bind.ReleaseInputMode;
import com.bslx.XueXiMod.shu.technique.release.clone.core.CloneSourceScope;
import com.bslx.XueXiMod.shu.technique.release.entity.TechniqueHitEntity;

import java.util.UUID;

/** 从既有施放身份读取成员、手动状态和招式档。不生成新的装配流程。 */
public final class WorldSources {
    private WorldSources() {
    }

    /** 复制共用同一独立成员。序号还是 -1 时不并进第一名。 */
    public static UUID member(TechniqueHitEntity entity) {
        if (entity == null) {
            return new UUID(0L, 0L);
        }
        UUID cast = entity.sourceCastId();
        ReleaseBatch batch = ReleaseBatch.current();
        if (cast == null && batch != null) {
            cast = batch.castId();
        }
        int ordinal = entity.worldMemberOrdinal();
        UUID shared = memberKey(cast, ordinal);
        if (shared == null) {
            return entity.getUUID();
        }
        return shared;
    }

    /** 同一施放、同一非负序号共用一个标识。-1 不对应第一名。 */
    public static UUID memberKey(UUID cast, int ordinal) {
        if (cast == null || ordinal < 0) {
            return null;
        }
        return new UUID(cast.getMostSignificantBits(),
                cast.getLeastSignificantBits() ^ ((long) ordinal * 0x9E3779B97F4A7C15L));
    }

    /**
     * 发布前写上的成员序号。出生槽写明的非负序号优先，否则沿用飞弹帧。
     * 两边都没写时保持 -1，不收成 0。
     */
    public static int publishedOrdinal(int frameOrdinal, int birthOrdinal, boolean birthPresent) {
        if (birthPresent && birthOrdinal >= 0) {
            return birthOrdinal;
        }
        if (frameOrdinal >= 0) {
            return frameOrdinal;
        }
        return -1;
    }

    /**
     * 分裂前的独立成员序号。出生槽写明的非负序号优先，其次是成员视图。
     * 没有这两者时，只有真实根且非自动、非回放，才用同段 actionIndex。空根不绑 0。
     */
    public static int rootMemberOrdinal(int actionIndex, boolean viewPresent, int viewOrdinal,
                                        boolean birthPresent, int birthOrdinal,
                                        boolean automatic, boolean replay, boolean sourcePresent) {
        if (birthPresent && birthOrdinal >= 0) {
            return birthOrdinal;
        }
        if (viewPresent && viewOrdinal >= 0) {
            return viewOrdinal;
        }
        if (birthPresent || automatic || replay || !sourcePresent || actionIndex < 0) {
            return -1;
        }
        return actionIndex;
    }

    /** 只有玩家直接成功施放才为真。自动轮、分身响应和被拒绝的发布都为假。 */
    public static boolean manual(TechniqueHitEntity entity) {
        if (entity == null || !entity.worldManual() || entity.automaticLifetime() || entity.getCaster() == null) {
            return false;
        }
        ReleaseExecutionContext context = ReleaseExecutionContext.current();
        if (context != null && context.mode() == ReleaseInputMode.DOMAIN_AUTOMATIC) {
            return false;
        }
        if (CloneSourceScope.blocksResponse()) {
            return false;
        }
        PublicationAttempt attempt = PublicationAttempt.current();
        return attempt == null || attempt.allowsPublication();
    }

    /** 只读这一招自己声明的触地强度。不用学习图，也不按施术者已学的更高阶段提升。 */
    public static int stage(String techniqueId) {
        ReleaseDefinition definition = ReleaseRegistry.get(techniqueId);
        int tier = definition == null ? 1 : definition.worldContactTier();
        if (tier < 1) {
            return 1;
        }
        return Math.min(tier, 3);
    }

    /** 载荷里真正带着 fire_seed_sow。引燃、幽冥和本体产种都不算。 */
    public static boolean inheritedSeedSow(ResourceEnchantLoad load) {
        if (load == null || load.empty()) {
            return false;
        }
        for (ResourceEnchantSlice slice : load.slices()) {
            if (slice != null && ResourceEffectKeys.SOW.equals(slice.enchantmentId())) {
                return true;
            }
        }
        return false;
    }

    /** 只认继承来的种火。火球、热光束和火花自己的产种点数不算。 */
    public static boolean seeded(ResourceEnchantLoad load, int ownSeedPoints, int bodyScaledBase) {
        return inheritedSeedSow(load);
    }

    /** 声明了世界接触，并且这一发确实碰到真实碰撞面。 */
    public static boolean contacts(TechniqueHitEntity entity, boolean actualBlockFace) {
        if (!actualBlockFace || entity == null || !entity.worldContactOpen()) {
            return false;
        }
        ReleaseDefinition definition = ReleaseRegistry.get(entity.getTechniqueId());
        return definition != null && definition.volumeContact();
    }
}
