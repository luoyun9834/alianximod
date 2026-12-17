package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.item.StaffItem;
import com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 服务端只在冷却、手持或装配指纹变化时发送，另留低频兜底。 */
public final class CastCooldownSync {
    public static final int WATCH_INTERVAL = 20;
    private static final String SWORD_CHAINS = "xueximod_bound_skills";
    private static final String PEACH_CHAIN = "xueximod_peach_mixed_chain";
    private static final String STAFF_CHAIN = "xueximod_staff_skills";
    private static final ConcurrentHashMap<UUID, Delivery> DELIVERIES = new ConcurrentHashMap<>();

    private CastCooldownSync() {
    }

    public static void clear() {
        DELIVERIES.clear();
    }

    public static void forget(ServerPlayer player) {
        if (player != null) {
            DELIVERIES.remove(player.getUUID());
        }
    }

    public static void send(ServerPlayer player) {
        if (player == null || player.connection == null) {
            return;
        }
        CooldownSnapshot snapshot = CastCooldown.snapshot(player);
        Delivery previous = DELIVERIES.get(player.getUUID());
        long sequence = previous == null ? 1L : previous.sequence + 1L;
        DELIVERIES.put(player.getUUID(), new Delivery(sequence, fingerprint(player, snapshot),
                player.tickCount, probe(player)));
        ModNetwork.sendToPlayer(player, new CastCooldownSyncPacket(sequence, snapshot));
    }

    public static void watch(ServerPlayer player) {
        if (player == null || player.connection == null) {
            return;
        }
        Delivery previous = DELIVERIES.get(player.getUUID());
        CastCooldownGate.Probe current = probe(player);
        int tick = player.tickCount;
        int lastSnapshotTick = previous == null ? tick : previous.snapshotTick;
        if (previous != null && !CastCooldownGate.due(previous.probe, current, tick, lastSnapshotTick, WATCH_INTERVAL)) {
            return;
        }
        CooldownSnapshot snapshot = CastCooldown.snapshot(player);
        String fingerprint = fingerprint(player, snapshot);
        if (previous != null && previous.fingerprint.equals(fingerprint)) {
            DELIVERIES.put(player.getUUID(), new Delivery(previous.sequence, fingerprint, tick, current));
            return;
        }
        long sequence = previous == null ? 1L : previous.sequence + 1L;
        DELIVERIES.put(player.getUUID(), new Delivery(sequence, fingerprint, tick, current));
        ModNetwork.sendToPlayer(player, new CastCooldownSyncPacket(sequence, snapshot));
    }

    static CastCooldownGate.Probe probe(ServerPlayer player) {
        ItemStack mainHand = player.getMainHandItem();
        return new CastCooldownGate.Probe(CastCooldown.revision(player), player.getInventory().selected,
                handIdentity(mainHand), assemblyMark(player, mainHand), PeachZhuozhuoState.readsMixedChain(player),
                carrierPulse(player));
    }

    private static String handIdentity(ItemStack mainHand) {
        return mainHand.getItem().getDescriptionId() + ":" + StaffItem.holds(mainHand) + ":" + StaffItem.peekPayIdentity(mainHand);
    }

    /** 读取已经记下的短冷却和各把伞的标签。不解析术式，也不编译释放链。 */
    static String carrierPulse(ServerPlayer player) {
        StringBuilder pulse = new StringBuilder();
        ItemStack swordProbe = ItemStack.EMPTY;
        for (int logicalSlot = 0; logicalSlot < 4; logicalSlot++) {
            pulse.append(CastCooldown.readyTick(player, swordProbe, logicalSlot)).append(':');
            pulse.append(CastCooldown.executing(player, swordProbe, logicalSlot) ? '1' : '0').append(',');
        }
        int containerSize = player.getInventory().getContainerSize();
        for (int inventorySlot = 0; inventorySlot < containerSize; inventorySlot++) {
            ItemStack stack = player.getInventory().getItem(inventorySlot);
            if (!StaffItem.holds(stack)) {
                continue;
            }
            UUID staffId = StaffItem.peekPayIdentity(stack);
            pulse.append(inventorySlot).append('=').append(staffId == null ? "none" : staffId).append('@');
            pulse.append(CastCooldown.readyTick(player, stack, 0)).append('@');
            boolean executing = CastCooldown.executing(player, stack, 0);
            pulse.append(executing ? '1' : '0').append('@');
            pulse.append(Integer.toHexString(storedHash(stack.getTag(), STAFF_CHAIN))).append('|');
        }
        return pulse.toString();
    }

    /** 只哈希已经在内存里的装配标签，不解析术式，也不编译释放链。 */
    static String assemblyMark(ServerPlayer player, ItemStack mainHand) {
        CompoundTag persistent = player.getPersistentData();
        CompoundTag staffTag = mainHand.getTag();
        return Integer.toHexString(storedHash(persistent, SWORD_CHAINS))
                + ":" + Integer.toHexString(storedHash(persistent, PEACH_CHAIN))
                + ":" + Integer.toHexString(storedHash(staffTag, STAFF_CHAIN));
    }

    private static int storedHash(CompoundTag root, String key) {
        if (root == null || key == null || !root.contains(key)) {
            return 0;
        }
        return root.getCompound(key).hashCode();
    }

    static String fingerprint(ServerPlayer player, CooldownSnapshot snapshot) {
        return player.getInventory().selected + "|" + handIdentity(player.getMainHandItem()) + "|" + snapshotFingerprint(snapshot);
    }

    static String snapshotFingerprint(CooldownSnapshot snapshot) {
        return snapshot.revision() + "|" + snapshot.independent() + "|" + snapshot.carriers();
    }

    static long nextSequence(ServerPlayer player) {
        Delivery delivery = DELIVERIES.get(player.getUUID());
        return delivery == null ? 1L : delivery.sequence + 1L;
    }

    private record Delivery(long sequence, String fingerprint, int snapshotTick, CastCooldownGate.Probe probe) {
        private Delivery {
            fingerprint = Objects.requireNonNull(fingerprint);
            probe = Objects.requireNonNull(probe);
        }
    }
}
