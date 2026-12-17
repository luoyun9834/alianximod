package com.bslx.XueXiMod.shu.technique.release.domain.motion;

import com.bslx.XueXiMod.shu.balance.BalanceKeys;
import com.bslx.XueXiMod.shu.technique.release.TechniqueHits;
import com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance;
import com.bslx.XueXiMod.shu.technique.release.deflection.projectile.ArrowBook;
import com.bslx.XueXiMod.shu.technique.release.deflection.projectile.ArrowSupport;
import com.bslx.XueXiMod.shu.technique.release.deflection.projectile.ProjectileStandardCost;
import com.bslx.XueXiMod.shu.technique.release.domain.DomainDefinition;
import com.bslx.XueXiMod.shu.technique.release.domain.DomainInstance;
import com.bslx.XueXiMod.shu.technique.release.domain.DomainService;
import com.bslx.XueXiMod.shu.technique.release.fire.ElementDamageScope;
import com.bslx.XueXiMod.shu.technique.release.momentum.MomentumCreditGate;
import com.bslx.XueXiMod.shu.technique.release.momentum.WaterMomentum;
import com.bslx.XueXiMod.shu.technique.release.relations.HarmPolicy;
import com.bslx.XueXiMod.worldinteraction.WorldInsights;
import com.bslx.XueXiMod.worldinteraction.WorldWater;
import com.bslx.XueXiMod.player.PlayerShuData;
import com.bslx.XueXiMod.status.WetnessState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 旋流的水伤、施湿、坠击、偏转和周期回势。
 * 只处理旋流宿主，不改水幕、水环或通用潮湿命中返势。
 */
public final class VortexWaterRuntime {
    private static final Map<UUID, TornadoMemory> TORNADOES = new HashMap<>();
    private static final Map<UUID, TargetMemory> TARGETS = new HashMap<>();
    private static final Map<UUID, PendingLanding> LANDINGS = new HashMap<>();
    private static final Set<UUID> DEFLECTED = new HashSet<>();
    private static final Set<UUID> RESIDUE_FORMED = new HashSet<>();

    private VortexWaterRuntime() {
    }

    /** 推进卷内周期、脱离豁免和待落地的坠击。空服务端直接返回。 */
    public static void tick(MinecraftServer server) {
        if (server == null) {
            return;
        }
        int now = server.getTickCount();
        Set<UUID> activeHosts = new HashSet<>();
        for (DomainInstance domain : DomainService.active()) {
            if (domain.active() && domain.definition().motionKind() == VolumeMotionKind.VORTEX_HOST) {
                activeHosts.add(domain.instanceId());
            }
        }
        TORNADOES.keySet().removeIf(hostId -> !activeHosts.contains(hostId));
        for (UUID hostId : new ArrayList<>(TORNADOES.keySet())) {
            DomainInstance host = DomainService.find(hostId);
            if (host == null || !host.active()) {
                TORNADOES.remove(hostId);
                continue;
            }
            pulseTornado(server, host, TORNADOES.get(hostId), now);
        }
        for (TargetMemory memory : new ArrayList<>(TARGETS.values())) {
            if (memory.tornadoId != null && !activeHosts.contains(memory.tornadoId)) {
                finishCarry(server, memory, now, true);
                memory.tornadoId = null;
            }
            if (memory.graceUntil <= now && memory.tornadoId == null && memory.carry == null) {
                TARGETS.remove(memory.entityId);
            }
        }
        settleLandings(server, now);
    }

    /** 水龙卷关闭时保留已蓄整秒坠击，不在空中提前结算。 */
    public static void onClose(DomainInstance host) {
        if (host == null) {
            return;
        }
        if (host.instanceId() != null) {
            RESIDUE_FORMED.remove(host.instanceId());
        }
        TornadoMemory tornado = TORNADOES.remove(host.instanceId());
        if (tornado == null) {
            return;
        }
        MinecraftServer server = host.hostLevel() == null ? null : host.hostLevel().getServer();
        int now = server == null ? tornado.openedAt : server.getTickCount();
        for (TargetMemory memory : new ArrayList<>(TARGETS.values())) {
            if (host.instanceId().equals(memory.tornadoId)) {
                finishCarry(server, memory, now, true);
                memory.tornadoId = null;
                memory.graceUntil = now + immunityTicks(host);
            }
        }
    }

