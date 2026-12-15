package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.item.StaffItem;
import com.bslx.XueXiMod.item.StaffSkills;
import com.bslx.XueXiMod.item.DaojueChargeStaff;
import com.bslx.XueXiMod.player.PlayerBoundSkills;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.skill.Skill;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 按住释放键时，冷却一结束就放链条里的下一发。松开或装配不合法就停。 */
public final class HoldRepeat {
    private static final ConcurrentHashMap<UUID, boolean[]> HELD = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, boolean[]> PHYSICAL = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, boolean[]> FRESH_EDGE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, boolean[]> GUIDED_SPENT = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, long[]> PRESS_TOKEN = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, boolean[]> PRESS_CANCELLED = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Runnable> GUIDED_CLOSERS = new ConcurrentHashMap<>();
    private static long nextPressToken = 1L;

    private HoldRepeat() {
    }

    static void arm(ServerPlayer player, int slot) {
        if (player == null || slot < 0 || slot > 3) {
            return;
        }
        boolean[] slots = HELD.computeIfAbsent(player.getUUID(), playerId -> new boolean[4]);
        slots[slot] = true;
        notePhysical(player.getUUID(), slot, true);
    }

    static void drop(ServerPlayer player, int slot) {
        if (player == null) {
            return;
        }
        drop(player.getUUID(), slot);
    }

    /** 物理松手。清掉这一按住周期，下一次新按下才能再开引导。 */
    static void dropPhysical(ServerPlayer player, int slot) {
        if (player == null) {
            return;
        }
        UUID playerId = player.getUUID();
        drop(playerId, slot);
        notePhysical(playerId, slot, false);
        noteFresh(playerId, slot, false);
        noteSpent(playerId, slot, false);
    }

    /** 界面或资格导致的输入取消。不把它当成物理松手。 */
    static void suspend(ServerPlayer player, int slot) {
        if (player == null) {
            return;
        }
        drop(player.getUUID(), slot);
    }

    public static void dropAll(UUID playerId) {
        if (playerId != null) {
            HELD.remove(playerId);
            PHYSICAL.remove(playerId);
            FRESH_EDGE.remove(playerId);
            GUIDED_SPENT.remove(playerId);
        PRESS_TOKEN.remove(playerId);
        PRESS_CANCELLED.remove(playerId);
            for (int slot = 0; slot < 4; slot++) {
                closeGuided(playerId, slot);
            }
        }
    }

    static void clear() {
        HELD.clear();
        PHYSICAL.clear();
        FRESH_EDGE.clear();
        GUIDED_SPENT.clear();
        PRESS_TOKEN.clear();
        PRESS_CANCELLED.clear();
        List<Runnable> closers = List.copyOf(GUIDED_CLOSERS.values());
        GUIDED_CLOSERS.clear();
        for (Runnable closer : closers) {
            closer.run();
        }
    }

