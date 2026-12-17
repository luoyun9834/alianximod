package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.player.PlayerShuData;
import com.bslx.XueXiMod.worldinteraction.WorldInsights;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;
import io.netty.buffer.Unpooled;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * 术数据同步包 - 服务端→客户端
 * 同步剑术等级、法术等级、使用次数、已学术列表和按编号记下的许可
 * 供术管理GUI显示使用
 */
public class ShuSyncPacket {
    /** 客户端自定义负载上限。通道写在术数据前的一个区分字节也算在里面。 */
    public static final int CLIENT_PAYLOAD_LIMIT = 1048576;
    public static final int CHANNEL_INDEX_BYTES = 1;
    private static final int SECTION_COUNT_BYTES = 4;
    private static final int STRING_LENGTH_PREFIX = 1;
    private static final int USAGE_VALUE_BYTES = 4;

    private final int swordLevel;
    private final int magicLevel;
    private final int swordUsage;
    private final int magicUsage;
    private final int magic;
    private final int magicUpperBound;
    private final Map<String, Integer> usageCounts;
    private final Set<String> learnedIds;
    private final Set<String> permitIds;
    private final Set<String> comprehendedInsights;
    private final Set<String> activeInsights;

    public ShuSyncPacket(PlayerShuData data) {
        this.swordLevel = data.getSwordLevel();
        this.magicLevel = data.getMagicLevel();
        this.swordUsage = data.getSwordUsage();
        this.magicUsage = data.getMagicUsage();
        this.magic = data.getMagic();
        this.magicUpperBound = data.getMagicMax();
        this.usageCounts = new HashMap<>(data.getAllUsageCounts());
        this.learnedIds = new HashSet<>(data.getLearnedTechniqueIds());
        this.permitIds = new HashSet<>(data.getDomainPermitIds());
        this.comprehendedInsights = new HashSet<>(data.comprehendedInsights());
        this.activeInsights = new HashSet<>(data.activeInsights());
    }

    private ShuSyncPacket(int swordLevel, int magicLevel, int swordUsage, int magicUsage, int magic, int magicUpperBound,
                          Map<String, Integer> usageCounts, Set<String> learnedIds, Set<String> permitIds,
                          Set<String> comprehendedInsights, Set<String> activeInsights) {
        this.swordLevel = swordLevel;
        this.magicLevel = magicLevel;
        this.swordUsage = swordUsage;
        this.magicUsage = magicUsage;
        this.magic = magic;
        this.magicUpperBound = magicUpperBound;
        this.usageCounts = usageCounts;
        this.learnedIds = learnedIds;
        this.permitIds = permitIds;
        this.comprehendedInsights = comprehendedInsights;
        this.activeInsights = activeInsights;
    }

