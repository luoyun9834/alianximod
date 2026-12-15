package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.status.wood.peach.PeachPointOrder;
import com.bslx.XueXiMod.status.wood.resource.FragmentHandle;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * 灼灼桃花已经成立的绘制事实。不携带伤害、法力或岁华结算。
 *
 * <p>接收端仍只走 {@link PeachZhuozhuoVisualBridge#accept(PeachZhuozhuoVisualPacket)}。
 * 客户端整合者只能按这里的记录覆盖画面，不要再模拟枝序、份数或账本。</p>
 *
 * <p>保守语义：</p>
 * <ul>
 *   <li>{@link #ACTIVATE} 与 {@link #CLEAR} 只描述施术者附魔。{@code replay} 为真才是新开启；
 *       跟踪补发的 {@code replay} 为假，仍使用原来的 {@code startedGameTime}。关闭不删枝印或落英。
 *       {@code dimensionId} 是快照所属维度；{@code roundId} 是该施术者的单调附魔版本。
 *       同一施术者只保留更大的版本，重进跟踪时 inactive 也发一份，用来覆盖走出期间错过的关闭。</li>
 *   <li>{@link #GROUP} 是一轮的整组快照。身份是施术者 UUID＋目标 UUID＋维度＋{@code roundId}。
 *       同一身份只保留更大的 {@code notice}。stage 为 0 只删这一轮。枝按数组顺序整组覆盖，不要追加。
 *       只画桃花枝；其他种类只占槽位。第三枝是含苞，本包不代表绽放。</li>
 *   <li>死亡、登出、切维、自然到期和未进入绽放的提前取消，都用同一轮 {@code stage=0} 通知原维度正在观察的客户端。
 *       {@code notice} 只增不减。正在执行的致死续击不提前发这个包，随后的 {@link #BLOOM} 使用更大的 notice。</li>
 *   <li>{@link #PLANT} 只是旧客户端的单点兼容。已经处理 GROUP 的客户端必须忽略 PLANT。</li>
 *   <li>{@link #BLOOM} 是这一轮的一次飞落起点，并携带已经入账的份。份数只有实际桃份：
 *       三桃 4 份、两桃 2 份、一桃 1 份；每份片数相同且为 4、5 或 6。不要补到 24，也不要把剑饰算进去。
 *       同一 {@code eventId} 只建一次飞行。发布失败时服务端不发 BLOOM。
 *       每份的真实身份是 {@code fragmentId}。拆分才额外使用 {@code rootId()} 加半开区间，不能用辣 {@code lotIndex} 认份。</li>
 *   <li>{@link #LOTS} 是落英差量或晚到快照。身份是片段 UUID。更大修订覆盖；相同修订是空操作，不得重播飞行或复活。
 *       {@code present=false} 删除该份的飞瓣和地瓣。{@code groundOnly} 为真时，没见过的份直接落地，不补飞。
 *       原因只说明画面如何收束，不发岁华、也不改账。{@code lotIndex} 是该轮发布时的零基份号，拆分后的片段仍用这一份；
 *       {@code intervalLow}/{@code intervalHigh} 是账本上的真实半开区间，用来区分同一份里的片段。
 *       首发、修订、消费和缺失按落点区块分发。退出区块对当时仍在的份发
 *       {@code present=false}、{@code REASON_UNWATCH} 且线上修订更大，只藏这个观察者。
 *       重进的 {@code REASON_SNAPSHOT} 再用更大修订补回。线上修订只保证单调递增，不改账本修订。
 *       落点带服务端已经求出的承托高度和法线，晚到客户端不再用整体 AABB 重算。</li>
 *       {@code supportHalfX()}/{@code supportHalfZ()} 是锚点到所选碰撞子盒两侧都仍在盒内的半宽，单位是格。
 *       没有承托时两个都是 0。协议版本随这两个字段升到 17。</li>
 * </ul>
 */
public final class PeachZhuozhuoVisualPacket {
    public static final int ACTIVATE = 1;
    public static final int PLANT = 2;
    public static final int BLOOM = 3;
    public static final int CLEAR = 4;
    public static final int GROUP = 5;
    public static final int LOTS = 6;

    public static final int REASON_NONE = 0;
    public static final int REASON_PUBLISH = 1;
    public static final int REASON_UPDATE = 2;
    public static final int REASON_CONSUME = 3;
    public static final int REASON_EXPIRE = 4;
    public static final int REASON_CLEAR = 5;
    public static final int REASON_RESTORE = 6;
    public static final int REASON_SNAPSHOT = 7;
    public static final int REASON_UNWATCH = 8;

    public static final int BRANCH_LIMIT = 3;
    public static final int LOT_LIMIT = 8;
    public static final int PIECE_LIMIT = 64;
    public static final int TEXT_LIMIT = 128;

    private static long nextNotice = 1L;

    private final int kind;
    private final UUID eventId;
    private final long notice;
    private final UUID casterId;
    private final int targetEntityId;
    private final UUID targetId;
    private final String dimensionId;
    private final long roundId;
    private final int stage;
    private final boolean active;
    private final boolean replay;
    private final long startedGameTime;
    private final long expireGameTime;
    private final String pointId;
    private final List<BranchFact> branches;
    private final List<LotFact> lots;
    private final int[] pieceCounts;
    private final UUID[] fragmentIds;
    private final double[] landingX;
    private final double[] landingY;
    private final double[] landingZ;

    private static long nextCasterVersion = 1L;
    private static final java.util.Map<UUID, Long> CASTER_VERSIONS = new java.util.HashMap<>();
    private static final java.util.Map<UUID, String> CASTER_DIMENSIONS = new java.util.HashMap<>();

    public PeachZhuozhuoVisualPacket(int kind, UUID eventId, UUID casterId, int targetEntityId, String pointId,
                                     int stage, int[] pieceCounts, UUID[] fragmentIds) {
        this(kind, eventId, casterId, targetEntityId, null, "", 0L, stage, kind == ACTIVATE, kind == ACTIVATE,
                0L, 0L, pointId, List.of(), legacyLots(pieceCounts, fragmentIds, null, null, null), 0L);
    }

    public PeachZhuozhuoVisualPacket(int kind, UUID eventId, UUID casterId, int targetEntityId, String pointId,
                                     int stage, int[] pieceCounts, UUID[] fragmentIds, double[] landingX,
                                     double[] landingY, double[] landingZ) {
        this(kind, eventId, casterId, targetEntityId, null, "", 0L, stage, false, false,
                0L, 0L, pointId, List.of(), legacyLots(pieceCounts, fragmentIds, landingX, landingY, landingZ), 0L);
    }

    private PeachZhuozhuoVisualPacket(int kind, UUID eventId, UUID casterId, int targetEntityId, UUID targetId,
                                      String dimensionId, long roundId, int stage, boolean active, boolean replay,
                                      long startedGameTime, long expireGameTime, String pointId,
                                      List<BranchFact> branches, List<LotFact> lots, long notice) {
        this.kind = kind;
        this.eventId = eventId == null ? new UUID(0L, 0L) : eventId;
        this.notice = notice > 0L ? notice : nextNotice();
        this.casterId = casterId;
        this.targetEntityId = targetEntityId;
        this.targetId = targetId;
        this.dimensionId = boundText(dimensionId);
        this.roundId = roundId;
        this.stage = stage;
        this.active = active;
        this.replay = replay;
        this.startedGameTime = startedGameTime;
        this.expireGameTime = expireGameTime;
        this.pointId = pointId == null ? "" : pointId;
        this.branches = branches == null ? List.of() : List.copyOf(branches);
        this.lots = lots == null ? List.of() : List.copyOf(lots);
        int places = 0;
        for (LotFact lot : this.lots) {
            if (lot != null && lot.present) {
                places++;
            }
        }
        this.pieceCounts = new int[places];
        this.fragmentIds = new UUID[places];
        this.landingX = new double[places];
        this.landingY = new double[places];
        this.landingZ = new double[places];
        int cursor = 0;
        for (LotFact lot : this.lots) {
            if (lot == null || !lot.present) {
                continue;
            }
            this.pieceCounts[cursor] = lot.pieceCount;
            this.fragmentIds[cursor] = lot.fragmentId;
            this.landingX[cursor] = lot.coordX;
            this.landingY[cursor] = lot.coordY;
            this.landingZ[cursor] = lot.coordZ;
            cursor++;
        }
    }

    public static PeachZhuozhuoVisualPacket enchant(boolean open, UUID casterId, int entityId, long startedGameTime,
                                                    boolean replay) {
        return enchant(open, casterId, entityId, lastDimension(casterId), casterVersion(casterId),
                startedGameTime, replay);
    }

    /**
     * 附魔快照。{@code casterVersion} 必须对同一施术者单调递增；
     * 重跟踪时 inactive 也发这一份，不能因为施术者当前不活动就省略。
     */
    public static PeachZhuozhuoVisualPacket enchant(boolean open, UUID casterId, int entityId, String dimensionId,
                                                    long casterVersion, long startedGameTime, boolean replay) {
        long version = casterVersion > 0L ? casterVersion : casterVersion(casterId);
        String dimension = boundText(dimensionId);
        if (casterId != null && !dimension.isEmpty()) {
            CASTER_DIMENSIONS.put(casterId, dimension);
        }
        return new PeachZhuozhuoVisualPacket(open ? ACTIVATE : CLEAR, UUID.randomUUID(), casterId, entityId, null,
                dimension.isEmpty() ? lastDimension(casterId) : dimension, version, 0, open, replay,
                startedGameTime, 0L, "", List.of(), List.of(), 0L);
    }

    public static String lastDimension(UUID casterId) {
        if (casterId == null) {
            return "";
        }
        return CASTER_DIMENSIONS.getOrDefault(casterId, "");
    }

    /** 下一个施术者附魔版本。服务端会话结束后由 {@link #clearSession()} 清掉。 */
    public static long nextCasterVersion(UUID casterId) {
        long version = nextCasterVersion;
        nextCasterVersion = version == Long.MAX_VALUE ? 1L : version + 1L;
        if (casterId != null) {
            CASTER_VERSIONS.put(casterId, version);
        }
        return version;
    }

    public static long casterVersion(UUID casterId) {
        if (casterId == null) {
            return 0L;
        }
        return CASTER_VERSIONS.getOrDefault(casterId, 0L);
    }

    /** 服务端会话结束时清掉本术临时版本。不触摸枝组或地面账本。 */
    public static void clearSession() {
        nextNotice = 1L;
        nextCasterVersion = 1L;
        CASTER_VERSIONS.clear();
        CASTER_DIMENSIONS.clear();
    }

    public static PeachZhuozhuoVisualPacket group(UUID casterId, int targetEntityId, UUID targetId, String dimensionId,
                                                  long roundId, int stage, long expireGameTime, String latestPoint,
                                                  List<BranchFact> branches) {
        return group(casterId, targetEntityId, targetId, dimensionId, roundId, stage, expireGameTime, latestPoint,
                branches, 0L, false);
    }

    /** {@code startedGameTime} 是权威成苞时间；{@code active} 是当前服务端满蓄。编码字段不变。 */
    public static PeachZhuozhuoVisualPacket group(UUID casterId, int targetEntityId, UUID targetId, String dimensionId,
                                                  long roundId, int stage, long expireGameTime, String latestPoint,
                                                  List<BranchFact> branches, long budGameTime, boolean wetFull) {
        return new PeachZhuozhuoVisualPacket(GROUP, UUID.randomUUID(), casterId, targetEntityId, targetId, dimensionId,
                roundId, stage, stage >= 3 && wetFull, false, stage >= 3 ? Math.max(0L, budGameTime) : 0L,
                expireGameTime, latestPoint, branches, List.of(), 0L);
    }

    public static PeachZhuozhuoVisualPacket bloom(UUID casterId, int targetEntityId, UUID targetId, String dimensionId,
                                                  long roundId, String points, List<BranchFact> branches,
                                                  List<LotFact> lots) {
        return new PeachZhuozhuoVisualPacket(BLOOM, UUID.randomUUID(), casterId, targetEntityId, targetId, dimensionId,
                roundId, 4, false, false, 0L, 0L, points, branches, lots, 0L);
    }

    public static PeachZhuozhuoVisualPacket lots(UUID casterId, String dimensionId, List<LotFact> lots) {
        return new PeachZhuozhuoVisualPacket(LOTS, UUID.randomUUID(), casterId, -1, null, dimensionId,
                0L, 0, false, false, 0L, 0L, "", List.of(), lots, 0L);
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(messageId, PeachZhuozhuoVisualPacket.class, PeachZhuozhuoVisualPacket::encode,
                PeachZhuozhuoVisualPacket::decode, PeachZhuozhuoVisualPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void send(Entity target, PeachZhuozhuoVisualPacket packet) {
        if (packet == null || target == null || target.level().isClientSide() || !target.isAddedToWorld()) {
            return;
        }
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> target), packet);
    }

    public static void send(ServerLevel level, PeachZhuozhuoVisualPacket packet) {
        if (packet == null || level == null) {
            return;
        }
        ModNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), packet);
    }

    public static void sendTo(ServerPlayer player, PeachZhuozhuoVisualPacket packet) {
        if (packet == null || player == null || player.isRemoved() || player.connection == null) {
            return;
        }
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    /** 目标的跟踪者加上施术者本人。同一事件号重复送达时由接收端丢弃。 */
    public static void sendSeen(Entity target, ServerPlayer caster, PeachZhuozhuoVisualPacket packet) {
        send(target, packet);
        if (caster != null && (target == null || !caster.getUUID().equals(target.getUUID()))) {
            sendTo(caster, packet);
        }
    }

    public static void sendWatching(ServerLevel level, Vec3 position, ServerPlayer owner,
                                    PeachZhuozhuoVisualPacket packet) {
        if (packet == null || level == null || position == null) {
            return;
        }
        ChunkPos chunk = new ChunkPos(net.minecraft.core.BlockPos.containing(position));
        Set<UUID> sent = new LinkedHashSet<>();
        for (ServerPlayer watcher : level.getChunkSource().chunkMap.getPlayers(chunk, false)) {
            if (watcher != null && sent.add(watcher.getUUID())) {
                sendTo(watcher, packet);
            }
        }
        if (owner != null && sent.add(owner.getUUID())) {
            sendTo(owner, packet);
        }
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(this.kind);
        buffer.writeUUID(this.eventId);
        buffer.writeLong(this.notice);
        writeOptionalUuid(buffer, this.casterId);
        buffer.writeVarInt(this.targetEntityId);
        writeOptionalUuid(buffer, this.targetId);
        buffer.writeUtf(this.dimensionId, TEXT_LIMIT);
        buffer.writeLong(this.roundId);
        buffer.writeVarInt(this.stage);
        buffer.writeBoolean(this.active);
        buffer.writeBoolean(this.replay);
        buffer.writeLong(this.startedGameTime);
        buffer.writeLong(this.expireGameTime);
        buffer.writeUtf(this.pointId, 32);
        buffer.writeVarInt(this.branches.size());
        for (BranchFact branch : this.branches) {
            buffer.writeUtf(branch.pointId, 8);
            buffer.writeVarInt(branch.kindOrdinal);
        }
        buffer.writeVarInt(this.lots.size());
        for (LotFact lot : this.lots) {
            buffer.writeUUID(lot.fragmentId);
            buffer.writeVarInt(lot.revision);
            buffer.writeVarInt(lot.remainingUnits);
            buffer.writeVarInt(lot.capacityUnits);
            buffer.writeVarInt(lot.pieceCount);
            buffer.writeVarInt(lot.potentialUnits);
            buffer.writeDouble(lot.coordX);
            buffer.writeDouble(lot.coordY);
            buffer.writeDouble(lot.coordZ);
            buffer.writeLong(lot.expireGameTime);
            buffer.writeBoolean(lot.present);
            buffer.writeBoolean(lot.groundOnly);
            buffer.writeVarInt(lot.reason);
            writeOptionalUuid(buffer, lot.ownerId);
            buffer.writeUtf(boundText(lot.dimensionId), TEXT_LIMIT);
            buffer.writeVarInt(lot.lotIndex);
            buffer.writeVarInt(lot.intervalLow);
            buffer.writeVarInt(lot.intervalHigh);
            writeOptionalUuid(buffer, lot.rootId);
            buffer.writeDouble(lot.normalX);
            buffer.writeDouble(lot.normalY);
            buffer.writeDouble(lot.normalZ);
            buffer.writeDouble(lot.supportHalfX);
            buffer.writeDouble(lot.supportHalfZ);
        }
    }

    public static PeachZhuozhuoVisualPacket decode(FriendlyByteBuf buffer) {
        int kind = buffer.readVarInt();
        UUID eventId = buffer.readUUID();
        long notice = buffer.readLong();
        UUID casterId = readOptionalUuid(buffer);
        int targetEntityId = buffer.readVarInt();
        UUID targetId = readOptionalUuid(buffer);
        String dimensionId = buffer.readUtf(TEXT_LIMIT);
        long roundId = buffer.readLong();
        int stage = buffer.readVarInt();
        boolean active = buffer.readBoolean();
        boolean replay = buffer.readBoolean();
        long startedGameTime = buffer.readLong();
        long expireGameTime = buffer.readLong();
        String pointId = buffer.readUtf(32);
        int branchCount = buffer.readVarInt();
        if (branchCount < 0 || branchCount > BRANCH_LIMIT) {
            throw new DecoderException("peach branch count");
        }
        List<BranchFact> branches = new ArrayList<>(branchCount);
        for (int index = 0; index < branchCount; index++) {
            String branchPoint = buffer.readUtf(8);
            int kindOrdinal = buffer.readVarInt();
            if (!PeachPointOrder.knownPoint(branchPoint) || kindOrdinal < 0 || kindOrdinal > 15) {
                throw new DecoderException("peach branch");
            }
            branches.add(new BranchFact(branchPoint, kindOrdinal));
        }
        int lotCount = buffer.readVarInt();
        if (lotCount < 0 || lotCount > LOT_LIMIT) {
            throw new DecoderException("peach lot count");
        }
        List<LotFact> lots = new ArrayList<>(lotCount);
        for (int index = 0; index < lotCount; index++) {
            UUID fragmentId = buffer.readUUID();
            int revision = buffer.readVarInt();
            int remaining = buffer.readVarInt();
            int capacity = buffer.readVarInt();
            int pieces = buffer.readVarInt();
            int potential = buffer.readVarInt();
            double coordX = buffer.readDouble();
            double coordY = buffer.readDouble();
            double coordZ = buffer.readDouble();
            long expire = buffer.readLong();
            boolean present = buffer.readBoolean();
            boolean groundOnly = buffer.readBoolean();
            int reason = buffer.readVarInt();
            UUID ownerId = readOptionalUuid(buffer);
            String lotDimension = buffer.readUtf(TEXT_LIMIT);
            int lotIndex = buffer.readVarInt();
            int intervalLow = buffer.readVarInt();
            int intervalHigh = buffer.readVarInt();
            UUID rootId = readOptionalUuid(buffer);
            double normalX = buffer.readDouble();
            double normalY = buffer.readDouble();
            double normalZ = buffer.readDouble();
            double supportHalfX = buffer.readDouble();
            double supportHalfZ = buffer.readDouble();
            if (revision < 1 || remaining < 0 || capacity < 0 || pieces < 0 || pieces > PIECE_LIMIT
                    || potential < 0 || expire < 0 || reason < 0 || reason > REASON_UNWATCH
                    || lotIndex < 0 || lotIndex >= LOT_LIMIT || intervalLow < 0 || intervalHigh < intervalLow
                    || intervalHigh > 1_000_000
                    || !Double.isFinite(coordX) || !Double.isFinite(coordY) || !Double.isFinite(coordZ)
                    || !Double.isFinite(normalX) || !Double.isFinite(normalY) || !Double.isFinite(normalZ)
                    || !Double.isFinite(supportHalfX) || !Double.isFinite(supportHalfZ)
                    || supportHalfX < 0.0d || supportHalfZ < 0.0d || supportHalfX > 512.0d || supportHalfZ > 512.0d) {
                throw new DecoderException("peach lot");
            }
            lots.add(new LotFact(fragmentId, revision, remaining, capacity, pieces, potential, coordX, coordY, coordZ,
                    expire, present, groundOnly, reason, ownerId, lotDimension, lotIndex, intervalLow, intervalHigh,
                    rootId, normalX, normalY, normalZ, supportHalfX, supportHalfZ));
        }
        if (startedGameTime < 0L || expireGameTime < 0L || notice < 0L) {
            throw new DecoderException("peach time");
        }
        return new PeachZhuozhuoVisualPacket(kind, eventId, casterId, targetEntityId, targetId, dimensionId, roundId,
                stage, active, replay, startedGameTime, expireGameTime, pointId, branches, lots, notice);
    }

    public static void handle(PeachZhuozhuoVisualPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        contextSupplier.get().enqueueWork(() -> {
            if (packet != null && packet.deliverable()) {
                PeachZhuozhuoVisualBridge.accept(packet);
            }
        });
        contextSupplier.get().setPacketHandled(true);
    }

    public boolean deliverable() {
        return this.kind >= ACTIVATE && this.kind <= LOTS && this.eventId != null && this.notice > 0L;
    }

    public static UUID[] ids(List<FragmentHandle> handles) {
        List<UUID> values = new ArrayList<>();
        if (handles != null) {
            for (FragmentHandle handle : handles) {
                if (handle != null && handle.fragmentId() != null) {
                    values.add(handle.fragmentId());
                }
            }
        }
        return values.toArray(UUID[]::new);
    }

    public int kind() {
        return this.kind;
    }

    public UUID eventId() {
        return this.eventId;
    }

    public long notice() {
        return this.notice;
    }

    public UUID casterId() {
        return this.casterId;
    }

    public int targetEntityId() {
        return this.targetEntityId;
    }

    public UUID targetId() {
        return this.targetId;
    }

    public String dimensionId() {
        return this.dimensionId;
    }

    public long roundId() {
        return this.roundId;
    }

    public int stage() {
        return this.stage;
    }

    public boolean active() {
        return this.active;
    }

    public boolean replay() {
        return this.replay;
    }

    public long startedGameTime() {
        return this.startedGameTime;
    }

    public long expireGameTime() {
        return this.expireGameTime;
    }

    public String pointId() {
        return this.pointId;
    }

    public List<BranchFact> branches() {
        return this.branches;
    }

    public List<LotFact> lots() {
        return this.lots;
    }

    public int[] pieceCounts() {
        return this.pieceCounts.clone();
    }

    public UUID[] fragmentIds() {
        return this.fragmentIds.clone();
    }

    public double[] landingX() {
        return this.landingX.clone();
    }

    public double[] landingY() {
        return this.landingY.clone();
    }

    public double[] landingZ() {
        return this.landingZ.clone();
    }

    private static long nextNotice() {
        long notice = nextNotice;
        nextNotice = notice == Long.MAX_VALUE ? 1L : notice + 1L;
        return notice;
    }

    private static String boundText(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        return value.length() <= TEXT_LIMIT ? value : value.substring(0, TEXT_LIMIT);
    }

    private static void writeOptionalUuid(FriendlyByteBuf buffer, UUID value) {
        buffer.writeBoolean(value != null);
        if (value != null) {
            buffer.writeUUID(value);
        }
    }

    private static UUID readOptionalUuid(FriendlyByteBuf buffer) {
        return buffer.readBoolean() ? buffer.readUUID() : null;
    }

    private static List<LotFact> legacyLots(int[] pieceCounts, UUID[] fragmentIds, double[] landingX,
                                            double[] landingY, double[] landingZ) {
        int count = pieceCounts == null ? 0 : pieceCounts.length;
        if (fragmentIds != null) {
            count = Math.min(count == 0 ? fragmentIds.length : count, fragmentIds.length);
        }
        if (count <= 0) {
            return List.of();
        }
        count = Math.min(count, LOT_LIMIT);
        List<LotFact> lots = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            UUID fragmentId = fragmentIds[index];
            if (fragmentId == null) {
                continue;
            }
            int pieces = pieceCounts == null || index >= pieceCounts.length ? 0 : pieceCounts[index];
            double coordX = landingX != null && index < landingX.length ? landingX[index] : 0.0d;
            double coordY = landingY != null && index < landingY.length ? landingY[index] : 0.0d;
            double coordZ = landingZ != null && index < landingZ.length ? landingZ[index] : 0.0d;
            lots.add(new LotFact(fragmentId, 1, 1, 1, pieces, 0, coordX, coordY, coordZ, 0L, true, false,
                    REASON_PUBLISH, null, "", index, 0, 1));
        }
        return lots;
    }

    /** 一根已经落定的枝。kindOrdinal 是 FlowerSpectrumKind 的序数，ROSE 为 0，PEACH 为 1。 */
    public static final class BranchFact {
        private final String pointId;
        private final int kindOrdinal;

        public BranchFact(String pointId, int kindOrdinal) {
            this.pointId = pointId == null ? "" : pointId;
            this.kindOrdinal = kindOrdinal;
        }

        public String pointId() {
            return this.pointId;
        }

        public int kindOrdinal() {
            return this.kindOrdinal;
        }

        public boolean peach() {
            return this.kindOrdinal == com.bslx.XueXiMod.status.wood.spectrum.FlowerSpectrumKind.PEACH.ordinal();
        }
    }

    /**
     * 一份已经入账的落英。revision 来自账本；删除包使用最后见到的修订加一。
     * potentialUnits 是该份当前剩余潜力，只供对照，不是新的岁华。
     */
    public static final class LotFact {
        private final UUID fragmentId;
        private final int revision;
        private final int remainingUnits;
        private final int capacityUnits;
        private final int pieceCount;
        private final int potentialUnits;
        private final double coordX;
        private final double coordY;
        private final double coordZ;
        private final long expireGameTime;
        private final boolean present;
        private final boolean groundOnly;
        private final int reason;
        private final UUID ownerId;
        private final String dimensionId;
        private final int lotIndex;
        private final int intervalLow;
        private final int intervalHigh;
        private final UUID rootId;
        private final double normalX;
        private final double normalY;
        private final double normalZ;
        private final double supportHalfX;
        private final double supportHalfZ;

        public LotFact(UUID fragmentId, int revision, int remainingUnits, int capacityUnits, int pieceCount,
                       int potentialUnits, double coordX, double coordY, double coordZ, long expireGameTime, boolean present,
                       boolean groundOnly, int reason, UUID ownerId, String dimensionId) {
            this(fragmentId, revision, remainingUnits, capacityUnits, pieceCount, potentialUnits, coordX, coordY, coordZ,
                    expireGameTime, present, groundOnly, reason, ownerId, dimensionId, 0, 0,
                    Math.max(1, Math.max(remainingUnits, capacityUnits)), null, 0.0d, 1.0d, 0.0d, 0.0d, 0.0d);
        }

        public LotFact(UUID fragmentId, int revision, int remainingUnits, int capacityUnits, int pieceCount,
                       int potentialUnits, double coordX, double coordY, double coordZ, long expireGameTime, boolean present,
                       boolean groundOnly, int reason, UUID ownerId, String dimensionId, int lotIndex, int intervalLow,
                       int intervalHigh) {
            this(fragmentId, revision, remainingUnits, capacityUnits, pieceCount, potentialUnits, coordX, coordY, coordZ,
                    expireGameTime, present, groundOnly, reason, ownerId, dimensionId, lotIndex, intervalLow,
                    intervalHigh, null, 0.0d, 1.0d, 0.0d, 0.0d, 0.0d);
        }

        public LotFact(UUID fragmentId, int revision, int remainingUnits, int capacityUnits, int pieceCount,
                       int potentialUnits, double coordX, double coordY, double coordZ, long expireGameTime, boolean present,
                       boolean groundOnly, int reason, UUID ownerId, String dimensionId, int lotIndex, int intervalLow,
                       int intervalHigh, UUID rootId, double normalX, double normalY, double normalZ) {
            this(fragmentId, revision, remainingUnits, capacityUnits, pieceCount, potentialUnits, coordX, coordY, coordZ,
                    expireGameTime, present, groundOnly, reason, ownerId, dimensionId, lotIndex, intervalLow,
                    intervalHigh, rootId, normalX, normalY, normalZ, 0.0d, 0.0d);
        }

        public LotFact(UUID fragmentId, int revision, int remainingUnits, int capacityUnits, int pieceCount,
                       int potentialUnits, double coordX, double coordY, double coordZ, long expireGameTime, boolean present,
                       boolean groundOnly, int reason, UUID ownerId, String dimensionId, int lotIndex, int intervalLow,
                       int intervalHigh, UUID rootId, double normalX, double normalY, double normalZ,
                       double supportHalfX, double supportHalfZ) {
            this.fragmentId = fragmentId;
            this.revision = revision;
            this.remainingUnits = remainingUnits;
            this.capacityUnits = capacityUnits;
            this.pieceCount = pieceCount;
            this.potentialUnits = potentialUnits;
            this.coordX = coordX;
            this.coordY = coordY;
            this.coordZ = coordZ;
            this.expireGameTime = expireGameTime;
            this.present = present;
            this.groundOnly = groundOnly;
            this.reason = reason;
            this.ownerId = ownerId;
            this.dimensionId = dimensionId == null ? "" : dimensionId;
            this.lotIndex = Math.max(0, lotIndex);
            this.intervalLow = Math.max(0, intervalLow);
            this.intervalHigh = Math.max(this.intervalLow, intervalHigh);
            this.rootId = rootId;
            double length = Math.sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ);
            if (!Double.isFinite(length) || length < 1.0E-6d) {
                this.normalX = 0.0d;
                this.normalY = 1.0d;
                this.normalZ = 0.0d;
            } else {
                this.normalX = normalX / length;
                this.normalY = normalY / length;
                this.normalZ = normalZ / length;
            }
            this.supportHalfX = finiteHalf(supportHalfX);
            this.supportHalfZ = finiteHalf(supportHalfZ);
        }

        private static double finiteHalf(double value) {
            if (!Double.isFinite(value) || value <= 0.0d) {
                return 0.0d;
            }
            return Math.min(512.0d, value);
        }

        public UUID fragmentId() {
            return this.fragmentId;
        }

        public int revision() {
            return this.revision;
        }

        public int remainingUnits() {
            return this.remainingUnits;
        }

        public int capacityUnits() {
            return this.capacityUnits;
        }

        public int pieceCount() {
            return this.pieceCount;
        }

        public int potentialUnits() {
            return this.potentialUnits;
        }

        public double coordX() {
            return this.coordX;
        }

        public double coordY() {
            return this.coordY;
        }

        public double coordZ() {
            return this.coordZ;
        }

        public long expireGameTime() {
            return this.expireGameTime;
        }

        public boolean present() {
            return this.present;
        }

        public boolean groundOnly() {
            return this.groundOnly;
        }

        public int reason() {
            return this.reason;
        }

        public UUID ownerId() {
            return this.ownerId;
        }

        public String dimensionId() {
            return this.dimensionId;
        }

        /** 该轮发布时的零基份号。拆分、恢复和晚同步都不改这个份号。 */
        public int lotIndex() {
            return this.lotIndex;
        }

        /** 账本片段区间的下界，含本值。同一份拆开后用它区分片段。 */
        public int intervalLow() {
            return this.intervalLow;
        }

        /** 账本片段区间的上界，不含本值。 */
        public int intervalHigh() {
            return this.intervalHigh;
        }

        /** 账本原根 UUID。拆分片段与原份共用它，再用区间区分。 */
        public UUID rootId() {
            return this.rootId;
        }

        public double normalX() {
            return this.normalX;
        }

        public double normalY() {
            return this.normalY;
        }

        public double normalZ() {
            return this.normalZ;
        }

        /** 锚点向东西两侧都仍落在所选碰撞子盒内的半宽，单位是格。无承托为 0。 */
        public double supportHalfX() {
            return this.supportHalfX;
        }

        /** 锚点向南北两侧都仍落在所选碰撞子盒内的半宽，单位是格。无承托为 0。 */
        public double supportHalfZ() {
            return this.supportHalfZ;
        }
    }
}
