package com.bslx.XueXiMod.shu.technique.release.barrier;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.mixin.AreaEffectCloudOwnerAccess;
import com.bslx.XueXiMod.shu.technique.release.deflection.RingAoeBypass;
import com.bslx.XueXiMod.shu.technique.release.momentum.WaterMomentum;
import com.bslx.XueXiMod.status.WetnessState;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingBreatheEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/**
 * 玩家水幕的范围防护和危险云清理。只消耗水势，不回势，水势归零也不撤幕。
 * 水环不走这里。弹体偏转仍由现有宿主按同一弹体只扣一次。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID)
public final class CurtainWard {
    public static final int CLOUD_INTERVAL_TICKS = 10;
    private static final double SEARCH_PADDING = 32.0D;
    private static final double REMAINING_RADIUS_FLOOR = 0.5D;
    private static final double SEPARATION_MARGIN = 0.02D;
    private static final UUID MISSING_ENTITY = new UUID(0L, 0L);

    private static final HashMap<WardShare, Boolean> WARD_SHARES = new HashMap<>();
    private static int wardShareTick = Integer.MIN_VALUE;

    private CurtainWard() {
    }

    /** 清场周期。没清到不扣水势；水势不足则这一周期完全不动云。 */
    public static void maintain(BarrierBody body) {
        if (body == null || !body.advances() || body.level().isClientSide() || body.wall() == null) {
            return;
        }
        if (!(body.level() instanceof ServerLevel level)) {
            return;
        }
        int gameTick = level.getServer().getTickCount();
        if (gameTick < body.nextCloudTick()) {
            return;
        }
        body.scheduleCloudTick(gameTick + CLOUD_INTERVAL_TICKS);
        List<CloudTrim> trims = planTrims(level, body.wall().box());
        if (trims.isEmpty()) {
            return;
        }
        UUID ownerId = body.ownerId();
        ServerPlayer player = ownerId == null ? null : level.getServer().getPlayerList().getPlayer(ownerId);
        if (player == null) {
            return;
        }
        float charge = (float) BarrierDefinition.cloudClearCost();
        if (!WaterMomentum.settle(player, charge, 0.0F).paid()) {
            return;
        }
        for (CloudTrim trim : trims) {
            trim.apply();
        }
    }

    /** 被幕体隔断的爆炸、魔法范围和音爆只取消这个目标。同一次结算按幕主人共用一笔水势。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHurt(LivingHurtEvent event) {
        if (event == null || event.isCanceled() || event.getAmount() <= 0.0F) {
            return;
        }
        LivingEntity target = event.getEntity();
        if (target == null || target.level().isClientSide()) {
            return;
        }
        DamageSource damage = event.getSource();
        if (!RingAoeBypass.matches(damage) || !(target.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 origin = damageOrigin(damage);
        if (origin == null) {
            return;
        }
        Vec3 aimPoint = target.getBoundingBox().getCenter();
        int gameTick = level.getServer().getTickCount();
        if (wardShareTick != gameTick) {
            WARD_SHARES.clear();
            wardShareTick = gameTick;
        }
        UUID sourceId = entityId(damage.getEntity());
        UUID directId = entityId(damage.getDirectEntity());
        String damageId = damage.getMsgId();
        if (damageId == null || damageId.isBlank()) {
            damageId = "unspecified";
        }
        boolean covered = false;
        HashSet<UUID> seenOwners = new HashSet<>();
        for (BarrierBody body : BarrierService.active()) {
            if (!severs(body, target, origin, aimPoint)) {
                continue;
            }
            UUID ownerId = body.ownerId();
            if (ownerId == null || !seenOwners.add(ownerId)) {
                continue;
            }
            if (ownerCovers(level, ownerId, sourceId, directId, damageId)) {
                covered = true;
                break;
            }
        }
        if (covered) {
            event.setCanceled(true);
        }
    }

    /** 连续浸没到结算前一刻后停止回气。未到四级才拦截；四级仍走原有窒息。 */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onBreathe(LivingBreatheEvent event) {
        if (event == null) {
            return;
        }
        LivingEntity creature = event.getEntity();
        if (creature == null || creature.level().isClientSide()) {
            return;
        }
        if (WetnessState.tierOf(WetnessState.read(creature)) >= 4) {
            return;
        }
        if (!CurtainMotion.suppressesRefill(creature)) {
            return;
        }
        event.setCanRefillAir(false);
    }

    private static boolean ownerCovers(ServerLevel level, UUID ownerId, UUID sourceId, UUID directId, String damageId) {
        WardShare share = new WardShare(ownerId, sourceId, directId, damageId);
        Boolean cached = WARD_SHARES.get(share);
        if (cached != null) {
            return cached;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(ownerId);
        if (player == null) {
            WARD_SHARES.put(share, Boolean.FALSE);
            return false;
        }
        float charge = (float) BarrierDefinition.areaWardCost();
        boolean paid = WaterMomentum.settle(player, charge, 0.0F).paid();
        WARD_SHARES.put(share, paid);
        return paid;
    }

    private static boolean severs(BarrierBody body, LivingEntity target, Vec3 origin, Vec3 aimPoint) {
        if (body == null || !body.advances() || !body.active() || body.wall() == null || body.level() != target.level()) {
            return false;
        }
        return body.wall().interiorLength(origin, aimPoint) > AxisAlignedWall.CROSS_EPSILON;
    }

    private static Vec3 damageOrigin(DamageSource damage) {
        Vec3 marked = damage.getSourcePosition();
        if (marked != null) {
            return marked;
        }
        Entity cause = damage.getEntity();
        return cause == null ? null : cause.position();
    }

    private static UUID entityId(Entity entity) {
        return entity == null ? MISSING_ENTITY : entity.getUUID();
    }

    private static List<CloudTrim> planTrims(ServerLevel level, AABB curtain) {
        ArrayList<CloudTrim> trims = new ArrayList<>();
        AABB search = curtain.inflate(SEARCH_PADDING);
        for (AreaEffectCloud cloud : level.getEntitiesOfClass(AreaEffectCloud.class, search, Entity::isAlive)) {
            if (!hazardCloud(cloud)) {
                continue;
            }
            CloudTrim trim = trimCloud(cloud, curtain);
            if (trim != null) {
                trims.add(trim);
            }
        }
        return trims;
    }

    private static boolean hazardCloud(AreaEffectCloud cloud) {
        ParticleOptions particle = cloud.getParticle();
        if (particle != null && particle.getType() == ParticleTypes.DRAGON_BREATH) {
            return true;
        }
        if (cloud.getPotion() != null && cloud.getPotion() != Potions.EMPTY) {
            return true;
        }
        if (particle == null || particle.getType() != ParticleTypes.ENTITY_EFFECT) {
            return false;
        }
        List<MobEffectInstance> effects = ((AreaEffectCloudOwnerAccess) cloud).xuexiEffects();
        return effects != null && !effects.isEmpty();
    }

    private static CloudTrim trimCloud(AreaEffectCloud cloud, AABB curtain) {
        double radius = cloud.getRadius();
        if (radius <= 0.0D) {
            return null;
        }
        double centerX = cloud.getX();
        double centerY = cloud.getY();
        double centerZ = cloud.getZ();
        double cloudTop = centerY + AreaEffectCloud.HEIGHT;
        if (cloudTop <= curtain.minY || centerY >= curtain.maxY) {
            return null;
        }
        boolean centerInside = centerX >= curtain.minX && centerX <= curtain.maxX
                && centerY >= curtain.minY && centerY <= curtain.maxY
                && centerZ >= curtain.minZ && centerZ <= curtain.maxZ;
        if (centerInside) {
            return CloudTrim.remove(cloud);
        }
        double closestX = clampTo(centerX, curtain.minX, curtain.maxX);
        double closestZ = clampTo(centerZ, curtain.minZ, curtain.maxZ);
        double offsetX = centerX - closestX;
        double offsetZ = centerZ - closestZ;
        double distanceSquared = offsetX * offsetX + offsetZ * offsetZ;
        if (distanceSquared <= 1.0E-8D) {
            return capOutside(cloud, curtain, centerX, centerZ, radius);
        }
        double distance = Math.sqrt(distanceSquared);
        if (distance >= radius) {
            return null;
        }
        double outwardX = offsetX / distance;
        double outwardZ = offsetZ / distance;
        double farX = centerX + outwardX * radius;
        double farZ = centerZ + outwardZ * radius;
        double spanX = farX - closestX;
        double spanZ = farZ - closestZ;
        double span = Math.sqrt(spanX * spanX + spanZ * spanZ);
        double nextRadius = span * 0.5D - SEPARATION_MARGIN;
        double nextX = closestX + outwardX * (nextRadius + SEPARATION_MARGIN);
        double nextZ = closestZ + outwardZ * (nextRadius + SEPARATION_MARGIN);
        if (nextRadius >= REMAINING_RADIUS_FLOOR && !circleHits(nextX, nextZ, nextRadius, curtain)) {
            return CloudTrim.move(cloud, nextX, nextZ, (float) nextRadius);
        }
        double safeRadius = distance - SEPARATION_MARGIN;
        if (safeRadius < REMAINING_RADIUS_FLOOR) {
            return CloudTrim.remove(cloud);
        }
        return CloudTrim.move(cloud, centerX, centerZ, (float) safeRadius);
    }

    /** 云心在幕的水平足迹内、但还没进幕体时，只保留幕外的那一侧。 */
    private static CloudTrim capOutside(AreaEffectCloud cloud, AABB curtain, double centerX, double centerZ, double radius) {
        double westInset = centerX - curtain.minX;
        double eastInset = curtain.maxX - centerX;
        double northInset = centerZ - curtain.minZ;
        double southInset = curtain.maxZ - centerZ;
        double nearestInset = westInset;
        double outwardX = -1.0D;
        double outwardZ = 0.0D;
        double edgeX = curtain.minX;
        double edgeZ = centerZ;
        if (eastInset < nearestInset) {
            nearestInset = eastInset;
            outwardX = 1.0D;
            outwardZ = 0.0D;
            edgeX = curtain.maxX;
            edgeZ = centerZ;
        }
        if (northInset < nearestInset) {
            nearestInset = northInset;
            outwardX = 0.0D;
            outwardZ = -1.0D;
            edgeX = centerX;
            edgeZ = curtain.minZ;
        }
        if (southInset < nearestInset) {
            nearestInset = southInset;
            outwardX = 0.0D;
            outwardZ = 1.0D;
            edgeX = centerX;
            edgeZ = curtain.maxZ;
        }
        double outside = radius - nearestInset;
        double nextRadius = outside * 0.5D - SEPARATION_MARGIN;
        if (nextRadius < REMAINING_RADIUS_FLOOR) {
            return CloudTrim.remove(cloud);
        }
        double nextX = edgeX + outwardX * (nextRadius + SEPARATION_MARGIN);
        double nextZ = edgeZ + outwardZ * (nextRadius + SEPARATION_MARGIN);
        return CloudTrim.move(cloud, nextX, nextZ, (float) nextRadius);
    }

    private static boolean circleHits(double pointX, double pointZ, double radius, AABB curtain) {
        double nearestX = clampTo(pointX, curtain.minX, curtain.maxX);
        double nearestZ = clampTo(pointZ, curtain.minZ, curtain.maxZ);
        double deltaX = pointX - nearestX;
        double deltaZ = pointZ - nearestZ;
        return deltaX * deltaX + deltaZ * deltaZ < radius * radius;
    }

    private static double clampTo(double value, double lower, double upper) {
        if (value < lower) {
            return lower;
        }
        if (value > upper) {
            return upper;
        }
        return value;
    }

    private record WardShare(UUID ownerId, UUID sourceId, UUID directId, String damageId) {
    }

    private static final class CloudTrim {
        private final AreaEffectCloud cloud;
        private final boolean removeCloud;
        private final double nextX;
        private final double nextZ;
        private final float nextRadius;

        private CloudTrim(AreaEffectCloud cloud, boolean removeCloud, double nextX, double nextZ, float nextRadius) {
            this.cloud = cloud;
            this.removeCloud = removeCloud;
            this.nextX = nextX;
            this.nextZ = nextZ;
            this.nextRadius = nextRadius;
        }

        private static CloudTrim remove(AreaEffectCloud cloud) {
            return new CloudTrim(cloud, true, cloud.getX(), cloud.getZ(), cloud.getRadius());
        }

        private static CloudTrim move(AreaEffectCloud cloud, double nextX, double nextZ, float nextRadius) {
            return new CloudTrim(cloud, false, nextX, nextZ, nextRadius);
        }

        private void apply() {
            if (cloud == null || !cloud.isAlive()) {
                return;
            }
            if (removeCloud) {
                cloud.discard();
                return;
            }
            cloud.setPos(nextX, cloud.getY(), nextZ);
            cloud.setRadius(nextRadius);
        }
    }
}
