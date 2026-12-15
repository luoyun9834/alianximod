package com.bslx.XueXiMod.shu.technique.effects;

import com.bslx.XueXiMod.player.ManaPaymentReceipt;
import com.bslx.XueXiMod.shu.technique.enchant.EnchantmentSnapshot;
import com.bslx.XueXiMod.shu.technique.effects.LockTargetService;
import com.bslx.XueXiMod.shu.technique.release.ChainRole;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseInput;
import com.bslx.XueXiMod.shu.technique.release.ReleaseKind;
import com.bslx.XueXiMod.shu.technique.release.ReleaseTag;
import com.bslx.XueXiMod.shu.technique.release.Trajectory;
import com.bslx.XueXiMod.shu.technique.release.conditional.ConditionalEffect;
import com.bslx.XueXiMod.shu.technique.release.conditional.ConditionalResult;
import com.bslx.XueXiMod.status.wood.peach.PeachCastBalance;
import com.bslx.XueXiMod.status.wood.peach.PeachCastContext;
import com.bslx.XueXiMod.status.wood.peach.PeachCastRuntime;
import com.bslx.XueXiMod.status.wood.peach.PeachStepRuntime;
import com.bslx.XueXiMod.status.wood.peach.PeachTreeRuntime;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/** 桃花条件宿主。预检失败时条件结果拒绝，父收据不留下这一段费用和冷却。 */
public final class PeachHostRelease implements ReleaseDefinition, ConditionalEffect {
    private final String techniqueId;
    private final int manaCost;
    private final boolean heldSword;
    private final boolean acceptsInitialAim;
    private final ChainRole role;
    private final int lifetime;
    private final BiPredicate<ServerPlayer, UUID> cast;

    private PeachHostRelease(String techniqueId, int manaCost, boolean heldSword, boolean acceptsInitialAim,
                             Predicate<ServerPlayer> cast) {
        this(techniqueId, manaCost, heldSword, acceptsInitialAim, ChainRole.ATTACK, 1,
                (caster, operationId) -> cast.test(caster));
    }

    private PeachHostRelease(String techniqueId, int manaCost, boolean heldSword, boolean acceptsInitialAim,
                             ChainRole role, int lifetime, BiPredicate<ServerPlayer, UUID> cast) {
        this.techniqueId = techniqueId;
        this.manaCost = manaCost;
        this.heldSword = heldSword;
        this.acceptsInitialAim = acceptsInitialAim;
        this.role = role;
        this.lifetime = lifetime;
        this.cast = cast;
    }

    public static PeachHostRelease snap() {
        return new PeachHostRelease(PeachCastBalance.SNAP, PeachCastBalance.DEFAULT_SNAP_MANA,
                true, false, ChainRole.ATTACK, PeachStepRuntime.SLASH_LIFETIME, PeachStepRuntime::castSnap);
    }

    public static PeachHostRelease startled() {
        return new PeachHostRelease(PeachCastBalance.STARTLED, PeachCastBalance.DEFAULT_STARTLED_MANA,
                false, false, ChainRole.ACTION, 1, (caster, operationId) -> PeachStepRuntime.castStartled(caster));
    }

    public static PeachHostRelease flying() {
        return new PeachHostRelease(PeachCastBalance.FLYING, PeachCastBalance.DEFAULT_FLYING_MANA,
                false, true, PeachCastRuntime::castFlying);
    }

    public static PeachHostRelease gathered() {
        return new PeachHostRelease(PeachCastBalance.GATHERED, PeachCastBalance.DEFAULT_GATHERED_MANA,
                false, false, PeachCastRuntime::castGathered);
    }

    public static PeachHostRelease crimson() {
        return new PeachHostRelease(PeachCastBalance.CRIMSON, PeachCastBalance.DEFAULT_SWORD_MANA,
                true, false, PeachCastRuntime::castCrimson);
    }

    public static PeachHostRelease returning() {
        return new PeachHostRelease(PeachCastBalance.RETURNING, PeachCastBalance.DEFAULT_SWORD_MANA,
                true, false, PeachCastRuntime::castReturning);
    }

    public static PeachHostRelease wuling() {
        return new PeachHostRelease(PeachCastBalance.WULING, PeachCastBalance.DEFAULT_WULING_MANA,
                false, false, PeachTreeRuntime::open);
    }

    public static PeachHostRelease kurong() {
        return new PeachHostRelease(PeachCastBalance.KURONG, PeachCastBalance.DEFAULT_KURONG_MANA,
                false, false, PeachCastRuntime::castKurong);
    }

    @Override
    public String id() {
        return techniqueId;
    }

    @Override
    public ReleaseKind kind() {
        return role == ChainRole.ACTION ? ReleaseKind.ACTION : ReleaseKind.HIT_VOLUME;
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
    public boolean acceptsInitialAim() {
        return acceptsInitialAim;
    }

    @Override
    public boolean dedicatedInitialAim() {
        return acceptsInitialAim;
    }

    @Override
    public int lifetimeTicks() {
        return lifetime;
    }

    @Override
    public float speed() {
        return 0.0f;
    }

    @Override
    public float thickness() {
        return 0.0f;
    }

    @Override
    public ChainRole role() {
        return role;
    }

    @Override
    public int explicitManaCost() {
        return manaCost;
    }

    @Override
    public int explicitAssemblyCost() {
        return 1;
    }

    @Override
    public boolean requiresHeldSword() {
        return heldSword;
    }

    @Override
    public ConditionalEffect conditionalEffect() {
        return this;
    }

    @Override
    public boolean declaresCapturedHarm() {
        return PeachCastBalance.SNAP.equals(techniqueId)
                || PeachCastBalance.FLYING.equals(techniqueId)
                || PeachCastBalance.GATHERED.equals(techniqueId);
    }

    @Override
    public boolean copiesCoalesce() {
        return true;
    }

    @Override
    public boolean stopsSequence() {
        return true;
    }

    @Override
    public boolean supportsContact() {
        return role == ChainRole.ATTACK;
    }

    @Override
    public boolean supportsStructuralPlanCache() {
        return true;
    }

    @Override
    public ConditionalResult attempt(ServerPlayer caster, UUID operationId, EnchantmentSnapshot contact,
                                     ReleaseInput input, ManaPaymentReceipt receipt) {
        if (caster == null || operationId == null) {
            return ConditionalResult.rejected("没有条件释放");
        }
        ReleaseInput frozen = input == null ? ReleaseInput.BASE : input;
        float multiplier = frozen.sizeMultiplier();
        Vec3 anchor = PeachCastContext.frozenLanding();
        boolean entityLock = entityLockFor(caster);
        LivingEntity locked = acceptsInitialAim && entityLock ? resolveInitialAim(caster) : null;
        float contactDamage = contact == null ? 0f : contact.contactDamage;
        PeachCastContext.bind(new PeachCastContext(frozen, multiplier, anchor, locked, contactDamage, entityLock));
        try {
            return cast.test(caster, operationId) ? ConditionalResult.committed() : ConditionalResult.rejected("这次没有释放");
        } finally {
            PeachCastContext.clear();
        }
    }

    private static boolean entityLockFor(ServerPlayer caster) {
        return PeachCastContext.entityLockRequested();
    }

    private static LivingEntity resolveInitialAim(ServerPlayer caster) {
        LivingEntity locked = LockTargetService.resolve(caster);
        if (locked != null) {
            locked.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0));
        }
        return locked;
    }

    @Override
    public ConditionalResult attempt(ServerPlayer caster, UUID operationId, EnchantmentSnapshot contact,
                                     ReleaseInput input) {
        return attempt(caster, operationId, contact, input, null);
    }
}