    /** 深压落点优先贴地。空领域或没有几何时不成卷。 */
    public static boolean pressureGrounded(DomainInstance host) {
        return covers(host, DomainDefinition.PRESSURE_ID);
    }

    /** 雾雨覆盖或基部有水时成卷。深压优先，不在这里翻案。 */
    public static boolean formsTornado(DomainInstance host) {
        if (host == null || host.geometry() == null || pressureGrounded(host)) {
            return false;
        }
        if (covers(host, DomainDefinition.MIST_ID) || sourceWater(host)) {
            return true;
        }
        return host.instanceId() != null && RESIDUE_FORMED.contains(host.instanceId());
    }

    /** 余泽浅洼单独判断。成卷后由运动宿主消耗，天然水源、桶水和深压仍走原入口。 */
    public static boolean formsFromResidue(DomainInstance host) {
        if (host == null || host.geometry() == null || pressureGrounded(host) || formsTornado(host)) {
            return false;
        }
        return residueShallow(host, false);
    }

    /**
     * 只有这次确认能成卷时才消耗一格浅洼。成功后立即记成已成卷，供偏转读取。
     */
    public static boolean commitResidue(DomainInstance host) {
        if (host == null || host.instanceId() == null || host.geometry() == null || host.hostLevel() == null) {
            return false;
        }
        if (RESIDUE_FORMED.contains(host.instanceId())) {
            return true;
        }
        if (pressureGrounded(host) || covers(host, DomainDefinition.MIST_ID) || sourceWater(host)) {
            return false;
        }
        if (!residueShallow(host, true)) {
            return false;
        }
        RESIDUE_FORMED.add(host.instanceId());
        return true;
    }

    public static void clearTransient() {
        RESIDUE_FORMED.clear();
    }

    /** 大型、Boss 或放不进柱体的目标贴地。普通目标返回假。 */
    public static boolean staysGrounded(Entity entity, AABB union, double bodyRadius, AABB column) {
        if (entity instanceof EnderDragon || entity instanceof WitherBoss || entity instanceof Warden) {
            return true;
        }
        if (entity instanceof Mob mob && mob.getBbWidth() >= 2.0F) {
            return true;
        }
        return !fitsColumn(union, bodyRadius, column);
    }

    /** 脱卷豁免期内不再牵引或托举。 */
    public static boolean immune(Entity entity, int now) {
        TargetMemory memory = entity == null ? null : TARGETS.get(entity.getUUID());
        return memory != null && memory.graceUntil > now;
    }

    /** 当前正在被托举的普通目标数量。 */
    public static int liftedCount(DomainInstance host) {
        if (host == null) {
            return 0;
        }
        int count = 0;
        for (TargetMemory memory : TARGETS.values()) {
            if (host.instanceId().equals(memory.tornadoId) && memory.carry != null) {
                count++;
            }
        }
        return count;
    }

    /** 托举名额已满时返回真。没有领域时不占名额。 */
    public static boolean liftFull(DomainInstance host) {
        return host != null && liftedCount(host) >= liftLimit(host);
    }

    /** 记下一名普通目标开始被托举。已经在托举时不重复记。 */
    public static void beginLift(DomainInstance host, Entity root, int now) {
        if (host == null || root == null) {
            return;
        }
        TargetMemory memory = memory(root.getUUID());
        if (host.instanceId().equals(memory.tornadoId) && memory.carry != null) {
            return;
        }
        memory.tornadoId = host.instanceId();
        memory.carry = new Carry(now, 0);
        welcome(host, root);
    }

