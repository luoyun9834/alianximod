package com.bslx.XueXiMod.network;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 冷却包和遮罩比例的离线断言。不启动 Forge，也不读取玩家存档。 */
public final class CastCooldownSyncCheck {
    private static int failures;

    private CastCooldownSyncCheck() {
    }

    public static void main(String[] arguments) {
        roundTrip();
        carrierKinds();
        rejectOverflow();
        boundedText();
        carrierLimit();
        registration();
        if (failures != 0) {
            throw new IllegalStateException("cooldown checks failed: " + failures);
        }
        System.out.println("PASS cast cooldown sync");
    }

    private static void roundTrip() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            CooldownSnapshot original = sample();
            new CastCooldownSyncPacket(7L, original).encode(buffer);
            CastCooldownSyncPacket decoded = CastCooldownSyncPacket.decode(buffer);
            check(decoded.sequence() == 7L, "传输序号丢失");
            check(original.equals(decoded.snapshot()), "快照往返不一致");
            check(!buffer.isReadable(), "往返后仍有剩余字节");
            buffer.clear();
            writeSample(buffer);
            check(original.equals(CastCooldownSyncPacket.decode(buffer).snapshot()), "协议 28 载体字段顺序错误");
            FriendlyByteBuf again = new FriendlyByteBuf(Unpooled.buffer());
            try {
                decoded.encode(again);
                CastCooldownSyncPacket second = CastCooldownSyncPacket.decode(again);
                check(second.sequence() == decoded.sequence(), "二次传输序号变化");
                check(!again.isReadable(), "二次往返后仍有剩余字节");
            } finally {
                again.release();
            }
        } finally {
            buffer.release();
        }
    }

    private static void carrierKinds() {
        UUID missing = new UUID(0L, 0L);
        CooldownSnapshot.Carrier fresh = new CooldownSnapshot.Carrier(true, missing, 3, 0, false,
                CooldownSnapshot.INACTIVE, CooldownSnapshot.INACTIVE, false, Map.of());
        CooldownSnapshot.Carrier sword = new CooldownSnapshot.Carrier(false, missing, 3, 0, false,
                CooldownSnapshot.INACTIVE, CooldownSnapshot.INACTIVE, false, Map.of());
        CooldownSnapshot staffSnapshot = new CooldownSnapshot(100L, 7L, List.of(fresh), Map.of());
        CooldownSnapshot swordSnapshot = new CooldownSnapshot(100L, 7L, List.of(sword), Map.of());
        check(transfer(staffSnapshot).equals(staffSnapshot), "无身份伞往返丢失种类");
        check(transfer(swordSnapshot).equals(swordSnapshot), "普通剑零槽往返丢失种类");
        check(!CastCooldownSync.snapshotFingerprint(staffSnapshot).equals(CastCooldownSync.snapshotFingerprint(swordSnapshot)),
                "同格全零身份换物时同步指纹必须改变");
        CooldownSnapshot later = new CooldownSnapshot(101L, 7L, List.of(sword), Map.of());
        check(CastCooldownSync.snapshotFingerprint(later).equals(CastCooldownSync.snapshotFingerprint(swordSnapshot)),
                "仅时钟流逝不应重发整包");
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buffer.writeLong(1L);
            buffer.writeLong(100L);
            buffer.writeLong(7L);
            buffer.writeVarInt(1);
            writeCarrier(buffer, true, missing, 3, 0, true, 0L, 0L, 0L, 0L, false, Map.of());
            buffer.writeVarInt(0);
            expectFailure(buffer, "伞载体不能兼作桃花混合链");
        } finally {
            buffer.release();
        }
    }

    private static void rejectOverflow() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buffer.writeLong(1L);
            buffer.writeLong(10L);
            buffer.writeLong(1L);
            buffer.writeVarInt(CastCooldownSyncPacket.LIMIT_CARRIERS + 1);
            expectFailure(buffer, "载体数量应被拒绝");
            buffer.clear();
            new CastCooldownSyncPacket(1L, sample()).encode(buffer);
            buffer.writeByte(1);
            expectFailure(buffer, "尾部多余字节应被拒绝");
        } finally {
            buffer.release();
        }
    }

    private static void boundedText() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buffer.writeVarInt(4);
            buffer.writeByte('a');
            expectTextFailure(buffer, "截断的术式编号应被拒绝");
            buffer.clear();
            buffer.writeVarInt(CastCooldownSyncPacket.LIMIT_TECHNIQUE_BYTES * 3 + 1);
            expectTextFailure(buffer, "超长术式编号应被拒绝");
        } finally {
            buffer.release();
        }
    }

    private static void carrierLimit() {
        check(CastCooldownSyncPacket.fits(carriers(CastCooldownSyncPacket.LIMIT_CARRIERS)), "合法可见载体应能编码");
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            CooldownSnapshot legal = carriers(CastCooldownSyncPacket.LIMIT_CARRIERS);
            new CastCooldownSyncPacket(9L, legal).encode(buffer);
            CastCooldownSyncPacket decoded = CastCooldownSyncPacket.decode(buffer);
            check(decoded.snapshot().carriers().size() == CastCooldownSyncPacket.LIMIT_CARRIERS, "上限载体往返后数量变化");
            check(!buffer.isReadable(), "上限载体往返后仍有剩余字节");
        } finally {
            buffer.release();
        }
        List<CooldownSnapshot.Carrier> full = new ArrayList<>(carriers(36).carriers());
        full.remove(0);
        full.add(carriers(41).carriers().get(40));
        for (int chain = 0; chain < 4; chain++) {
            full.add(new CooldownSnapshot.Carrier(false, new UUID(0, 0), 0, chain, chain == 0,
                    new CooldownSnapshot.Window(100, 110 + chain), CooldownSnapshot.INACTIVE, false,
                    Map.of(chain, "fire_nether_gloom")));
        }
        CooldownSnapshot normal = new CooldownSnapshot(105, 3, full, sample().independent());
        check(full.size() == 40 && transfer(normal).equals(normal), "满背包、副手与四条链应完整往返");
        List<CooldownSnapshot.Carrier> extended = new ArrayList<>();
        for (int slot = 41; slot < 41 + CastCooldownSyncPacket.LIMIT_CARRIERS; slot++) {
            extended.add(new CooldownSnapshot.Carrier(true, new UUID(1, slot), slot, 0, false,
                    CooldownSnapshot.INACTIVE, CooldownSnapshot.INACTIVE, false, Map.of()));
        }
        extended.addAll(full);
        CooldownSnapshot oversized = new CooldownSnapshot(105, 3, extended, normal.independent());
        CooldownSnapshot filtered = transfer(oversized);
        check(!CastCooldownSyncPacket.fits(oversized) && CastCooldownSyncPacket.fits(filtered), "仅裁剪发送副本");
        check(filtered.carriers().size() == CastCooldownSyncPacket.LIMIT_CARRIERS, "扩展背包超限未受控");
        for (var carrier : full) {
            if (carrier.inventorySlot() < 9 || carrier.inventorySlot() == 40) {
                check(filtered.carriers().contains(carrier), "丢失快捷栏、副手或剑槽 " + carrier);
            }
        }
        check(filtered.independent().equals(normal.independent()), "过滤后宿主窗口丢失");
    }

    private static CooldownSnapshot transfer(CooldownSnapshot snapshot) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            new CastCooldownSyncPacket(10L, snapshot).encode(buffer);
            return CastCooldownSyncPacket.decode(buffer).snapshot();
        } finally {
            buffer.release();
        }
    }

    private static void registration() {
        try {
            String network = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/network/ModNetwork.java"));
            check("28".equals(ModNetwork.PROTOCOL) && network.contains("PROTOCOL_VERSION = \"28\""), "载体字段要求协议 28");
            check(network.contains("UmbrellaVisual.register(CHANNEL, 49)"), "49 号没有登记伞外观包");
            check(network.contains("CastCooldownSyncPacket.register(CHANNEL, 48)"), "48 号没有登记冷却包");
            String cooldown = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/network/CastCooldown.java"));
            check(cooldown.contains("UmbrellaVisual.released(player, weapon)"), "施法时伞外观触发入口丢失");
            String watch = Files.readString(Path.of("src/main/java/com/bslx/XueXiMod/network/CastCooldownWatch.java"));
            check(!watch.contains("com.bslx.XueXiMod.client"), "服务端监听引用了客户端类");
        } catch (java.io.IOException failure) {
            check(false, "无法读取协议登记");
        }
    }

    private static CooldownSnapshot sample() {
        return new CooldownSnapshot(120L, 9L, List.of(
                new CooldownSnapshot.Carrier(true, UUID.fromString("12345678-1234-1234-1234-1234567890ab"), 3, 0, false,
                        new CooldownSnapshot.Window(100L, 110L), new CooldownSnapshot.Window(100L, 500L), false,
                        Map.of(0, "fire_nether_gloom", 47, "fire_nether_gloom")),
                new CooldownSnapshot.Carrier(false, new UUID(0L, 0L), 3, 2, false,
                        new CooldownSnapshot.Window(100L, 104L), new CooldownSnapshot.Window(0L, 0L), true, Map.of())),
                Map.of("fire_nether_gloom", new CooldownSnapshot.Window(100L, 500L)));
    }

    private static CooldownSnapshot carriers(int carrierCount) {
        List<CooldownSnapshot.Carrier> carriers = new ArrayList<>();
        for (int index = 0; index < carrierCount; index++) {
            carriers.add(new CooldownSnapshot.Carrier(true, new UUID(0L, index + 1L), index, 0, false,
                    CooldownSnapshot.INACTIVE, CooldownSnapshot.INACTIVE, false, Map.of()));
        }
        return new CooldownSnapshot(1L, 1L, carriers, Map.of());
    }

    private static void writeSample(FriendlyByteBuf buffer) {
        buffer.writeLong(7L);
        buffer.writeLong(120L);
        buffer.writeLong(9L);
        buffer.writeVarInt(2);
        writeCarrier(buffer, true, UUID.fromString("12345678-1234-1234-1234-1234567890ab"), 3, 0, false,
                100L, 110L, 100L, 500L, false, Map.of(0, "fire_nether_gloom", 47, "fire_nether_gloom"));
        writeCarrier(buffer, false, new UUID(0L, 0L), 3, 2, false, 100L, 104L, 0L, 0L, true, Map.of());
        buffer.writeVarInt(1);
        buffer.writeUtf("fire_nether_gloom", CastCooldownSyncPacket.LIMIT_TECHNIQUE_BYTES);
        buffer.writeLong(100L);
        buffer.writeLong(500L);
    }

    private static void writeCarrier(FriendlyByteBuf buffer, boolean staff, UUID staffId, int inventorySlot, int logicalSlot,
                                     boolean peach, long gapStart, long gapReady, long blockedStart, long blockedReady,
                                     boolean executing, Map<Integer, String> slots) {
        buffer.writeBoolean(staff);
        buffer.writeUUID(staffId);
        buffer.writeInt(inventorySlot);
        buffer.writeInt(logicalSlot);
        buffer.writeBoolean(peach);
        buffer.writeLong(gapStart);
        buffer.writeLong(gapReady);
        buffer.writeLong(blockedStart);
        buffer.writeLong(blockedReady);
        buffer.writeBoolean(executing);
        buffer.writeVarInt(slots.size());
        for (Map.Entry<Integer, String> slot : slots.entrySet()) {
            buffer.writeVarInt(slot.getKey());
            buffer.writeUtf(slot.getValue(), CastCooldownSyncPacket.LIMIT_TECHNIQUE_BYTES);
        }
    }

    private static void expectTextFailure(FriendlyByteBuf buffer, String message) {
        boolean failed = false;
        try {
            java.lang.reflect.Method method = CastCooldownSyncPacket.class.getDeclaredMethod("readTechnique", FriendlyByteBuf.class);
            method.setAccessible(true);
            method.invoke(null, buffer);
        } catch (ReflectiveOperationException failure) {
            failed = failure.getCause() instanceof DecoderException;
        } catch (DecoderException failure) {
            failed = true;
        }
        check(failed, message);
    }

    private static void expectFailure(FriendlyByteBuf buffer, String message) {
        boolean failed = false;
        try {
            CastCooldownSyncPacket.decode(buffer);
        } catch (DecoderException failure) {
            failed = true;
        }
        check(failed, message);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            failures++;
            System.out.println("FAIL " + message);
        }
    }
}
