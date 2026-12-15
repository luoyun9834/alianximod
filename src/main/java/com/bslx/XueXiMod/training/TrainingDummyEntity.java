package com.bslx.XueXiMod.training;

import com.bslx.XueXiMod.network.TrainingDummyReportPacket;
import com.bslx.XueXiMod.network.TrainingDummyDpsPacket;
import com.bslx.XueXiMod.network.TrainingDetailPacket;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueManager;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 可进入完整索敌和打击路径的静止存活生物。
 * 每个假人按施术者和根释放各保一份账，同显示名的术式在份内合并。
 */
public class TrainingDummyEntity extends Mob {
    private static final int HEAD_KEEP_TICKS = 50;
    private static final int REPORT_KEEP_TICKS = 1200;
    private static final int MAXIMUM_REPORTS = 24;
    private static final int MAXIMUM_ROWS = 7;
    private static final int HEAD_DATA_ROWS = 6;
    private static final int MAXIMUM_ELEMENTS = 6;
    private static final int MAXIMUM_TEXT = 96;
    private static final int DPS_WINDOW_TICKS = 20;
    private static final int DPS_IDLE_TICKS = 15 * 20;
    private static final UUID ENVIRONMENT = new UUID(0L, 0L);
    private static final double DISPLAY_STEP = 100.0D;
    private static final double SMALLEST_SHOWN = 0.01D;

    private final Map<ReportKey, CastReport> reports = new HashMap<>();
    private final Map<UUID, PlayerPace> paces = new HashMap<>();
    private final Map<UUID, VisibleFeed> feeds = new HashMap<>();
    private long visibleSequence;
    private boolean reportsDirty;
    private final TrainingStrikeLog strikeLog = new TrainingStrikeLog();
    @Nullable
    private UUID ownerId;
    private boolean trainingLethalGuard;
    private boolean knockbackTesting;
    @Nullable
    private ResourceKey<Level> knockbackOriginDimension;
    private double knockbackOriginX;
    private double knockbackOriginY;
    private double knockbackOriginZ;
    private float knockbackOriginYaw;

    public TrainingDummyEntity(EntityType<? extends TrainingDummyEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.setNoAi(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 1024.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.0D)
                .add(Attributes.FOLLOW_RANGE, 16.0D);
    }

    @Nullable
    public static TrainingDummyEntity createAt(ServerLevel level, Vec3 location, float bodyYaw, @Nullable UUID owner) {
        TrainingDummyEntity dummy = TrainingDummyTypes.TRAINING_DUMMY.get().create(level);
        if (dummy == null) {
            return null;
        }
        dummy.moveTo(location.x, location.y, location.z, bodyYaw, 0.0F);
        dummy.setYBodyRot(bodyYaw);
        dummy.setYHeadRot(bodyYaw);
        dummy.ownerId = owner;
        return dummy;
    }