    /** 卡墙或撞顶只释放这一个目标，并按已完成整秒保留坠击。 */
    public static void releaseBlocked(DomainInstance host, Entity root, int now) {
        TargetMemory memory = root == null ? null : TARGETS.get(root.getUUID());
        if (memory == null || host == null || !host.instanceId().equals(memory.tornadoId)) {
            return;
        }
        finishCarry(host.hostLevel() == null ? null : host.hostLevel().getServer(), memory, now, false);
        memory.tornadoId = null;
        memory.graceUntil = now + immunityTicks(host);
    }

    /** 正常离开托举。完整 6 秒额外再蓄 2 点坠击。 */
    public static void releaseNaturally(DomainInstance host, Entity root, int now) {
        TargetMemory memory = root == null ? null : TARGETS.get(root.getUUID());
        if (memory == null || host == null || !host.instanceId().equals(memory.tornadoId)) {
            return;
        }
        finishCarry(host.hostLevel() == null ? null : host.hostLevel().getServer(), memory, now, true);
        memory.tornadoId = null;
        memory.graceUntil = now + immunityTicks(host);
    }

    /** 贴地目标也受卷内水伤和施湿，但不蓄坠击。 */
    public static void touchGrounded(DomainInstance host, Entity root) {
        if (host == null || root == null) {
            return;
        }
        TargetMemory memory = memory(root.getUUID());
        memory.tornadoId = host.instanceId();
        welcome(host, root);
    }

    /** 干地每秒 2 点水伤。深压落点改走额外碾磨，不升龙卷，也不计入裸重压。 */
    public static void pulsePlain(DomainInstance host, ServerPlayer owner, List<Entity> found, int now) {
        if (host == null || owner == null || found == null) {
            return;
        }
        TornadoMemory memory = TORNADOES.computeIfAbsent(host.instanceId(), ignored -> new TornadoMemory(host, now));
        if (now < memory.nextPlainAt) {
            return;
        }
        memory.nextPlainAt = now + damageInterval(host);
        float damage = damageAmount(host);
        if (pressureGrounded(host)) {
            damage += grindDamage(owner);
        }
        for (Entity entity : found) {
            if (entity instanceof LivingEntity living && insideColumn(host, living)) {
                hurtWater(living, owner, damage);
            }
        }
    }

    /**
     * 合格弹体按 max(2, ceil(弹伤 / 3)) 完整偏转。
     * 水势不足或重叠龙卷已经处理过时跳过，不关闭龙卷。
     */
    public static boolean deflect(DomainInstance host, ServerPlayer owner, Projectile projectile) {
        if (host == null || owner == null || projectile == null || projectile.noPhysics) {
            return false;
        }
        if (!formsTornado(host) || DEFLECTED.contains(projectile.getUUID()) || !ProjectileStandardCost.canTurn(projectile)) {
            return false;
        }
        float direct = directDamage(projectile);
        if (!(direct > 0.0F)) {
            return false;
        }
        float price = Math.max(minimumDeflectCost(host), (float) Math.ceil(direct / deflectDivisor(host)));
        if (!(WaterMomentum.available(owner) >= price) || !WaterMomentum.settle(owner, price, 0.0F).paid()) {
            return false;
        }
        if (!ProjectileStandardCost.deflect(projectile)) {
            WaterMomentum.settle(owner, 0.0F, price);
            return false;
        }
        DEFLECTED.add(projectile.getUUID());
        return true;
    }

