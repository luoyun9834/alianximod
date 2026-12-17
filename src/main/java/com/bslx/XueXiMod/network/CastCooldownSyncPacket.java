package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.client.CastCooldownClient;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/** 只发给冷却所属玩家。客户端按传输序号丢掉迟到的旧包。 */
public final class CastCooldownSyncPacket {
    /** 主手剑、35 把背包伞、副手伞与四条剑技合计 40 条，另留扩展栏位余量。 */
    public static final int LIMIT_CARRIERS = 64;
    public static final int LIMIT_INDEPENDENT = 64;
    public static final int LIMIT_ASSEMBLY_SLOTS = 48;
    public static final int LIMIT_TECHNIQUE_BYTES = 128;

    private final long sequence;
    private final CooldownSnapshot snapshot;

    public CastCooldownSyncPacket(long sequence, CooldownSnapshot snapshot) {
        if (snapshot == null) {
            throw new IllegalArgumentException("cooldown snapshot required");
        }
        this.sequence = sequence;
        this.snapshot = bounded(snapshot);
    }

    /** 只裁剪发送副本。服务端先列伞再列剑，不能直接截掉列表末尾。 */
    private static CooldownSnapshot bounded(CooldownSnapshot source) {
        if (fits(source)) {
            return source;
        }
        List<CooldownSnapshot.Carrier> kept = new ArrayList<>(LIMIT_CARRIERS);
        Map<String, CooldownSnapshot.Window> windows = new LinkedHashMap<>();
        for (int pass = 0; pass < 2 && kept.size() < LIMIT_CARRIERS; pass++) {
            for (CooldownSnapshot.Carrier carrier : source.carriers()) {
                int slot = carrier.inventorySlot();
                boolean priority = (slot >= 0 && slot < 9) || slot == 40 || !carrier.staff();
                if (priority != (pass == 0)) {
                    continue;
                }
                Map<Integer, String> slots = new LinkedHashMap<>();
                carrier.independentSlots().forEach((index, techniqueId) -> {
                    if (index >= 0 && index < LIMIT_ASSEMBLY_SLOTS && textFits(techniqueId)) {
                        slots.put(index, techniqueId);
                        CooldownSnapshot.Window window = source.independent().get(techniqueId);
                        if (window != null && windows.size() < LIMIT_INDEPENDENT) {
                            windows.put(techniqueId, window);
                        }
                    }
                });
                kept.add(new CooldownSnapshot.Carrier(carrier.staff(), carrier.staffId(), slot, carrier.logicalSlot(),
                        carrier.peach(), carrier.gap(), carrier.allBlocked(), carrier.executing(), slots));
                if (kept.size() == LIMIT_CARRIERS) {
                    break;
                }
            }
        }
        for (var entry : source.independent().entrySet()) {
            if (windows.size() == LIMIT_INDEPENDENT) {
                break;
            }
            if (textFits(entry.getKey())) {
                windows.put(entry.getKey(), entry.getValue());
            }
        }
        return new CooldownSnapshot(source.gameTime(), source.revision(), kept, windows);
    }

    public long sequence() {
        return sequence;
    }

    public CooldownSnapshot snapshot() {
        return snapshot;
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeLong(sequence);
        buffer.writeLong(snapshot.gameTime());
        buffer.writeLong(snapshot.revision());
        buffer.writeVarInt(snapshot.carriers().size());
        for (CooldownSnapshot.Carrier carrier : snapshot.carriers()) {
            buffer.writeBoolean(carrier.staff());
            buffer.writeUUID(carrier.staffId());
            buffer.writeInt(carrier.inventorySlot());
            buffer.writeInt(carrier.logicalSlot());
            buffer.writeBoolean(carrier.peach());
            writeWindow(buffer, carrier.gap());
            writeWindow(buffer, carrier.allBlocked());
            buffer.writeBoolean(carrier.executing());
            buffer.writeVarInt(carrier.independentSlots().size());
            for (Map.Entry<Integer, String> slot : carrier.independentSlots().entrySet()) {
                buffer.writeVarInt(slot.getKey());
                buffer.writeUtf(slot.getValue(), LIMIT_TECHNIQUE_BYTES);
            }
        }
        buffer.writeVarInt(snapshot.independent().size());
        for (Map.Entry<String, CooldownSnapshot.Window> entry : snapshot.independent().entrySet()) {
            buffer.writeUtf(entry.getKey(), LIMIT_TECHNIQUE_BYTES);
            writeWindow(buffer, entry.getValue());
        }
    }

    public static boolean fits(CooldownSnapshot snapshot) {
        if (snapshot == null || snapshot.carriers().size() > LIMIT_CARRIERS
                || snapshot.independent().size() > LIMIT_INDEPENDENT) {
            return false;
        }
        for (CooldownSnapshot.Carrier carrier : snapshot.carriers()) {
            if (carrier.independentSlots().size() > LIMIT_ASSEMBLY_SLOTS) {
                return false;
            }
            for (Map.Entry<Integer, String> slot : carrier.independentSlots().entrySet()) {
                if (slot.getKey() < 0 || slot.getKey() >= LIMIT_ASSEMBLY_SLOTS || !textFits(slot.getValue())) {
                    return false;
                }
            }
        }
        for (String techniqueId : snapshot.independent().keySet()) {
            if (!textFits(techniqueId)) {
                return false;
            }
        }
        return true;
    }