    @Override
    public void onAddedToWorld() {
        super.onAddedToWorld();
        TrainingDummyRegistry.admit(this);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            return;
        }
        if (!this.knockbackTesting) {
            this.setDeltaMovement(Vec3.ZERO);
            this.fallDistance = 0.0F;
        }
        this.dropExpiredReports();
        this.dropIdlePaces();
        this.strikeLog.prune(this.level().getGameTime());
        if (this.reportsDirty) {
            this.publishDirtyReports();
        }
    }

    public boolean knockbackTesting() {
        return this.knockbackTesting;
    }

    public boolean hasKnockbackOrigin() {
        return this.knockbackOriginDimension != null;
    }

    /** 开启一次只记录当前脚位。重复开启保留已有原点。 */
    public boolean beginKnockbackTesting() {
        if (this.level().isClientSide() || !this.isAlive() || this.isRemoved()) {
            return false;
        }
        if (!this.rememberKnockbackOrigin()) {
            return false;
        }
        this.knockbackTesting = true;
        this.applyKnockbackTestingState();
        return true;
    }

    public boolean endKnockbackTesting() {
        if (this.level().isClientSide() || !this.isAlive() || this.isRemoved()) {
            return false;
        }
        this.knockbackTesting = false;
        this.applyKnockbackTestingState();
        return this.restoreKnockbackOrigin();
    }

    public boolean restoreKnockbackOrigin() {
        if (this.level().isClientSide() || !this.isAlive() || this.isRemoved()
                || !(this.level() instanceof ServerLevel level) || this.knockbackOriginDimension == null
                || !level.dimension().equals(this.knockbackOriginDimension)) {
            return false;
        }
        this.fallDistance = 0.0F;
        this.setDeltaMovement(Vec3.ZERO);
        this.hasImpulse = true;
        this.hurtMarked = true;
        this.teleportTo(this.knockbackOriginX, this.knockbackOriginY, this.knockbackOriginZ);
        this.setYRot(this.knockbackOriginYaw);
        this.setYBodyRot(this.knockbackOriginYaw);
        this.setYHeadRot(this.knockbackOriginYaw);
        this.setDeltaMovement(Vec3.ZERO);
        this.fallDistance = 0.0F;
        this.hasImpulse = true;
        this.hurtMarked = true;
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        this.trainingLethalGuard = true;
        try {
            return TrainingDamage.receive(this, source, amount, () -> super.hurt(source, amount));
        } finally {
            this.trainingLethalGuard = false;
            this.restoreTrainingLife();
        }
    }

    @Override
    public void setHealth(float health) {
        if (this.trainingLethalGuard && health <= 0.0F) {
            health = 1.0F;
        }
        super.setHealth(health);
    }

    @Override
    public void die(DamageSource source) {
        if (this.keepsTrainingLife()) {
            this.restoreTrainingLife();
            return;
        }
        super.die(source);
    }

    @Override
    public void kill() {
        if (this.keepsTrainingLife()) {
            this.restoreTrainingLife();
            return;
        }
        super.kill();
    }

    private boolean keepsTrainingLife() {
        return this.trainingLethalGuard || this.getPersistentData().getBoolean("xueximod_training_target");
    }

    private void restoreTrainingLife() {
        if (!this.keepsTrainingLife()) {
            return;
        }
        if (this.getRemovalReason() != null && this.getRemovalReason() != Entity.RemovalReason.KILLED) {
            return;
        }
        if (this.getRemovalReason() == Entity.RemovalReason.KILLED) {
            this.revive();
        }
        this.dead = false;
        this.deathTime = 0;
        if (this.getHealth() < 1.0F) {
            boolean previousGuard = this.trainingLethalGuard;
            this.trainingLethalGuard = false;
            this.setHealth(Math.max(1.0F, this.getMaxHealth()));
            this.trainingLethalGuard = previousGuard;
        }
        this.hurtTime = 10;
        this.hurtDuration = 10;
    }

    public void markPersistentTrainingTarget(boolean enabled) {
        if (enabled) {
            this.getPersistentData().putBoolean("xueximod_training_target", true);
        } else {
            this.getPersistentData().remove("xueximod_training_target");
        }
    }

    public void assignTrainingGeneration(int generation) {
        this.getPersistentData().putInt(TrainingDummyGeneration.ENTITY_TAG, generation);
    }

    @Nullable
    public UUID ownerId() {
        return this.ownerId;
    }

    /** 记入一份已核准且已按权重分摊的直接术式伤害。 */
    public void acceptDirectHit(TrainingDamage.Part part, float committedDirectAmount) {
        if (part == null || this.level().isClientSide() || !Float.isFinite(committedDirectAmount)
                || committedDirectAmount <= 0.0F || part.casterId() == null || part.castId() == null) {
            return;
        }
        String techniqueId = clip(part.techniqueId());
        if (techniqueId.isEmpty()) {
            return;
        }
        ReportKey key = new ReportKey(part.casterId(), part.castId());
        if (this.reports.size() >= MAXIMUM_REPORTS && !this.reports.containsKey(key)) {
            this.dropOldestReport();
        }
        long castOrder = TrainingDamage.castOrder(part.castId());
        CastReport report = this.reports.computeIfAbsent(key,
                ignored -> new CastReport(part.castId(), castOrder, TrainingDamage.roundOrder(part.castId()),
                        this.level().getGameTime()));
        ElementView element = ElementView.resolve(part.element(), techniqueId);
        report.accept(techniqueName(techniqueId), element, committedDirectAmount, this.level().getGameTime());
        this.notePace(part.casterId(), committedDirectAmount, this.level().getGameTime());
        this.touchFeed(part.casterId(), report, this.level().getGameTime());
        this.reportsDirty = true;
    }

    /**
     * 没有术式份额的已提交原版伤害。玩家来源归该玩家，没有玩家来源归环境。
     * 同一来源同名合并，不同来源各占一份可见报告。
     */
    public void acceptVanillaHit(@Nullable UUID playerId, String messageId, float committedAmount) {
        if (this.level().isClientSide() || !Float.isFinite(committedAmount) || committedAmount <= 0.0F) {
            return;
        }
        UUID owner = playerId == null ? ENVIRONMENT : playerId;
        String shownName = clip(messageId);
        if (shownName.isEmpty()) {
            shownName = "generic";
        }
        long now = this.level().getGameTime();
        ReportKey key = new ReportKey(owner, vanillaCast(owner));
        if (this.reports.size() >= MAXIMUM_REPORTS && !this.reports.containsKey(key)) {
            this.dropOldestReport();
        }
        CastReport report = this.reports.computeIfAbsent(key,
                ignored -> new CastReport(key.castId(), 0L, 0L, now));
        report.accept(shownName, ElementView.vanilla(shownName), committedAmount, now);
        this.notePace(owner, committedAmount, now);
        this.touchFeed(owner, report, now);
        this.reportsDirty = true;
    }

    /** 同一次术式 hurt 的直接份额合成一条明细，不把附加单独开行。 */
    public void recordTechniqueStrike(List<TrainingStrikeLog.Share> shares) {
        if (this.level().isClientSide() || shares == null || shares.isEmpty()) {
            return;
        }
        this.strikeLog.addTechnique(this.level().getGameTime(), shares);
    }

    /** 原版正伤害一条明细。武器只接受调用时已经冻结的快照。 */
    public void recordVanillaStrike(@Nullable UUID playerId, String messageId, float committedAmount,
                                    TrainingStrikeLog.Weapon weapon) {
        if (this.level().isClientSide()) {
            return;
        }
        this.strikeLog.addVanilla(playerId == null ? ENVIRONMENT : playerId, this.level().getGameTime(),
                messageId, committedAmount, weapon);
    }

    private static UUID vanillaCast(UUID owner) {
        return UUID.nameUUIDFromBytes(("training-vanilla/" + owner).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private void notePace(UUID playerId, float amount, long now) {
        if (playerId == null || !Float.isFinite(amount) || amount <= 0.0F) {
            return;
        }
        PlayerPace pace = this.paces.computeIfAbsent(playerId, PlayerPace::new);
        if (pace.lastTick >= 0L && now - pace.lastTick > DPS_IDLE_TICKS) {
            pace.reset();
        }
        pace.total += amount;
        if (pace.startedTick < 0L) {
            pace.startedTick = now;
        }
        pace.lastTick = now;
        pace.revision++;
        pace.dirty = true;
    }

    private void touchFeed(UUID owner, CastReport report, long now) {
        if (owner == null || report == null) {
            return;
        }
        VisibleFeed feed = this.feeds.computeIfAbsent(owner, VisibleFeed::new);
        feed.report = report;
        feed.updatedTick = now;
        this.visibleSequence++;
        feed.sequence = this.visibleSequence;
        feed.dirty = true;
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!TrainingDummyInteraction.readsReport(player, hand)) {
            return InteractionResult.PASS;
        }
        if (this.level().isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        if (TrainingDummyInteraction.recoversDummy(player)) {
            return this.recover(serverPlayer);
        }
        this.sendCurrentReport(serverPlayer);
        return InteractionResult.CONSUME;
    }

    private InteractionResult recover(ServerPlayer player) {
        if (this.ownerId != null && !this.ownerId.equals(player.getUUID())) {
            return InteractionResult.FAIL;
        }
        if (!player.getAbilities().instabuild) {
            ItemStack returned = new ItemStack(com.bslx.XueXiMod.item.ModItems.TRAINING_DUMMY.get());
            if (!player.getInventory().add(returned)) {
                return InteractionResult.FAIL;
            }
        }
        this.discard();
        return InteractionResult.CONSUME;
    }

    private void sendCurrentReport(ServerPlayer player) {
        List<Component> lines = new ArrayList<>(TrainingStrikeText.lines(
                this.strikeLog.panel(player.getUUID(), this.level().getGameTime())));
        lines.add(Component.translatable("message.xueximod.training_dummy.resources")
                .withStyle(ChatFormatting.GOLD));
        ServerLevel level = this.level() instanceof ServerLevel serverLevel ? serverLevel : null;
        for (Component line : TrainingResourceRegistry.lines(player, this, level)) {
            lines.add(line);
        }
        TrainingDetailPacket.send(player, lines);
    }

    @Nullable
    private VisibleFeed latestVisibleFeed() {
        VisibleFeed latest = null;
        for (VisibleFeed feed : this.feeds.values()) {
            if (feed == null || feed.report == null || feed.updatedTick < 0L) {
                continue;
            }
            if (latest == null || feed.sequence > latest.sequence) {
                latest = feed;
            }
        }
        return latest;
    }

    private void publishDirtyReports() {
        if (!(this.level() instanceof ServerLevel level) || level.getServer() == null) {
            return;
        }
        boolean waiting = false;
        long now = level.getGameTime();
        List<VisibleFeed> pending = new ArrayList<>(this.feeds.values());
        pending.sort(Comparator.comparingLong(feed -> feed == null ? Long.MAX_VALUE : feed.sequence));
        for (VisibleFeed feed : pending) {
            if (feed == null || feed.report == null || !feed.dirty || feed.publishedSequence == feed.sequence) {
                if (feed != null) {
                    feed.dirty = false;
                }
                continue;
            }
            if (now - feed.updatedTick > HEAD_KEEP_TICKS) {
                feed.dirty = false;
                continue;
            }
            List<ServerPlayer> viewers = this.viewersFor(level, feed.owner);
            if (viewers.isEmpty()) {
                waiting = true;
                continue;
            }
            long sequence = feed.sequence;
            feed.publishedSequence = sequence;
            feed.dirty = false;
            List<Component> lines = feed.report.headLines();
            for (ServerPlayer viewer : viewers) {
                TrainingDummyReportPacket.send(viewer, this, viewer.getUUID(),
                        feed.report.castOrder, feed.report.roundOrder, feed.report.reportId, sequence, lines);
                this.sendPace(viewer, feed.owner, sequence);
            }
        }
        this.reportsDirty = waiting;
    }

    private void sendPace(ServerPlayer viewer, UUID owner, long sequence) {
        PlayerPace pace = this.paces.get(owner);
        if (pace == null) {
            return;
        }
        long now = this.level().getGameTime();
        if (pace.startedTick < 0L || pace.total <= 0.0D || now - pace.lastTick > DPS_IDLE_TICKS) {
            return;
        }
        long elapsed = Math.max(DPS_WINDOW_TICKS, now - pace.startedTick);
        double perSecond = pace.total * DPS_WINDOW_TICKS / elapsed;
        TrainingDummyDpsPacket.send(viewer, this, sequence, perSecond);
    }

    private List<ServerPlayer> viewersFor(ServerLevel level, UUID owner) {
        List<ServerPlayer> viewers = new ArrayList<>();
        double reach = this.getType().clientTrackingRange() * 16.0D;
        double reachSquared = reach * reach;
        for (ServerPlayer player : level.players()) {
            if (!this.canReceive(level, player) || player.distanceToSqr(this) > reachSquared) {
                continue;
            }
            if (ENVIRONMENT.equals(owner) || player.getUUID().equals(owner)) {
                viewers.add(player);
            }
        }
        return viewers;
    }

    private boolean canReceive(ServerLevel level, @Nullable ServerPlayer player) {
        return player != null && player.level() == level && player.isAlive() && !player.hasDisconnected();
    }

    private void dropExpiredReports() {
        long now = this.level().getGameTime();
        Iterator<CastReport> iterator = this.reports.values().iterator();
        while (iterator.hasNext()) {
            if (now - iterator.next().updatedTick > REPORT_KEEP_TICKS) {
                iterator.remove();
            }
        }
        while (this.reports.size() > MAXIMUM_REPORTS) {
            this.dropOldestReport();
        }
    }

    private void dropIdlePaces() {
        long now = this.level().getGameTime();
        this.paces.values().removeIf(pace -> pace.lastTick >= 0L && now - pace.lastTick > DPS_IDLE_TICKS);
        this.feeds.values().removeIf(feed -> feed.updatedTick >= 0L && now - feed.updatedTick > DPS_IDLE_TICKS);
    }

    private void dropOldestReport() {
        ReportKey oldest = null;
        long oldestOrder = Long.MAX_VALUE;
        long oldestRound = Long.MAX_VALUE;
        long oldestRevision = Long.MAX_VALUE;
        for (Map.Entry<ReportKey, CastReport> entry : this.reports.entrySet()) {
            CastReport report = entry.getValue();
            if (report.castOrder < oldestOrder
                    || (report.castOrder == oldestOrder && report.roundOrder < oldestRound)
                    || (report.castOrder == oldestOrder && report.roundOrder == oldestRound
                    && report.revision < oldestRevision)) {
                oldest = entry.getKey();
                oldestOrder = report.castOrder;
                oldestRound = report.roundOrder;
                oldestRevision = report.revision;
            }
        }
        if (oldest != null) {
            this.reports.remove(oldest);
        }
    }

    @Override
    public boolean isPushable() {
        return this.knockbackTesting && super.isPushable();
    }

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean isAttackable() {
        return true;
    }

    @Override
    public boolean canBeHitByProjectile() {
        return true;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean isPersistenceRequired() {
        return true;
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public void knockback(double strength, double xRatio, double zRatio) {
        if (this.knockbackTesting) {
            super.knockback(strength, xRatio, zRatio);
        }
    }

    @Override
    public void push(Entity entity) {
        if (this.knockbackTesting) {
            super.push(entity);
        }
    }

    @Override
    protected void doPush(Entity entity) {
        if (this.knockbackTesting) {
            super.doPush(entity);
        }
    }

    @Override
    public void push(double offsetX, double offsetY, double offsetZ) {
        if (this.knockbackTesting) {
            super.push(offsetX, offsetY, offsetZ);
        }
    }

    @Override
    public void travel(Vec3 travelVector) {
        if (this.knockbackTesting) {
            super.travel(new Vec3(0.0D, travelVector == null ? 0.0D : travelVector.y, 0.0D));
            return;
        }
        this.setDeltaMovement(Vec3.ZERO);
    }

    @Override
    public void aiStep() {
        if (this.knockbackTesting) {
            this.setSpeed(0.0F);
            this.setXxa(0.0F);
            this.setYya(0.0F);
            this.setZza(0.0F);
            super.aiStep();
            return;
        }
        this.setDeltaMovement(Vec3.ZERO);
        super.aiStep();
        this.setDeltaMovement(Vec3.ZERO);
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return EntityDimensions.scalable(0.7F, 1.8F);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (this.getPersistentData().contains(TrainingDummyGeneration.ENTITY_TAG)) {
            tag.putInt(TrainingDummyGeneration.ENTITY_TAG,
                    this.getPersistentData().getInt(TrainingDummyGeneration.ENTITY_TAG));
        }
        if (this.ownerId != null) {
            tag.putUUID("TrainingOwner", this.ownerId);
        }
        tag.putBoolean("TrainingKnockbackTesting", this.knockbackTesting);
        if (this.knockbackOriginDimension != null) {
            tag.putString("TrainingKnockbackDimension", this.knockbackOriginDimension.location().toString());
            tag.putDouble("TrainingKnockbackX", this.knockbackOriginX);
            tag.putDouble("TrainingKnockbackY", this.knockbackOriginY);
            tag.putDouble("TrainingKnockbackZ", this.knockbackOriginZ);
            tag.putFloat("TrainingKnockbackYaw", this.knockbackOriginYaw);
        }
        ListTag saved = new ListTag();
        for (Map.Entry<ReportKey, CastReport> entry : this.reports.entrySet()) {
            saved.add(entry.getValue().save(entry.getKey()));
        }
        tag.put("TrainingReports", saved);
        ListTag paceTags = new ListTag();
        for (PlayerPace pace : this.paces.values()) {
            paceTags.add(pace.save(this.level().getGameTime()));
        }
        tag.put("TrainingPaces", paceTags);
        tag.putLong("TrainingVisibleSequence", this.visibleSequence);
        tag.put("TrainingStrikes", this.strikeLog.save());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains(TrainingDummyGeneration.ENTITY_TAG, net.minecraft.nbt.Tag.TAG_INT)) {
            this.getPersistentData().putInt(TrainingDummyGeneration.ENTITY_TAG,
                    tag.getInt(TrainingDummyGeneration.ENTITY_TAG));
        } else {
            this.getPersistentData().remove(TrainingDummyGeneration.ENTITY_TAG);
        }
        this.ownerId = tag.hasUUID("TrainingOwner") ? tag.getUUID("TrainingOwner") : null;
        this.knockbackTesting = tag.getBoolean("TrainingKnockbackTesting");
        this.knockbackOriginDimension = null;
        if (tag.contains("TrainingKnockbackDimension", Tag.TAG_STRING)) {
            ResourceLocation location = ResourceLocation.tryParse(tag.getString("TrainingKnockbackDimension"));
            if (location != null && Double.isFinite(tag.getDouble("TrainingKnockbackX"))
                    && Double.isFinite(tag.getDouble("TrainingKnockbackY"))
                    && Double.isFinite(tag.getDouble("TrainingKnockbackZ"))
                    && Float.isFinite(tag.getFloat("TrainingKnockbackYaw"))) {
                this.knockbackOriginDimension = ResourceKey.create(Registries.DIMENSION, location);
                this.knockbackOriginX = tag.getDouble("TrainingKnockbackX");
                this.knockbackOriginY = tag.getDouble("TrainingKnockbackY");
                this.knockbackOriginZ = tag.getDouble("TrainingKnockbackZ");
                this.knockbackOriginYaw = tag.getFloat("TrainingKnockbackYaw");
            }
        }
        if (this.knockbackTesting && this.knockbackOriginDimension == null) {
            this.knockbackTesting = false;
        }
        this.applyKnockbackTestingState();
        this.reports.clear();
        ListTag saved = tag.getList("TrainingReports", Tag.TAG_COMPOUND);
        int count = Math.min(saved.size(), MAXIMUM_REPORTS);
        for (int index = 0; index < count; index++) {
            CompoundTag reportTag = saved.getCompound(index);
            ReportKey key = ReportKey.read(reportTag);
            CastReport report = CastReport.read(reportTag);
            if (key != null && report != null) {
                this.reports.put(key, report);
            }
        }
        this.paces.clear();
        ListTag paceTags = tag.getList("TrainingPaces", Tag.TAG_COMPOUND);
        long now = this.level().getGameTime();
        for (int index = 0; index < paceTags.size(); index++) {
            PlayerPace pace = PlayerPace.read(paceTags.getCompound(index), now);
            if (pace != null) {
                this.paces.put(pace.playerId, pace);
            }
        }
        this.visibleSequence = Math.max(0L, tag.getLong("TrainingVisibleSequence"));
        this.strikeLog.read(tag.getCompound("TrainingStrikes"));
    }

    private boolean rememberKnockbackOrigin() {
        if (this.knockbackOriginDimension != null) {
            return true;
        }
        if (!Double.isFinite(this.getX()) || !Double.isFinite(this.getY()) || !Double.isFinite(this.getZ())
                || !Float.isFinite(this.getYRot())) {
            return false;
        }
        this.knockbackOriginDimension = this.level().dimension();
        this.knockbackOriginX = this.getX();
        this.knockbackOriginY = this.getY();
        this.knockbackOriginZ = this.getZ();
        this.knockbackOriginYaw = this.getYRot();
        return true;
    }

    private void applyKnockbackTestingState() {
        this.setNoAi(!this.knockbackTesting);
        AttributeInstance resistance = this.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (resistance != null) {
            resistance.setBaseValue(this.knockbackTesting ? 0.0D : 1.0D);
        }
        if (!this.knockbackTesting && !this.level().isClientSide()) {
            this.setDeltaMovement(Vec3.ZERO);
            this.fallDistance = 0.0F;
        }
    }

    private static String techniqueName(String techniqueId) {
        Technique technique = TechniqueManager.getById(techniqueId);
        return clip(technique == null ? techniqueId : technique.getName());
    }

    private static String clip(@Nullable String value) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        return trimmed.length() <= MAXIMUM_TEXT ? trimmed : trimmed.substring(0, MAXIMUM_TEXT);
    }

    static String formatAmount(double amount) {
        if (!Double.isFinite(amount) || amount <= 0.0D) {
            return "0";
        }
        if (amount < SMALLEST_SHOWN) {
            return "<0.01";
        }
        double rounded = Math.rint(amount * DISPLAY_STEP) / DISPLAY_STEP;
        if (rounded < SMALLEST_SHOWN) {
            return "<0.01";
        }
        if (Math.abs(rounded - Math.rint(rounded)) < 0.001D) {
            return Long.toString(Math.round(rounded));
        }
        return String.format(Locale.ROOT, "%.2f", rounded);
    }

    private record ReportKey(UUID casterId, UUID castId) {
        private CompoundTag saveBase() {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("Caster", this.casterId);
            tag.putUUID("Cast", this.castId);
            return tag;
        }

        @Nullable
        private static ReportKey read(CompoundTag tag) {
            if (!tag.hasUUID("Caster") || !tag.hasUUID("Cast")) {
                return null;
            }
            return new ReportKey(tag.getUUID("Caster"), tag.getUUID("Cast"));
        }
    }

    private static final class CastReport {
        private final Map<String, TechniqueRow> rows = new LinkedHashMap<>();
        private final long castOrder;
        private final long roundOrder;
        private final UUID reportId;
        private long revision;
        private long publishedRevision = -1L;
        private long updatedTick;
        private boolean dirty;

        private CastReport(UUID reportId, long castOrder, long roundOrder, long updatedTick) {
            this.reportId = reportId;
            this.castOrder = castOrder;
            this.roundOrder = roundOrder;
            this.updatedTick = updatedTick;
        }

        private void accept(String techniqueName, ElementView element, float amount, long now) {
            TechniqueRow row = this.rows.computeIfAbsent(techniqueName, TechniqueRow::new);
            row.add(element, amount);
            this.updatedTick = now;
            this.revision++;
            this.dirty = true;
            while (this.rows.size() > MAXIMUM_ROWS) {
                String oldest = this.rows.keySet().iterator().next();
                this.rows.remove(oldest);
            }
        }

        private List<Component> headLines() {
            List<Component> lines = this.lines(false, HEAD_DATA_ROWS);
            if (this.rows.size() > MAXIMUM_ROWS) {
                lines.add(Component.translatable("message.xueximod.training_dummy.more")
                        .withStyle(ChatFormatting.GRAY));
            }
            return lines;
        }

        private List<Component> detailLines() {
            List<Component> lines = this.lines(true, Integer.MAX_VALUE);
            if (lines.isEmpty()) {
                lines.add(Component.translatable("message.xueximod.training_dummy.none"));
            }
            return lines;
        }

        private List<Component> lines(boolean includeAll, int limit) {
            List<TechniqueRow> ordered = new ArrayList<>(this.rows.values());
            ordered.sort(Comparator.comparingDouble(TechniqueRow::total).reversed()
                    .thenComparing(row -> row.techniqueName));
            List<Component> lines = new ArrayList<>();
            int shownLimit = includeAll ? ordered.size() : limit;
            for (TechniqueRow row : ordered) {
                lines.add(row.line());
                if (lines.size() >= shownLimit) {
                    break;
                }
            }
            return lines;
        }

        private CompoundTag save(ReportKey key) {
            CompoundTag tag = key.saveBase();
            tag.putLong("CastOrder", this.castOrder);
            tag.putLong("RoundOrder", this.roundOrder);
            tag.putUUID("Report", this.reportId);
            tag.putLong("Revision", this.revision);
            tag.putLong("Published", this.publishedRevision);
            tag.putLong("Updated", this.updatedTick);
            ListTag rowTags = new ListTag();
            for (TechniqueRow row : this.rows.values()) {
                rowTags.add(row.save());
            }
            tag.put("Rows", rowTags);
            return tag;
        }

        @Nullable
        private static CastReport read(CompoundTag tag) {
            long castOrder = tag.contains("CastOrder") ? tag.getLong("CastOrder") : tag.getLong("Serial");
            long roundOrder = Math.max(0L, tag.getLong("RoundOrder"));
            UUID reportId = tag.hasUUID("Report") ? tag.getUUID("Report") : new UUID(0L, 0L);
            CastReport report = new CastReport(reportId, Math.max(0L, castOrder), roundOrder, tag.getLong("Updated"));
            report.revision = Math.max(0L, tag.getLong("Revision"));
            report.publishedRevision = tag.getLong("Published");
            ListTag rowTags = tag.getList("Rows", Tag.TAG_COMPOUND);
            int count = Math.min(rowTags.size(), MAXIMUM_ROWS);
            for (int index = 0; index < count; index++) {
                TechniqueRow row = TechniqueRow.read(rowTags.getCompound(index));
                if (row != null) {
                    report.rows.put(row.techniqueName, row);
                }
            }
            return report.rows.isEmpty() ? null : report;
        }
    }

    private static final class TechniqueRow {
        private final String techniqueName;
        private final Map<String, ElementValue> values = new LinkedHashMap<>();

        private TechniqueRow(String techniqueName) {
            this.techniqueName = techniqueName;
        }

        private void add(ElementView element, float amount) {
            ElementValue value = this.values.computeIfAbsent(element.key(), ignored -> new ElementValue(element));
            value.total += amount;
            while (this.values.size() > MAXIMUM_ELEMENTS) {
                String oldest = this.values.keySet().iterator().next();
                this.values.remove(oldest);
            }
        }

        private double total() {
            double total = 0.0D;
            for (ElementValue value : this.values.values()) {
                total += value.total;
            }
            return total;
        }

        private Component line() {
            List<ElementValue> ordered = new ArrayList<>(this.values.values());
            ordered.sort(Comparator.comparingDouble((ElementValue value) -> value.total).reversed()
                    .thenComparing(value -> value.view.key()));
            MutableComponent row = Component.literal(this.techniqueName).withStyle(ChatFormatting.GRAY);
            row.append(Component.literal(" ").withStyle(ChatFormatting.DARK_GRAY));
            row.append(Component.literal(formatAmount(this.total())).withStyle(ChatFormatting.GRAY));
            row.append(Component.literal(" [").withStyle(ChatFormatting.DARK_GRAY));
            for (int index = 0; index < ordered.size() && index < MAXIMUM_ELEMENTS; index++) {
                if (index > 0) {
                    row.append(Component.literal(" ").withStyle(ChatFormatting.DARK_GRAY));
                }
                ElementValue value = ordered.get(index);
                MutableComponent shown = Component.literal(formatAmount(value.total) + value.view.mark());
                shown.setStyle(Style.EMPTY.withColor(TextColor.fromRgb(value.view.color())));
                row.append(shown);
            }
            row.append(Component.literal("]").withStyle(ChatFormatting.DARK_GRAY));
            return row;
        }

        private CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Technique", this.techniqueName);
            ListTag amounts = new ListTag();
            for (ElementValue value : this.values.values()) {
                CompoundTag amount = new CompoundTag();
                amount.putString("Element", value.view.key());
                amount.putDouble("Amount", value.total);
                amounts.add(amount);
            }
            tag.put("Amounts", amounts);
            return tag;
        }

        @Nullable
        private static TechniqueRow read(CompoundTag tag) {
            String techniqueName = clip(tag.getString("Technique"));
            if (techniqueName.isEmpty()) {
                return null;
            }
            TechniqueRow row = new TechniqueRow(techniqueName);
            ListTag amounts = tag.getList("Amounts", Tag.TAG_COMPOUND);
            int count = Math.min(amounts.size(), MAXIMUM_ELEMENTS);
            for (int index = 0; index < count; index++) {
                CompoundTag amount = amounts.getCompound(index);
                ElementView view = ElementView.of(amount.getString("Element"), "");
                double total = amount.getDouble("Amount");
                if (Double.isFinite(total) && total > 0.0D) {
                    ElementValue value = new ElementValue(view);
                    value.total = total;
                    row.values.put(view.key(), value);
                }
            }
            return row.values.isEmpty() ? null : row;
        }
    }

    private static final class ElementValue {
        private final ElementView view;
        private double total;

        private ElementValue(ElementView view) {
            this.view = view;
        }
    }

    private record ElementView(String key, String mark, int color) {
        private static ElementView resolve(@Nullable String requested, String techniqueId) {
            String normalized = clip(requested).toLowerCase(Locale.ROOT);
            if (normalized.isEmpty() || "auto".equals(normalized)) {
                Technique technique = TechniqueManager.getById(techniqueId);
                ShuAttribute attribute = technique == null ? null : technique.getAttribute();
                normalized = switch (attribute == null ? ShuAttribute.NONE : attribute) {
                    case FIRE -> "fire";
                    case WATER -> "water";
                    case WOOD -> "wood";
                    case EARTH -> "earth";
                    case METAL -> "metal";
                    case NONE -> "physical";
                };
            }
            return of(normalized, techniqueId);
        }

        private static ElementView vanilla(String messageId) {
            String elementKey = TrainingElements.vanillaElement(messageId);
            return new ElementView(elementKey, TrainingElements.mark(elementKey), TrainingElements.color(elementKey));
        }

        private static ElementView of(String key, String techniqueId) {
            String normalized = clip(key).toLowerCase(Locale.ROOT);
            if ("auto".equals(normalized)) {
                return resolve(normalized, techniqueId);
            }
            String elementKey = TrainingElements.element(normalized);
            return new ElementView(elementKey, TrainingElements.mark(elementKey), TrainingElements.color(elementKey));
        }
    }

    /** 当前应显示的一份报告。序号由整只傀儡的可见受击共用。 */
    private static final class VisibleFeed {
        private final UUID owner;
        private CastReport report;
        private long updatedTick = -1L;
        private long sequence;
        private long publishedSequence = -1L;
        private boolean dirty;

        private VisibleFeed(UUID owner) {
            this.owner = owner;
        }
    }

    /** 一个玩家打在这个傀儡上的有效直伤。停手后整段清空。 */
    private static final class PlayerPace {
        private final UUID playerId;
        private double total;
        private long startedTick = -1L;
        private long lastTick = -1L;
        private long revision;
        private long publishedRevision = -1L;
        private boolean dirty;

        private PlayerPace(UUID playerId) {
            this.playerId = playerId;
        }

        private void reset() {
            this.total = 0.0D;
            this.startedTick = -1L;
            this.lastTick = -1L;
        }

        @Nullable
        private Component line(long now) {
            if (this.startedTick < 0L || this.total <= 0.0D || now - this.lastTick > DPS_IDLE_TICKS) {
                return null;
            }
            long elapsed = Math.max(DPS_WINDOW_TICKS, now - this.startedTick);
            double perSecond = this.total * DPS_WINDOW_TICKS / elapsed;
            return Component.translatable("message.xueximod.training_dummy.dps", formatAmount(perSecond))
                    .withStyle(ChatFormatting.WHITE);
        }

        private CompoundTag save(long now) {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("Player", this.playerId);
            tag.putDouble("Total", this.total);
            tag.putLong("Age", Math.max(0L, now - this.startedTick));
            tag.putLong("Idle", Math.max(0L, now - this.lastTick));
            tag.putLong("Revision", this.revision);
            tag.putLong("Published", this.publishedRevision);
            return tag;
        }

        @Nullable
        private static PlayerPace read(CompoundTag tag, long now) {
            if (!tag.hasUUID("Player")) {
                return null;
            }
            double total = tag.getDouble("Total");
            long age = Math.max(0L, tag.getLong("Age"));
            long idle = Math.max(0L, tag.getLong("Idle"));
            if (!Double.isFinite(total) || total <= 0.0D || idle > DPS_IDLE_TICKS || now < idle) {
                return null;
            }
            PlayerPace pace = new PlayerPace(tag.getUUID("Player"));
            pace.total = total;
            pace.lastTick = now - idle;
            pace.startedTick = Math.max(0L, pace.lastTick - age);
            pace.revision = Math.max(0L, tag.getLong("Revision"));
            pace.publishedRevision = tag.getLong("Published");
            return pace;
        }
    }
}