    private static void pulseTornado(MinecraftServer server, DomainInstance host, TornadoMemory tornado, int now) {
        if (tornado == null) {
            return;
        }
        ServerPlayer owner = server.getPlayerList().getPlayer(host.ownerId());
        boolean due = now >= tornado.nextPulseAt;
        if (due) {
            tornado.nextPulseAt = now + damageInterval(host);
        }
        boolean struck = false;
        for (TargetMemory memory : new ArrayList<>(TARGETS.values())) {
            if (!host.instanceId().equals(memory.tornadoId)) {
                continue;
            }
            Entity entity = host.hostLevel() == null ? null : host.hostLevel().getEntity(memory.entityId);
            if (!(entity instanceof LivingEntity living) || !living.isAlive() || !insideColumn(host, living)) {
                finishCarry(server, memory, now, true);
                memory.tornadoId = null;
                memory.graceUntil = now + immunityTicks(host);
                continue;
            }
            if (!due || owner == null) {
                continue;
            }
            if (hurtWater(living, owner, damageAmount(host))) {
                struck = true;
            }
            if (memory.carry != null) {
                int elapsed = Math.max(0, now - memory.carry.startedAt);
                int completed = elapsed / damageInterval(host);
                int fresh = completed - memory.carry.rewardedSeconds;
                if (fresh > 0) {
                    WetnessState.grant(living, fresh * wetnessPerSecond(host));
                    memory.carry.rewardedSeconds = completed;
                }
            }
        }
        if (due && struck && tornado.returned < returnCap(host)) {
            WaterMomentum.credit(owner, returnPerPulse(host));
            tornado.returned++;
        }
    }

    private static void welcome(DomainInstance host, Entity root) {
        if (!(root instanceof LivingEntity living)) {
            return;
        }
        int opened = host.hostLevel() == null || host.hostLevel().getServer() == null
                ? 0 : host.hostLevel().getServer().getTickCount();
        TornadoMemory tornado = TORNADOES.computeIfAbsent(host.instanceId(), ignored -> new TornadoMemory(host, opened));
        if (tornado.welcomed.add(root.getUUID())) {
            WetnessState.grant(living, entryWetness(host));
        }
    }

    private static void finishCarry(MinecraftServer server, TargetMemory memory, int now, boolean allowBonus) {
        if (memory.carry == null) {
            return;
        }
        DomainInstance host = DomainService.find(memory.tornadoId);
        int elapsed = Math.max(0, now - memory.carry.startedAt);
        int interval = damageInterval(host);
        int completed = elapsed / Math.max(1, interval);
        int pending = completed;
        if (allowBonus && host != null && completed >= fullSeconds(host)) {
            pending += fullBonus(host);
        }
        if (pending > 0) {
            PendingLanding landing = LANDINGS.computeIfAbsent(memory.entityId, PendingLanding::new);
            landing.ownerId = host == null ? landing.ownerId : host.ownerId();
            landing.pending += pending;
            landing.openedAt = now;
        }
        memory.carry = null;
        if (server != null) {
            settleLandings(server, now);
        }
    }

    private static void settleLandings(MinecraftServer server, int now) {
        int expiry = 20 * 30;
        for (UUID entityId : new ArrayList<>(LANDINGS.keySet())) {
            PendingLanding landing = LANDINGS.get(entityId);
            Entity entity = findEntity(server, entityId);
            if (landing == null || now - landing.openedAt > expiry) {
                LANDINGS.remove(entityId);
                continue;
            }
            if (!(entity instanceof LivingEntity living) || !living.isAlive() || !living.onGround()) {
                continue;
            }
            ServerPlayer owner = landing.ownerId == null ? null : server.getPlayerList().getPlayer(landing.ownerId);
            if (owner != null && landing.pending > 0) {
                hurtWater(living, owner, landing.pending);
            }
            living.fallDistance = 0.0F;
            LANDINGS.remove(entityId);
        }
    }

    private static boolean hurtWater(LivingEntity target, ServerPlayer owner, float amount) {
        if (target == null || owner == null || amount <= 0.0F || target == owner || HarmPolicy.denies(owner, target)) {
            return false;
        }
        ElementDamageScope.ElementArm water = ElementDamageScope.armWater();
        ElementDamageScope.Boundary boundary = ElementDamageScope.mark();
        MomentumCreditGate.Token gate = MomentumCreditGate.suppress(target);
        try {
            return TechniqueHits.hurt(target, owner, amount);
        } finally {
            gate.close();
            ElementDamageScope.restore(boundary);
            ElementDamageScope.disarm(water);
        }
    }

