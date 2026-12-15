package com.bslx.XueXiMod.shu.technique.release.sword;

import com.bslx.XueXiMod.network.HeldSwordGate;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.balance.BalanceBound;
import com.bslx.XueXiMod.shu.balance.BalanceKeys;
import com.bslx.XueXiMod.shu.balance.BalanceRegistry;
import com.bslx.XueXiMod.shu.balance.BalanceUnit;
import com.bslx.XueXiMod.shu.balance.RawDefault;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseKind;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.ReleaseTag;
import com.bslx.XueXiMod.shu.technique.release.Trajectory;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * 飞锋与凝锋共用的剑光参数。
 * 宽高只读自己的专项键，缺配置回到批准默认；不读制作表的宽高列。
 */
public record SwordLightProfile(String techniqueId, float baseDamage, int defaultManaQuote, double widthBlocks,
                                double heightBlocks) {
    public static final String FLYING_EDGE_ID = "sword_flying_edge";
    public static final String CONDENSED_EDGE_ID = "sword_condensed_edge";
    public static final int COOLDOWN_TICKS = 15;
    public static final double SPEED_BLOCKS_PER_TICK = 4.0D;
    public static final int SWEEP_TICKS = 5;
    public static final double RANGE_BLOCKS = 20.0D;
    public static final double DEFAULT_WIDTH_BLOCKS = 0.30D;
    public static final double DEFAULT_HEIGHT_BLOCKS = 0.18D;

    public SwordLightProfile {
        techniqueId = techniqueId == null ? "" : techniqueId;
        if (!Float.isFinite(baseDamage) || baseDamage < 0.0F) {
            baseDamage = 0.0F;
        }
        defaultManaQuote = Math.max(0, defaultManaQuote);
        widthBlocks = finitePositive(widthBlocks, DEFAULT_WIDTH_BLOCKS);
        heightBlocks = finitePositive(heightBlocks, DEFAULT_HEIGHT_BLOCKS);
    }

    /** 两条剑光的宽高。注册未完成时只声明，不读快照。 */
    public static void declareBalance() {
        declareSize(FLYING_EDGE_ID);
        declareSize(CONDENSED_EDGE_ID);
    }

    /** 按术式编号取已批准档。其他编号返回空。 */
    public static SwordLightProfile of(String techniqueId) {
        if (FLYING_EDGE_ID.equals(techniqueId)) {
            return new SwordLightProfile(techniqueId, 2.0F, 4, configuredWidth(techniqueId),
                    configuredHeight(techniqueId));
        }
        if (CONDENSED_EDGE_ID.equals(techniqueId)) {
            return new SwordLightProfile(techniqueId, 4.5F, 7, configuredWidth(techniqueId),
                    configuredHeight(techniqueId));
        }
        return null;
    }

    /** 效果层的默认报价。凝锋显式法力列为空时仍返回 7。 */
    public static int quotedMana(Technique technique) {
        SwordLightProfile profile = technique == null ? null : of(technique.getId());
        return profile == null ? 0 : profile.defaultManaQuote();
    }

    /** 单装和每次延后发布都要求当时主手持剑。 */
    public static boolean heldSwordReady(ServerPlayer player, String techniqueId) {
        if (player == null || of(techniqueId) == null) {
            return false;
        }
        ReleaseDefinition definition = ReleaseRegistry.get(techniqueId);
        if (definition != null && definition.requiresHeldSword()) {
            return HeldSwordGate.allows(definition, player.getMainHandItem());
        }
        return HeldSwordGate.allows(new SwordLightRelease(techniqueId), player.getMainHandItem());
    }

    /** 当时眼睛位置和准星。不读之前冻结的朝向。 */
    public static Vec3 currentAim(ServerPlayer player) {
        if (player == null) {
            return new Vec3(0.0D, 0.0D, 1.0D);
        }
        Vec3 look = player.getLookAngle();
        if (look == null || look.lengthSqr() <= 1.0E-8D) {
            return new Vec3(0.0D, 0.0D, 1.0D);
        }
        return look.normalize();
    }

    private static void declareSize(String techniqueId) {
        if (BalanceRegistry.isSealed()) {
            return;
        }
        if (BalanceRegistry.isDeclared(techniqueId, BalanceKeys.BOX_WIDTH)
                || BalanceRegistry.isDeclared(techniqueId, BalanceKeys.BOX_HEIGHT)) {
            return;
        }
        SpecialBalance.publish(SpecialBalance.begin(techniqueId)
                .numberParameter(BalanceKeys.BOX_WIDTH, RawDefault.literal(DEFAULT_WIDTH_BLOCKS),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "剑光扫掠宽度")
                .numberParameter(BalanceKeys.BOX_HEIGHT, RawDefault.literal(DEFAULT_HEIGHT_BLOCKS),
                        BalanceBound.positiveSize(), BalanceUnit.BLOCKS, "剑光扫掠高度"));
    }

    private static double configuredWidth(String techniqueId) {
        return finitePositive(SpecialBalance.number(techniqueId, BalanceKeys.BOX_WIDTH, DEFAULT_WIDTH_BLOCKS),
                DEFAULT_WIDTH_BLOCKS);
    }

    private static double configuredHeight(String techniqueId) {
        return finitePositive(SpecialBalance.number(techniqueId, BalanceKeys.BOX_HEIGHT, DEFAULT_HEIGHT_BLOCKS),
                DEFAULT_HEIGHT_BLOCKS);
    }

    private static double finitePositive(double value, double fallback) {
        return Double.isFinite(value) && value > 0.0D ? value : fallback;
    }

    /** 注册尚未完成时也能把持剑要求交给现有门。 */
    private static final class SwordLightRelease implements ReleaseDefinition {
        private final String techniqueId;

        private SwordLightRelease(String techniqueId) {
            this.techniqueId = techniqueId;
        }

        @Override
        public String id() {
            return this.techniqueId;
        }

        @Override
        public ReleaseKind kind() {
            return ReleaseKind.HIT_VOLUME;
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
            return true;
        }

        @Override
        public int lifetimeTicks() {
            return SWEEP_TICKS;
        }

        @Override
        public float speed() {
            return (float) SPEED_BLOCKS_PER_TICK;
        }

        @Override
        public float thickness() {
            return (float) DEFAULT_WIDTH_BLOCKS;
        }

        @Override
        public boolean requiresHeldSword() {
            return true;
        }
    }
}
