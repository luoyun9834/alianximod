package com.bslx.XueXiMod.status;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.technique.release.fire.ElementDamageScope;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.EntityStruckByLightningEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/** 三级潮湿的反应锁、蒸汽烫伤、导电和冰接口。四级潮湿不进入任何反应。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID)
public final class WetnessReactionService {
    public static final int LOCK_TICKS = 200;
    public static final int LOCKED_CAP = 75;
    public static final int DURATION_CAP = 2400;
    public static final float STEAM_DAMAGE = 4.0F;
    public static final int STEAM_COOLDOWN_TICKS = 20;
    public static final float CONDUCT_DAMAGE = 2.0F;
    public static final int CONDUCT_DURATION_TICKS = 60;
    public static final int CONDUCT_INTERVAL_TICKS = 20;
    public static final int WOOD_BONUS_TICKS = 40;

    private static final String ROOT = "xueximod_wetness_reaction";
    private static final String UNLOCK_TICK = "UnlockTick";
    private static final String STEAM_READY = "SteamReady";
    private static final String CONDUCT_UNTIL = "ConductUntil";
    private static final String CONDUCT_NEXT = "ConductNext";

    private WetnessReactionService() {
    }

    public enum WetnessReactionType {
        FIRE,
        LIGHTNING,
        WOOD,
        ICE
    }

    /** 潮湿清零或实体死亡时丢掉锁、蒸汽冷却和导电节拍。 */
    public static void clear(LivingEntity target) {
        if (target == null) {
            return;
        }
        target.getPersistentData().remove(ROOT);
    }

    public static boolean reactionLocked(LivingEntity target) {
        if (target == null || target.level() == null || target.level().isClientSide()) {
            return false;
        }
        CompoundTag stored = root(target);
        if (stored == null || !stored.contains(UNLOCK_TICK, Tag.TAG_INT)) {
            return false;
        }
        long now = target.level().getGameTime();
        if (now >= stored.getInt(UNLOCK_TICK)) {
            stored.remove(UNLOCK_TICK);
            compact(target, stored);
            return false;
        }
        return true;
    }

    /** 当前反应锁还剩多少刻。没有锁或已经到期时返回 0，不改存储。 */
    public static int remainingLockTicks(LivingEntity target) {
        if (target == null || target.level() == null || target.level().isClientSide()) {
            return 0;
        }
        CompoundTag stored = root(target);
        if (stored == null || !stored.contains(UNLOCK_TICK, Tag.TAG_INT)) {
            return 0;
        }
        long remaining = stored.getInt(UNLOCK_TICK) - target.level().getGameTime();
        if (remaining <= 0L) {
            return 0;
        }
        return remaining > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) remaining;
    }

    /** 把解锁时刻设为现在加上传入的剩余刻。不刷新成满时长，非正数不写。 */
    public static void inheritLock(LivingEntity target, int remainingTicks) {
        if (target == null || target.level() == null || target.level().isClientSide() || remainingTicks <= 0) {
            return;
        }
        long unlock = target.level().getGameTime() + remainingTicks;
        if (unlock > Integer.MAX_VALUE) {
            unlock = Integer.MAX_VALUE;
        }
        CompoundTag stored = ensureRoot(target);
        stored.putInt(UNLOCK_TICK, (int) unlock);
    }

    /** 只有精确湿度还在 51 到 75 时才能开反应。锁着或四级都返回假。 */
    public static boolean acceptsReaction(LivingEntity target) {
        if (target == null || target.level() == null || target.level().isClientSide() || !target.isAlive()) {
            return false;
        }
        int wetness = WetnessState.read(target);
        return wetness >= 51 && wetness <= LOCKED_CAP;
    }

    public static void refreshLock(LivingEntity target) {
        if (target == null || target.level() == null || target.level().isClientSide()) {
            return;
        }
        CompoundTag stored = ensureRoot(target);
        stored.putInt(UNLOCK_TICK, (int) (target.level().getGameTime() + LOCK_TICKS));
    }

    /** 反应锁生效时，新增潮湿只延长剩余时间，精确值停在 75。 */
    public static boolean redirectGrant(LivingEntity target, int added) {
        if (!reactionLocked(target) || added <= 0) {
            return false;
        }
        int current = WetnessState.read(target);
        int clamped = Math.min(LOCKED_CAP, current);
        int remaining = WetnessState.remainingDuration(target);
        int extended = remaining + added * 10;
        if (extended < WetnessState.DURATION_TICKS) {
            extended = WetnessState.DURATION_TICKS;
        }
        if (extended > DURATION_CAP) {
            extended = DURATION_CAP;
        }
        WetnessState.replaceExact(target, clamped, extended);
        return true;
    }

    public static void noteWood(LivingEntity target) {
        if (!acceptsReaction(target)) {
            return;
        }
        refreshLock(target);
    }

    /** 冰反应只留入口。本次不改潮湿，也不上锁。 */
    public static boolean tryTriggerIce(LivingEntity target, @Nullable LivingEntity attacker) {
        return false;
    }

    public static boolean tryTriggerLightning(LivingEntity target, @Nullable LivingEntity attacker) {
        if (!acceptsReaction(target)) {
            return false;
        }
        CompoundTag stored = ensureRoot(target);
        long now = target.level().getGameTime();
        boolean hasUntil = stored.contains(CONDUCT_UNTIL, Tag.TAG_LONG);
        boolean hasNext = stored.contains(CONDUCT_NEXT, Tag.TAG_LONG);
        long previousUntil = hasUntil ? stored.getLong(CONDUCT_UNTIL) : 0L;
        long previousNext = hasNext ? stored.getLong(CONDUCT_NEXT) : Long.MAX_VALUE;
        boolean beatActive = hasUntil && hasNext
                && (now <= previousUntil
                || (previousNext <= previousUntil && now - previousUntil <= CONDUCT_INTERVAL_TICKS));
        stored.putLong(CONDUCT_UNTIL, now + CONDUCT_DURATION_TICKS);
        if (!beatActive) {
            stored.putLong(CONDUCT_NEXT, now + CONDUCT_INTERVAL_TICKS);
        }
        refreshLock(target);
        return true;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onHurt(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        DamageSource source = event.getSource();
        if (event.isCanceled() || target == null || source == null || target.level().isClientSide()) {
            return;
        }
        if (event.getAmount() <= 0.0F) {
            return;
        }
        if (source.is(WetnessDamageTypes.STEAM_SCALD) || source.is(WetnessDamageTypes.CONDUCT)
                || source.is(WetnessDamageTypes.SUFFOCATION)) {
            return;
        }
        if (fireDamage(source)) {
            triggerSteam(target, attacker(source));
            return;
        }
        if (source.is(DamageTypeTags.IS_LIGHTNING)) {
            tryTriggerLightning(target, attacker(source));
        }
    }

    @SubscribeEvent
    public static void onLightning(EntityStruckByLightningEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof LivingEntity target) || target.level().isClientSide()) {
            return;
        }
        LightningBolt lightning = event.getLightning();
        LivingEntity attacker = lightning == null ? null : lightning.getCause();
        tryTriggerLightning(target, attacker);
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity target = event.getEntity();
        if (target == null || target.level().isClientSide() || !target.isAlive()) {
            return;
        }
        if (WetnessState.read(target) <= 0) {
            clear(target);
            return;
        }
        reactionLocked(target);
        pulseConduct(target);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!event.isCanceled()) {
            clear(event.getEntity());
        }
    }

    private static void triggerSteam(LivingEntity target, @Nullable LivingEntity attacker) {
        if (!acceptsReaction(target)) {
            return;
        }
        CompoundTag stored = ensureRoot(target);
        long now = target.level().getGameTime();
        long ready = stored.contains(STEAM_READY, Tag.TAG_LONG) ? stored.getLong(STEAM_READY) : 0L;
        if (now < ready) {
            return;
        }
        stored.putLong(STEAM_READY, now + STEAM_COOLDOWN_TICKS);
        ElementDamageScope.ElementArm neutral = ElementDamageScope.armNeutral();
        ElementDamageScope.Boundary boundary = ElementDamageScope.mark();
        try {
            WetnessDamageTypes.strike(target, attacker, WetnessDamageTypes.STEAM_SCALD, STEAM_DAMAGE);
        } finally {
            ElementDamageScope.restore(boundary);
            ElementDamageScope.disarm(neutral);
        }
        refreshLock(target);
    }

    private static void pulseConduct(LivingEntity target) {
        CompoundTag stored = root(target);
        if (stored == null || !stored.contains(CONDUCT_UNTIL, Tag.TAG_LONG)) {
            return;
        }
        if (!acceptsReaction(target)) {
            discardConduct(target, stored);
            return;
        }
        long now = target.level().getGameTime();
        long until = stored.getLong(CONDUCT_UNTIL);
        long nextPulse = stored.contains(CONDUCT_NEXT, Tag.TAG_LONG) ? stored.getLong(CONDUCT_NEXT) : now;
        int emittedPulses = 0;
        int pulseBudget = CONDUCT_DURATION_TICKS / CONDUCT_INTERVAL_TICKS + 1;
        while (nextPulse <= until && now >= nextPulse && emittedPulses < pulseBudget) {
            long followingPulse = nextPulse + CONDUCT_INTERVAL_TICKS;
            stored.putLong(CONDUCT_NEXT, followingPulse);
            ElementDamageScope.ElementArm neutral = ElementDamageScope.armNeutral();
            ElementDamageScope.Boundary boundary = ElementDamageScope.mark();
            try {
                WetnessDamageTypes.strike(target, null, WetnessDamageTypes.CONDUCT, CONDUCT_DAMAGE);
            } finally {
                ElementDamageScope.restore(boundary);
                ElementDamageScope.disarm(neutral);
            }
            emittedPulses++;
            stored = root(target);
            if (stored == null || !stored.contains(CONDUCT_UNTIL, Tag.TAG_LONG)) {
                return;
            }
            if (!acceptsReaction(target)) {
                discardConduct(target, stored);
                return;
            }
            now = target.level().getGameTime();
            until = stored.getLong(CONDUCT_UNTIL);
            nextPulse = stored.contains(CONDUCT_NEXT, Tag.TAG_LONG) ? stored.getLong(CONDUCT_NEXT) : now;
        }
        if (now > until || (now == until && nextPulse > until)) {
            discardConduct(target, stored);
        }
    }

    private static void discardConduct(LivingEntity target, CompoundTag stored) {
        stored.remove(CONDUCT_UNTIL);
        stored.remove(CONDUCT_NEXT);
        compact(target, stored);
    }

    private static boolean fireDamage(DamageSource source) {
        if (source.is(DamageTypeTags.IS_FIRE)) {
            return true;
        }
        return ElementDamageScope.currentFire(source);
    }

    @Nullable
    private static LivingEntity attacker(DamageSource source) {
        Entity entity = source.getEntity();
        if (entity instanceof LivingEntity living) {
            return living;
        }
        return null;
    }

    @Nullable
    private static CompoundTag root(LivingEntity target) {
        CompoundTag persistent = target.getPersistentData();
        if (!persistent.contains(ROOT, Tag.TAG_COMPOUND)) {
            return null;
        }
        return persistent.getCompound(ROOT);
    }

    private static CompoundTag ensureRoot(LivingEntity target) {
        CompoundTag persistent = target.getPersistentData();
        CompoundTag stored = persistent.getCompound(ROOT);
        persistent.put(ROOT, stored);
        return stored;
    }

    private static void compact(LivingEntity target, CompoundTag stored) {
        if (stored == null || stored.isEmpty()) {
            target.getPersistentData().remove(ROOT);
            return;
        }
        target.getPersistentData().put(ROOT, stored);
    }
}