    private static boolean covers(DomainInstance host, String techniqueId) {
        if (host == null || host.geometry() == null || techniqueId == null) {
            return false;
        }
        Vec3 landing = foot(host);
        for (DomainInstance domain : DomainService.active()) {
            if (!domain.active() || domain.geometry() == null || domain.hostLevel() != host.hostLevel()) {
                continue;
            }
            if (!techniqueId.equals(domain.definition().balanceId())) {
                continue;
            }
            if (domain.geometry().bounds().contains(landing)) {
                return true;
            }
        }
        return false;
    }

    private static boolean sourceWater(DomainInstance host) {
        if (host == null || host.hostLevel() == null || host.geometry() == null) {
            return false;
        }
        ServerLevel level = host.hostLevel();
        AABB bounds = host.geometry().bounds();
        double axisX = (bounds.minX + bounds.maxX) * 0.5D;
        double axisZ = (bounds.minZ + bounds.maxZ) * 0.5D;
        double radius = SpecialBalance.number(DomainDefinition.VORTEX_ID, BalanceKeys.BODY_RADIUS, DomainDefinition.VORTEX_BODY_RADIUS);
        int footY = (int) Math.floor(bounds.minY);
        int firstX = (int) Math.floor(axisX - radius);
        int lastX = (int) Math.floor(axisX + radius);
        int firstZ = (int) Math.floor(axisZ - radius);
        int lastZ = (int) Math.floor(axisZ + radius);
        for (int blockX = firstX; blockX <= lastX; blockX++) {
            for (int blockZ = firstZ; blockZ <= lastZ; blockZ++) {
                double gapX = blockX + 0.5D - axisX;
                double gapZ = blockZ + 0.5D - axisZ;
                if (gapX * gapX + gapZ * gapZ > radius * radius) {
                    continue;
                }
                BlockPos cell = new BlockPos(blockX, footY, blockZ);
                if (level.isLoaded(cell) && level.getFluidState(cell).isSource() && level.getFluidState(cell).is(FluidTags.WATER)) {
                    if (!WorldWater.produced(level, cell)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** 已领悟余泽时，本人浅洼也能成卷。成卷调用传 true，并立刻消耗这一格。 */
    private static boolean residueShallow(DomainInstance host, boolean consume) {
        if (host == null || host.hostLevel() == null || host.geometry() == null || host.ownerId() == null) {
            return false;
        }
        ServerLevel level = host.hostLevel();
        MinecraftServer server = level.getServer();
        ServerPlayer owner = server == null ? null : server.getPlayerList().getPlayer(host.ownerId());
        if (owner == null || !WorldInsights.active(owner, "water_residue")) {
            return false;
        }
        AABB bounds = host.geometry().bounds();
        double axisX = (bounds.minX + bounds.maxX) * 0.5D;
        double axisZ = (bounds.minZ + bounds.maxZ) * 0.5D;
        double radius = SpecialBalance.number(DomainDefinition.VORTEX_ID, BalanceKeys.BODY_RADIUS, DomainDefinition.VORTEX_BODY_RADIUS);
        int footY = (int) Math.floor(bounds.minY);
        int firstX = (int) Math.floor(axisX - radius);
        int lastX = (int) Math.floor(axisX + radius);
        int firstZ = (int) Math.floor(axisZ - radius);
        int lastZ = (int) Math.floor(axisZ + radius);
        for (int blockX = firstX; blockX <= lastX; blockX++) {
            for (int blockZ = firstZ; blockZ <= lastZ; blockZ++) {
                double gapX = blockX + 0.5D - axisX;
                double gapZ = blockZ + 0.5D - axisZ;
                if (gapX * gapX + gapZ * gapZ > radius * radius) {
                    continue;
                }
                BlockPos waterCell = new BlockPos(blockX, footY, blockZ);
                if (!level.isLoaded(waterCell)) {
                    continue;
                }
                BlockPos ground = waterCell.below();
                if (!WorldWater.shallow(level, owner.getUUID(), ground)) {
                    continue;
                }
                return !consume || WorldWater.consumeShallow(level, owner.getUUID(), ground);
            }
        }
        return false;
    }

    private static boolean insideColumn(DomainInstance host, Entity entity) {
        if (host == null || host.geometry() == null || entity == null) {
            return false;
        }
        AABB column = host.geometry().bounds();
        AABB body = entity.getBoundingBox();
        if (body.maxY < column.minY || body.minY > column.maxY) {
            return false;
        }
        double axisX = (column.minX + column.maxX) * 0.5D;
        double axisZ = (column.minZ + column.maxZ) * 0.5D;
        double radius = SpecialBalance.number(DomainDefinition.VORTEX_ID, BalanceKeys.BODY_RADIUS, DomainDefinition.VORTEX_BODY_RADIUS);
        double closestX = Math.max(body.minX, Math.min(axisX, body.maxX));
        double closestZ = Math.max(body.minZ, Math.min(axisZ, body.maxZ));
        double gapX = closestX - axisX;
        double gapZ = closestZ - axisZ;
        return gapX * gapX + gapZ * gapZ <= radius * radius;
    }

    private static boolean fitsColumn(AABB box, double bodyRadius, AABB column) {
        if (box == null || column == null) {
            return false;
        }
        return box.getXsize() <= bodyRadius * 2.0D && box.getZsize() <= bodyRadius * 2.0D
                && box.getYsize() <= column.maxY - column.minY;
    }

    private static float directDamage(Projectile projectile) {
        if (projectile instanceof AbstractArrow arrow && ArrowSupport.supported(arrow) && ArrowBook.hasFrozen(arrow.getPersistentData())) {
            return ArrowBook.remaining(arrow.getPersistentData());
        }
        float quoted = ProjectileStandardCost.deflectPrice(projectile, 0.0F);
        if (!(quoted > 0.0F) || ProjectileStandardCost.DEFLECT_SHARE <= 0.0F) {
            return 0.0F;
        }
        return quoted / ProjectileStandardCost.DEFLECT_SHARE;
    }

    private static Entity findEntity(MinecraftServer server, UUID entityId) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(entityId);
            if (entity != null) {
                return entity;
            }
        }
        return null;
    }

    private static Vec3 foot(DomainInstance host) {
        AABB bounds = host.geometry().bounds();
        return new Vec3((bounds.minX + bounds.maxX) * 0.5D, bounds.minY + 0.05D, (bounds.minZ + bounds.maxZ) * 0.5D);
    }

    private static TargetMemory memory(UUID entityId) {
        return TARGETS.computeIfAbsent(entityId, TargetMemory::new);
    }

        private static int plainInterval() {
        return Math.max(1, SpecialBalance.integer(DomainDefinition.VORTEX_ID, BalanceKeys.VORTEX_DAMAGE_INTERVAL_TICKS, 20));
    }

    private static int damageInterval(DomainInstance host) {
        return Math.max(1, SpecialBalance.integer(balanceId(host), BalanceKeys.VORTEX_DAMAGE_INTERVAL_TICKS, 20));
    }

    private static float damageAmount(DomainInstance host) {
        return (float) SpecialBalance.number(balanceId(host), BalanceKeys.VORTEX_DAMAGE, 2.0D);
    }

    /** 3 + floor(实时水势 / 25)。只读余额，不扣水势。 */
    private static float grindDamage(ServerPlayer owner) {
        float momentum = PlayerShuData.get(owner).getWaterMomentum();
        if (!Float.isFinite(momentum) || momentum <= 0.0F) {
            momentum = 0.0F;
        }
        int divisor = Math.max(1, SpecialBalance.integer(DomainDefinition.PRESSURE_ID,
                DomainDefinition.GRIND_DIVISOR, DomainDefinition.GRIND_DIVISOR_RAW));
        int bonus = (int) Math.floor(momentum / (double) divisor);
        float base = (float) SpecialBalance.number(DomainDefinition.PRESSURE_ID,
                DomainDefinition.GRIND_BASE, DomainDefinition.GRIND_BASE_RAW);
        return base + bonus;
    }

    private static int entryWetness(DomainInstance host) {
        return Math.max(0, SpecialBalance.integer(balanceId(host), BalanceKeys.VORTEX_ENTRY_WETNESS, 20));
    }

    private static int wetnessPerSecond(DomainInstance host) {
        return Math.max(0, SpecialBalance.integer(balanceId(host), BalanceKeys.VORTEX_WETNESS_PER_SECOND, 15));
    }

    private static int fullSeconds(DomainInstance host) {
        return Math.max(1, SpecialBalance.integer(balanceId(host), BalanceKeys.VORTEX_FULL_LIFT_SECONDS, 6));
    }

    private static int fullBonus(DomainInstance host) {
        return Math.max(0, SpecialBalance.integer(balanceId(host), BalanceKeys.VORTEX_FULL_LIFT_BONUS, 2));
    }

    private static int liftLimit(DomainInstance host) {
        return Math.max(0, SpecialBalance.integer(balanceId(host), BalanceKeys.VORTEX_LIFT_LIMIT, 4));
    }

    private static int immunityTicks(DomainInstance host) {
        return Math.max(0, SpecialBalance.integer(balanceId(host), BalanceKeys.VORTEX_REENTRY_IMMUNITY_TICKS, 40));
    }

    private static float returnPerPulse(DomainInstance host) {
        return (float) SpecialBalance.number(balanceId(host), BalanceKeys.VORTEX_RETURN_PER_PULSE, 1.0D);
    }

    private static int returnCap(DomainInstance host) {
        return Math.max(0, SpecialBalance.integer(balanceId(host), BalanceKeys.VORTEX_RETURN_CAP, 6));
    }

    private static float minimumDeflectCost(DomainInstance host) {
        return (float) SpecialBalance.number(balanceId(host), BalanceKeys.VORTEX_DEFLECT_MINIMUM, 2.0D);
    }

    private static float deflectDivisor(DomainInstance host) {
        return Math.max(0.001F, (float) SpecialBalance.number(balanceId(host), BalanceKeys.VORTEX_DEFLECT_DIVISOR, 3.0D));
    }

    private static String balanceId(DomainInstance host) {
        if (host == null || host.definition() == null || host.definition().balanceId().isEmpty()) {
            return DomainDefinition.VORTEX_ID;
        }
        return host.definition().balanceId();
    }

    /** 贴地目标的 40% 减速。只在本拍调用，不写入永久效果。 */
    public static void slowGrounded(LivingEntity living, DomainInstance host) {
        if (living == null || host == null) {
            return;
        }
        int amplifier = Math.max(0, SpecialBalance.integer(balanceId(host), BalanceKeys.VORTEX_GROUND_SLOWNESS_AMPLIFIER, 1));
        living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, amplifier, false, false, true));
    }

    private static final class TornadoMemory {
        private final int openedAt;
        private int nextPulseAt;
        private int nextPlainAt;
        private int returned;
        private final Set<UUID> welcomed = new HashSet<>();

        private TornadoMemory(DomainInstance host, int openedAt) {
            this.openedAt = openedAt;
            this.nextPulseAt = openedAt + damageInterval(host);
            this.nextPlainAt = openedAt + damageInterval(host);
        }
    }

    private static final class TargetMemory {
        private final UUID entityId;
        private UUID tornadoId;
        private Carry carry;
        private int graceUntil;

        private TargetMemory(UUID entityId) {
            this.entityId = entityId;
        }
    }

    private static final class Carry {
        private final int startedAt;
        private int rewardedSeconds;

        private Carry(int startedAt, int rewardedSeconds) {
            this.startedAt = startedAt;
            this.rewardedSeconds = rewardedSeconds;
        }
    }

    private static final class PendingLanding {
        private UUID ownerId;
        private int pending;
        private int openedAt;

        private PendingLanding(UUID entityId) {
        }
    }
}