    private static boolean textFits(String techniqueId) {
        return techniqueId != null && techniqueId.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= LIMIT_TECHNIQUE_BYTES;
    }

    public static CastCooldownSyncPacket decode(FriendlyByteBuf buffer) {
        long sequence = buffer.readLong();
        long gameTime = buffer.readLong();
        long revision = buffer.readLong();
        int carrierCount = buffer.readVarInt();
        if (carrierCount < 0 || carrierCount > LIMIT_CARRIERS) {
            throw new DecoderException("cooldown carrier count invalid: " + carrierCount);
        }
        List<CooldownSnapshot.Carrier> carriers = new ArrayList<>(carrierCount);
        for (int carrierIndex = 0; carrierIndex < carrierCount; carrierIndex++) {
            if (buffer.readableBytes() < 1 + 16 + 4 + 4 + 1 + 16 + 16 + 1 + 1) {
                throw new DecoderException("cooldown carrier truncated");
            }
            boolean staff = buffer.readBoolean();
            UUID staffId = buffer.readUUID();
            int inventorySlot = buffer.readInt();
            int logicalSlot = buffer.readInt();
            boolean peach = buffer.readBoolean();
            if (staff && peach) {
                throw new DecoderException("staff cannot carry a mixed sword chain");
            }
            CooldownSnapshot.Window gap = readWindow(buffer);
            CooldownSnapshot.Window allBlocked = readWindow(buffer);
            boolean executing = buffer.readBoolean();
            int slotCount = buffer.readVarInt();
            if (slotCount < 0 || slotCount > LIMIT_ASSEMBLY_SLOTS) {
                throw new DecoderException("cooldown assembly count invalid: " + slotCount);
            }
            Map<Integer, String> independentSlots = new LinkedHashMap<>();
            for (int slotIndex = 0; slotIndex < slotCount; slotIndex++) {
                int assemblySlot = buffer.readVarInt();
                if (assemblySlot < 0 || assemblySlot >= LIMIT_ASSEMBLY_SLOTS) {
                    throw new DecoderException("cooldown assembly slot invalid: " + assemblySlot);
                }
                String techniqueId = readTechnique(buffer);
                independentSlots.put(assemblySlot, techniqueId);
            }
            carriers.add(new CooldownSnapshot.Carrier(staff, staffId, inventorySlot, logicalSlot, peach,
                    gap, allBlocked, executing, independentSlots));
        }
        int independentCount = buffer.readVarInt();
        if (independentCount < 0 || independentCount > LIMIT_INDEPENDENT) {
            throw new DecoderException("cooldown technique count invalid: " + independentCount);
        }
        Map<String, CooldownSnapshot.Window> independent = new LinkedHashMap<>();
        for (int independentIndex = 0; independentIndex < independentCount; independentIndex++) {
            String techniqueId = readTechnique(buffer);
            independent.put(techniqueId, readWindow(buffer));
        }
        if (buffer.isReadable()) {
            throw new DecoderException("cooldown packet has trailing bytes");
        }
        return new CastCooldownSyncPacket(sequence,
                new CooldownSnapshot(gameTime, revision, carriers, independent));
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        if (context.getDirection().getReceptionSide().isServer()) {
            context.setPacketHandled(true);
            return;
        }
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> CastCooldownClient.accept(this)));
        context.setPacketHandled(true);
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(messageId, CastCooldownSyncPacket.class,
                CastCooldownSyncPacket::encode, CastCooldownSyncPacket::decode, CastCooldownSyncPacket::handle);
    }

    private static void writeWindow(FriendlyByteBuf buffer, CooldownSnapshot.Window window) {
        buffer.writeLong(window.startTick());
        buffer.writeLong(window.readyTick());
    }

    private static CooldownSnapshot.Window readWindow(FriendlyByteBuf buffer) {
        if (buffer.readableBytes() < 16) {
            throw new DecoderException("cooldown window truncated");
        }
        return new CooldownSnapshot.Window(buffer.readLong(), buffer.readLong());
    }

    private static String readTechnique(FriendlyByteBuf buffer) {
        int markedReader = buffer.readerIndex();
        int length = buffer.readVarInt();
        if (length < 0 || length > LIMIT_TECHNIQUE_BYTES * 3) {
            buffer.readerIndex(markedReader);
            throw new DecoderException("cooldown technique length invalid: " + length);
        }
        if (buffer.readableBytes() < length) {
            buffer.readerIndex(markedReader);
            throw new DecoderException("cooldown technique truncated");
        }
        buffer.readerIndex(markedReader);
        return buffer.readUtf(LIMIT_TECHNIQUE_BYTES);
    }
}
