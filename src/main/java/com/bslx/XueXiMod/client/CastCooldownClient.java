package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.item.StaffItem;
import com.bslx.XueXiMod.item.SkillCarrier;
import com.bslx.XueXiMod.network.CastCooldownSyncPacket;
import com.bslx.XueXiMod.network.CooldownSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 客户端只保存本人最新快照，并按服务端时间插值。 */
public final class CastCooldownClient {
    public static final UUID ABSENT_STAFF = new UUID(0L, 0L);
    private static final Object LOCK = new Object();
    private static long acceptedSequence = -1L;
    private static CooldownSnapshot snapshot;
    private static CastCooldownDisplay.Anchor anchor = new CastCooldownDisplay.Anchor(0L, 0D, false);
    private static double connectionTick;
    private static double frameFraction;

    private CastCooldownClient() {
    }

    public static void accept(CastCooldownSyncPacket packet) {
        accept(packet, clientNow());
    }

    public static void accept(CastCooldownSyncPacket packet, double clientNow) {
        if (packet == null) {
            return;
        }
        synchronized (LOCK) {
            if (packet.sequence() <= acceptedSequence) {
                return;
            }
            long incoming = packet.snapshot().gameTime();
            double displayed = anchor.present() ? CastCooldownDisplay.shownTick(anchor, clientNow) : incoming;
            acceptedSequence = packet.sequence();
            snapshot = packet.snapshot();
            anchor = CastCooldownDisplay.retarget(anchor, displayed, incoming, clientNow);
        }
    }

    public static void clear() {
        synchronized (LOCK) {
            acceptedSequence = -1L;
            snapshot = null;
            anchor = new CastCooldownDisplay.Anchor(0L, 0D, false);
            connectionTick = 0D;
            frameFraction = 0D;
        }
    }

    /** 同一连接内的单调时钟。暂停不前进；切维和重生替换玩家后继续走。 */
    public static void advanceConnectionTick(boolean clientPaused) {
        synchronized (LOCK) {
            if (clientPaused) {
                return;
            }
            connectionTick += 1D;
            frameFraction = 0D;
        }
    }

    /** 渲染帧只改变当前 tick 内的小数。暂停时冻结，不能另起一条时间。 */
    public static void showFrameFraction(float partialTick, boolean clientPaused) {
        synchronized (LOCK) {
            if (clientPaused) {
                return;
            }
            frameFraction = Float.isNaN(partialTick) ? 0D : Math.max(0D, Math.min(partialTick, 1D));
        }
    }

    public static CooldownSnapshot current() {
        synchronized (LOCK) {
            return snapshot;
        }
    }

    public static long acceptedSequence() {
        synchronized (LOCK) {
            return acceptedSequence;
        }
    }

    static CastCooldownDisplay.Indicator itemIndicator(Player player, ItemStack stack, int inventorySlot) {
        if (player == null || stack == null || stack.isEmpty()) {
            return CastCooldownDisplay.Indicator.NONE;
        }
        CooldownSnapshot current = current();
        if (current == null) {
            return CastCooldownDisplay.Indicator.NONE;
        }
        boolean staff = StaffItem.holds(stack);
        return CastCooldownDisplay.hotbarIndicator(current.carriers(), staff, stack.is(Items.WOODEN_SWORD),
                StaffItem.peekPayIdentity(stack), inventorySlot, player.getInventory().selected, displayTick(current));
    }

    public static CastCooldownDisplay.Assembly assembly(int logicalSlot, boolean staff, boolean peach) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        CooldownSnapshot current = current();
        if (player == null || current == null) {
            return CastCooldownDisplay.Assembly.EMPTY;
        }
        ItemStack held = player.getMainHandItem();
        int selected = player.getInventory().selected;
        CooldownSnapshot.Carrier carrier = heldCarrier(current, held, selected, logicalSlot);
        return CastCooldownDisplay.Assembly.forPage(current, carrier, staff, peach, displayTick(current));
    }

    static CooldownSnapshot.Carrier heldCarrier(CooldownSnapshot current, ItemStack held, int selected, int logicalSlot) {
        if (current == null || held == null || held.isEmpty()) {
            return null;
        }
        CooldownSnapshot.Carrier carrier = CastCooldownDisplay.heldChain(current.carriers(), StaffItem.holds(held),
                SkillCarrier.acceptsSwordSkill(held), StaffItem.peekPayIdentity(held), selected, logicalSlot);
        return carrier != null && carrier.peach() && !held.is(Items.WOODEN_SWORD) ? null : carrier;
    }

    static double displayTick(CooldownSnapshot current) {
        if (current == null) {
            return 0D;
        }
        double clientNow = clientNow();
        synchronized (LOCK) {
            return CastCooldownDisplay.shownTick(anchor, clientNow);
        }
    }

    static double displayTick(double clientNow) {
        synchronized (LOCK) {
            return CastCooldownDisplay.shownTick(anchor, clientNow);
        }
    }

    static double shownConnectionTick() {
        synchronized (LOCK) {
            return CastCooldownDisplay.shownTick(anchor, clientNow());
        }
    }

    private static double clientNow() {
        synchronized (LOCK) {
            return connectionTick + frameFraction;
        }
    }

    public static Map<Integer, String> copySlots(Map<Integer, String> slots) {
        return slots == null || slots.isEmpty() ? Map.of() : Collections.unmodifiableMap(new HashMap<>(slots));
    }
}