    public static void tick(MinecraftServer server) {
        if (server == null || HELD.isEmpty()) {
            return;
        }
        for (UUID playerId : List.copyOf(HELD.keySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            boolean[] slots = HELD.get(playerId);
            if (player == null || !player.isAlive() || slots == null) {
                if (player == null || slots == null) {
                    HELD.remove(playerId);
                }
                continue;
            }
            for (int slot = 0; slot < slots.length; slot++) {
                if (!slots[slot]) {
                    continue;
                }
                if (slot == 0 && DaojueChargeStaff.marked(player.getMainHandItem())) {
                    slots[slot] = false;
                    continue;
                }
                if (CastCooldown.busy(player, player.getMainHandItem(), slot)) {
                    continue;
                }
                if (waitsForFreshPress(player, slot)) {
                    continue;
                }
                if (guidedSpent(player.getUUID(), slot)) {
                    continue;
                }
                if (!SkillUsePacket.offer(player, slot, false)) {
                    slots[slot] = false;
                }
            }
        }
    }

    public static boolean held(UUID playerId, int slot) {
        boolean[] slots = HELD.get(playerId);
        return slots != null && slot >= 0 && slot < slots.length && slots[slot];
    }

    /** 这一槽的物理按键仍按着。界面取消后可以仍为真。 */
    public static boolean physicallyHeld(UUID playerId, int slot) {
        return flag(PHYSICAL, playerId, slot);
    }

    /** 只有服务端看到的新按下边沿为真。恢复后仍按住不会再变成新按下。 */
    public static boolean consumeFreshPress(UUID playerId, int slot) {
        if (!flag(FRESH_EDGE, playerId, slot)) {
            return false;
        }
        noteFresh(playerId, slot, false);
        return true;
    }

    /** 引导整组结束后，同一按住周期不再由按住连放推进。 */
    public static void spendGuided(UUID playerId, int slot) {
        noteSpent(playerId, slot, true);
        drop(playerId, slot);
    }

    /** 本次物理按下的令牌。资格取消不换令牌，真正松开后下一次按下才换。 */
    public static long pressToken(UUID playerId, int slot) {
        long[] tokens = PRESS_TOKEN.get(playerId);
        if (tokens == null || slot < 0 || slot >= tokens.length) {
            return 0L;
        }
        return tokens[slot];
    }

    /** 资格取消只标记这一令牌，不把它当成松手。 */
    public static void cancelPress(UUID playerId, int slot) {
        writeFlag(PRESS_CANCELLED, playerId, slot, true);
    }

    public static boolean pressCancelled(UUID playerId, int slot, long token) {
        return token != 0L && token == pressToken(playerId, slot) && flag(PRESS_CANCELLED, playerId, slot);
    }

    /** 当前引导组登记自己的关闭入口。新一组会替换旧入口。 */
    public static void bindGuided(UUID playerId, int slot, Runnable closer) {
        if (playerId == null || slot < 0 || slot > 3 || closer == null) {
            return;
        }
        String key = guidedKey(playerId, slot);
        Runnable previous = GUIDED_CLOSERS.put(key, closer);
        if (previous != null && previous != closer) {
            previous.run();
        }
    }

    /** 当前令牌的关闭入口。新令牌会替换旧入口，旧入口先结清自己。 */
    public static void bindGuided(UUID playerId, int slot, long token, Runnable closer) {
        if (playerId == null || slot < 0 || slot > 3 || token == 0L || closer == null) {
            return;
        }
        String key = guidedTokenKey(playerId, slot, token);
        Runnable previous = GUIDED_CLOSERS.put(key, closer);
        if (previous != null && previous != closer) {
            previous.run();
        }
    }

    /** 关闭这一令牌登记过的引导组。令牌不符时不动别的组。 */
    public static void closeGuided(UUID playerId, int slot, long token) {
        if (playerId == null || slot < 0 || slot > 3 || token == 0L) {
            return;
        }
        Runnable closer = GUIDED_CLOSERS.remove(guidedTokenKey(playerId, slot, token));
        if (closer != null) {
            closer.run();
        }
    }

    /** 输入包或提交异常到达时立即关闭匹配组。没有登记时不做额外动作。 */
    public static void closeGuided(UUID playerId, int slot) {
        if (playerId == null || slot < 0 || slot > 3) {
            return;
        }
        Runnable closer = GUIDED_CLOSERS.remove(guidedKey(playerId, slot));
        long token = pressToken(playerId, slot);
        Runnable tokenCloser = token == 0L ? null : GUIDED_CLOSERS.remove(guidedTokenKey(playerId, slot, token));
        if (closer != null) {
            closer.run();
        }
        if (tokenCloser != null && tokenCloser != closer) {
            tokenCloser.run();
        }
    }

    private static String guidedTokenKey(UUID playerId, int slot, long token) {
        return playerId + ":" + slot + "#" + token;
    }

    private static String guidedKey(UUID playerId, int slot) {
        return playerId + ":" + slot;
    }

    public static boolean guidedSpent(UUID playerId, int slot) {
        return flag(GUIDED_SPENT, playerId, slot);
    }

    private static void notePhysical(UUID playerId, int slot, boolean held) {
        boolean[] slots = PHYSICAL.computeIfAbsent(playerId, ignored -> new boolean[4]);
        if (slot >= 0 && slot < slots.length) {
            boolean wasHeld = slots[slot];
            slots[slot] = held;
            if (held && !wasHeld) {
                long[] tokens = PRESS_TOKEN.computeIfAbsent(playerId, ignored -> new long[4]);
                tokens[slot] = nextPressToken++;
                noteCancelled(playerId, slot, false);
                noteFresh(playerId, slot, true);
                noteSpent(playerId, slot, false);
            } else if (!held) {
                noteCancelled(playerId, slot, false);
            }
        }
    }

    private static void noteFresh(UUID playerId, int slot, boolean fresh) {
        writeFlag(FRESH_EDGE, playerId, slot, fresh);
    }

    private static void noteSpent(UUID playerId, int slot, boolean spent) {
        writeFlag(GUIDED_SPENT, playerId, slot, spent);
    }

    private static void noteCancelled(UUID playerId, int slot, boolean cancelled) {
        writeFlag(PRESS_CANCELLED, playerId, slot, cancelled);
    }

    private static boolean flag(ConcurrentHashMap<UUID, boolean[]> flags, UUID playerId, int slot) {
        boolean[] slots = flags.get(playerId);
        return slots != null && slot >= 0 && slot < slots.length && slots[slot];
    }

    private static void writeFlag(ConcurrentHashMap<UUID, boolean[]> flags, UUID playerId, int slot, boolean value) {
        if (playerId == null || slot < 0 || slot > 3) {
            return;
        }
        boolean[] slots = flags.computeIfAbsent(playerId, ignored -> new boolean[4]);
        slots[slot] = value;
    }

    /** 看这一发真正会放的那条链。法杖不读剑技槽，避免槽里的重新点按术式把法杖连放停住。 */
    private static boolean waitsForFreshPress(ServerPlayer player, int slot) {
        ItemStack heldItem = player.getMainHandItem();
        Skill skill = StaffItem.holds(heldItem) ? StaffSkills.asSkill(heldItem)
                : slot == 0 && com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState.readsMixedChain(player)
                ? com.bslx.XueXiMod.status.wood.peach.PeachMixedChain.read(player)
                : PlayerBoundSkills.get(player, slot);
        if (skill == null) {
            return false;
        }
        for (Technique technique : skill.getTechniques()) {
            ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
            if (definition != null && definition.requiresFreshPress()) {
                return true;
            }
        }
        return false;
    }

    private static void drop(UUID playerId, int slot) {
        boolean[] slots = HELD.get(playerId);
        if (slots == null || slot < 0 || slot >= slots.length) {
            return;
        }
        slots[slot] = false;
    }
}