    /** 这份玩家数据编成术数据负载后的字节数。超过客户端上限就不能先保存。 */
    public static int payloadBytes(PlayerShuData data) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            new ShuSyncPacket(data).encode(buffer);
            return buffer.readableBytes();
        } finally {
            buffer.release();
        }
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeInt(swordLevel);
        buf.writeInt(magicLevel);
        buf.writeInt(swordUsage);
        buf.writeInt(magicUsage);
        buf.writeInt(magic);
        buf.writeInt(magicUpperBound);

        // 写入已学术
        buf.writeInt(learnedIds.size());
        for (String techniqueId : learnedIds) {
            buf.writeUtf(techniqueId);
        }

        // 写入使用次数
        buf.writeInt(usageCounts.size());
        for (Map.Entry<String, Integer> entry : usageCounts.entrySet()) {
            buf.writeUtf(entry.getKey());
            buf.writeInt(entry.getValue());
        }

        buf.writeInt(permitIds.size());
        for (String techniqueId : permitIds) {
            buf.writeUtf(techniqueId);
        }
        writeInsights(buf, comprehendedInsights);
        writeInsights(buf, activeInsights);
    }

    public static ShuSyncPacket decode(FriendlyByteBuf buf) {
        int swordLevel = buf.readInt();
        int magicLevel = buf.readInt();
        int swordUsage = buf.readInt();
        int magicUsage = buf.readInt();
        int magic = buf.readInt();
        int magicUpperBound = buf.readInt();

        int learnedCount = buf.readInt();
        int learnedLimit = countLimit(buf, STRING_LENGTH_PREFIX, 4);
        if (learnedCount < 0 || learnedCount > learnedLimit) {
            throw new io.netty.handler.codec.DecoderException("learnedCount 无效: " + learnedCount);
        }
        Set<String> learnedIds = new HashSet<>();
        for (int learnedIndex = 0; learnedIndex < learnedCount; learnedIndex++) {
            learnedIds.add(readBoundedText(buf, 4));
        }

        int usageCount = buf.readInt();
        int usageLimit = countLimit(buf, STRING_LENGTH_PREFIX + USAGE_VALUE_BYTES, 3);
        if (usageCount < 0 || usageCount > usageLimit) {
            throw new io.netty.handler.codec.DecoderException("usageCount 无效: " + usageCount);
        }
        Map<String, Integer> usageCounts = new HashMap<>();
        for (int usageIndex = 0; usageIndex < usageCount; usageIndex++) {
            String techniqueId = readBoundedText(buf, 3);
            if (buf.readableBytes() < USAGE_VALUE_BYTES + SECTION_COUNT_BYTES * 3) {
                throw new io.netty.handler.codec.DecoderException("usageCount 被截断: " + usageCount);
            }
            usageCounts.put(techniqueId, buf.readInt());
        }

        int permitCount = buf.readInt();
        int permitLimit = countLimit(buf, STRING_LENGTH_PREFIX, 2);
        if (permitCount < 0 || permitCount > permitLimit) {
            throw new io.netty.handler.codec.DecoderException("permitCount 无效: " + permitCount);
        }
        Set<String> permitIds = new HashSet<>();
        for (int permitIndex = 0; permitIndex < permitCount; permitIndex++) {
            permitIds.add(readBoundedText(buf, 2));
        }
        Set<String> comprehendedInsights = readInsights(buf, 1);
        Set<String> activeInsights = readInsights(buf, 0);
        if (buf.isReadable()) {
            throw new io.netty.handler.codec.DecoderException("术数据同步包超出已解析字段");
        }

        return new ShuSyncPacket(swordLevel, magicLevel, swordUsage, magicUsage, magic, magicUpperBound,
                usageCounts, learnedIds, permitIds, comprehendedInsights, activeInsights);
    }

    public boolean matches(ShuSyncPacket other) {
        return other != null
                && swordLevel == other.swordLevel
                && magicLevel == other.magicLevel
                && swordUsage == other.swordUsage
                && magicUsage == other.magicUsage
                && magic == other.magic
                && magicUpperBound == other.magicUpperBound
                && usageCounts.equals(other.usageCounts)
                && learnedIds.equals(other.learnedIds)
                && permitIds.equals(other.permitIds)
                && comprehendedInsights.equals(other.comprehendedInsights)
                && activeInsights.equals(other.activeInsights);
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        contextSupplier.get().enqueueWork(() -> {
            // 在客户端存储同步数据
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                ClientShuCache.update(swordLevel, magicLevel, swordUsage, magicUsage, magic, magicUpperBound,
                        usageCounts, learnedIds, permitIds, comprehendedInsights, activeInsights);
            });
        });
        contextSupplier.get().setPacketHandled(true);
    }

    public static void register(SimpleChannel channel, int packetId) {
        channel.registerMessage(packetId,
                ShuSyncPacket.class,
                ShuSyncPacket::encode,
                ShuSyncPacket::decode,
                ShuSyncPacket::handle
        );
    }

    /** 按已到达的剩余字节、每条最小开销和后续必须字段，限制本段条数。 */
    private static int countLimit(FriendlyByteBuf buf, int entryOverhead, int followingSections) {
        int reservedBytes = followingSections * SECTION_COUNT_BYTES;
        int availableBytes = buf.readableBytes() - reservedBytes;
        if (availableBytes < 0 || entryOverhead < 1) {
            return 0;
        }
        return availableBytes / entryOverhead;
    }

    /** 读取一条编号，并给后续必须的计数字段留出字节。长度仍由现有 UTF 限制检查。 */
    private static String readBoundedText(FriendlyByteBuf buf, int followingSections) {
        int reservedBytes = followingSections * SECTION_COUNT_BYTES;
        if (buf.readableBytes() < STRING_LENGTH_PREFIX + reservedBytes) {
            throw new io.netty.handler.codec.DecoderException("术式编号被截断");
        }
        int markedReader = buf.readerIndex();
        int textBytes = readTextLength(buf, reservedBytes);
        if (buf.readableBytes() < textBytes + reservedBytes) {
            buf.readerIndex(markedReader);
            throw new io.netty.handler.codec.DecoderException("术式编号长度被截断: " + textBytes);
        }
        buf.readerIndex(markedReader);
        return buf.readUtf();
    }

    /** 先读现有 UTF 的变长长度，确认正文和后续计数字段都还在包里。 */
    private static int readTextLength(FriendlyByteBuf buf, int reservedBytes) {
        int markedReader = buf.readerIndex();
        int length = 0;
        int shift = 0;
        for (int prefixIndex = 0; prefixIndex < 5; prefixIndex++) {
            if (buf.readableBytes() <= reservedBytes) {
                buf.readerIndex(markedReader);
                throw new io.netty.handler.codec.DecoderException("术式编号长度被截断");
            }
            int current = buf.readUnsignedByte();
            length |= (current & 0x7F) << shift;
            if ((current & 0x80) == 0) {
                if (length < 0) {
                    buf.readerIndex(markedReader);
                    throw new io.netty.handler.codec.DecoderException("术式编号长度无效");
                }
                return length;
            }
            shift += 7;
        }
        buf.readerIndex(markedReader);
        throw new io.netty.handler.codec.DecoderException("术式编号长度无效");
    }

    private static void writeInsights(FriendlyByteBuf buf, Set<String> insightIds) {
        buf.writeInt(insightIds.size());
        for (String insightId : insightIds) {
            buf.writeUtf(insightId);
        }
    }

    private static Set<String> readInsights(FriendlyByteBuf buf, int followingSections) {
        if (buf.readableBytes() < SECTION_COUNT_BYTES * (followingSections + 1)) {
            throw new io.netty.handler.codec.DecoderException("insightCount 被截断");
        }
        int count = buf.readInt();
        int limit = countLimit(buf, STRING_LENGTH_PREFIX, followingSections);
        if (count < 0 || count > limit) {
            throw new io.netty.handler.codec.DecoderException("insightCount 无效: " + count);
        }
        Set<String> insightIds = new HashSet<>();
        for (int index = 0; index < count; index++) {
            String insightId = readBoundedText(buf, followingSections);
            if (WorldInsights.known(insightId)) {
                insightIds.add(insightId);
            }
        }
        return insightIds;
    }

    public static class Registration implements NetworkPacket {
        @Override
        public void register(SimpleChannel channel, int packetId) {
            ShuSyncPacket.register(channel, packetId);
        }
    }

    /**
     * 客户端缓存 - 存储从服务端同步的术数据
     * 供术管理GUI读取
     */
    public static class ClientShuCache {
        private static int swordLevel = 0;
        private static int magicLevel = 0;
        private static int swordUsage = 0;
        private static int magicUsage = 0;
        private static int magic = 0;
        private static int magicUpperBound = 0;
        private static final Map<String, Integer> usageCounts = new HashMap<>();
        private static final Set<String> learnedIds = new HashSet<>();
        private static Set<String> permitIds = Set.of();
        private static Set<String> comprehendedInsights = Set.of();
        private static Set<String> activeInsights = Set.of();

        public static void update(int swordLevel, int magicLevel, int swordUsage, int magicUsage, int magic, int magicUpperBound,
                                  Map<String, Integer> usageCounts, Set<String> learnedIds, Set<String> permitIds,
                                  Set<String> comprehendedInsights, Set<String> activeInsights) {
            ClientShuCache.swordLevel = swordLevel;
            ClientShuCache.magicLevel = magicLevel;
            ClientShuCache.swordUsage = swordUsage;
            ClientShuCache.magicUsage = magicUsage;
            ClientShuCache.magic = magic;
            ClientShuCache.magicUpperBound = magicUpperBound;
            ClientShuCache.usageCounts.clear();
            ClientShuCache.usageCounts.putAll(usageCounts);
            ClientShuCache.learnedIds.clear();
            ClientShuCache.learnedIds.addAll(learnedIds);
            ClientShuCache.permitIds = Set.copyOf(permitIds);
            ClientShuCache.comprehendedInsights = Set.copyOf(comprehendedInsights);
            ClientShuCache.activeInsights = Set.copyOf(activeInsights);
        }

        public static int getSwordLevel() { return swordLevel; }
        public static int getMagicLevel() { return magicLevel; }
        public static int getSwordUsage() { return swordUsage; }
        public static int getMagicUsage() { return magicUsage; }
        public static int getMagic() { return magic; }
        public static int getMagicMax() { return magicUpperBound; }
        public static int getUsageCount(String techniqueId) { return usageCounts.getOrDefault(techniqueId, 0); }
        public static boolean hasLearned(String techniqueId) { return learnedIds.contains(techniqueId); }
        public static Set<String> getLearnedIds() { return learnedIds; }
        public static Map<String, Integer> getUsageCounts() { return usageCounts; }
        public static Set<String> getPermitIds() { return permitIds; }
        public static boolean hasPermit(String techniqueId) { return permitIds.contains(techniqueId); }
        public static boolean hasInsight(String insightId) { return comprehendedInsights.contains(insightId); }
        public static boolean insightActive(String insightId) { return activeInsights.contains(insightId); }
        public static Set<String> comprehendedInsights() { return comprehendedInsights; }
        public static Set<String> activeInsights() { return activeInsights; }

        /**
         * 检查术是否已解锁（客户端版本）
         */
        public static boolean isUnlocked(Technique technique) {
            if (permitIds.contains(technique.getId())) {
                return true;
            }
            if (technique.getType() == com.bslx.XueXiMod.shu.TechniqueType.UNIVERSAL
                    || technique.getType() == com.bslx.XueXiMod.shu.TechniqueType.MOVEMENT) {
                return true;
            }
            int level = (technique.getType() == com.bslx.XueXiMod.shu.TechniqueType.SWORD) ? swordLevel : magicLevel;
            return level >= technique.getUnlockLevel();
        }
    }
}
