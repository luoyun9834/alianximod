package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.item.StaffItem;
import com.bslx.XueXiMod.item.StaffSkills;
import com.bslx.XueXiMod.player.PlayerBoundSkills;
import com.bslx.XueXiMod.skill.Skill;
import com.bslx.XueXiMod.status.wood.peach.PeachMixedChain;
import com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 每条剑技、每根法杖各自记住下一次从哪一发开始。装配变了就回到第一发。 */
final class ChainProgress {
    private static final String STEP = "xueximod_chain_step";
    private static final String SIGN = "xueximod_chain_sign";
    private static final String PAY_ID = "xuexi_pay_id";
    private static final ConcurrentHashMap<UUID, int[]> SWORD_STEP = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, String[]> SWORD_SIGN = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, Integer> PEACH_STEP = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, String> PEACH_SIGN = new ConcurrentHashMap<>();

    private ChainProgress() {
    }

    static int current(ServerPlayer player, ItemStack weapon, int slot, String signature, int stepCount) {
        if (player == null || signature == null || stepCount <= 0) {
            return 0;
        }
        if (signature.startsWith("peach\n")) {
            String storedSignature = PEACH_SIGN.get(player.getUUID());
            Integer storedCursor = PEACH_STEP.get(player.getUUID());
            if (storedCursor == null || !signature.equals(storedSignature)) {
                return 0;
            }
            return storedCursor >= 0 && storedCursor < stepCount ? storedCursor : 0;
        }
        if (signature.startsWith("staff\n")) {
            if (weapon == null || weapon.isEmpty()) {
                return 0;
            }
            CompoundTag tag = weapon.getTag();
            if (tag == null || !signature.equals(tag.getString(SIGN))) {
                return 0;
            }
            int cursor = tag.getInt(STEP);
            return cursor >= 0 && cursor < stepCount ? cursor : 0;
        }
        if (slot < 0 || slot > 3) {
            return 0;
        }
        String[] signs = SWORD_SIGN.get(player.getUUID());
        int[] cursors = SWORD_STEP.get(player.getUUID());
        if (signs == null || cursors == null || !signature.equals(signs[slot])) {
            return 0;
        }
        return cursors[slot] >= 0 && cursors[slot] < stepCount ? cursors[slot] : 0;
    }

    /**
     * 核对冻结身份、当前装配和预期游标后，写入选中步的下一格。
     * 换伞、换装配或游标已被别的回调写走时拒绝。
     */
    static boolean commit(ServerPlayer player, ItemStack carrier, int slot, String signature,
                          int expectedCursor, int selectedCursor, int stepCount) {
        if (!carrierStillMatches(player, carrier, slot, signature)) {
            return false;
        }
        int storedCursor = current(player, player.getMainHandItem(), slot, signature, stepCount);
        int nextCursor = ChainCursorBoard.nextCursor(storedCursor, expectedCursor, selectedCursor, stepCount);
        if (nextCursor < 0) {
            return false;
        }
        return write(player, player.getMainHandItem(), slot, signature, nextCursor);
    }

    static String liveAssembly(ServerPlayer player, ItemStack liveHand, int slot, String signature) {
        if (player == null || signature == null) {
            return "";
        }
        if (signature.startsWith("staff\n")) {
            if (!StaffItem.holds(liveHand)) {
                return "";
            }
            return ChainSteps.assemblySignature(StaffSkills.asSkill(liveHand), "staff");
        }
        if (signature.startsWith("peach\n")) {
            if (!PeachZhuozhuoState.readsMixedChain(player)) {
                return "";
            }
            return ChainSteps.assemblySignature(PeachMixedChain.read(player), "peach");
        }
        Skill boundSkill = PlayerBoundSkills.get(player, slot);
        return ChainSteps.assemblySignature(boundSkill, "sword");
    }

    static boolean sameCarrier(ItemStack frozenCarrier, ItemStack liveHand, String signature) {
        if (signature == null || !signature.startsWith("staff\n")) {
            return true;
        }
        UUID frozenPayId = storedPayId(frozenCarrier);
        UUID livePayId = storedPayId(liveHand);
        if (frozenPayId == null && livePayId == null) {
            return frozenCarrier == liveHand;
        }
        return frozenPayId != null && frozenPayId.equals(livePayId);
    }

    static UUID storedPayId(ItemStack stack) {
        if (!StaffItem.holds(stack)) {
            return null;
        }
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.hasUUID(PAY_ID)) {
            return null;
        }
        return tag.getUUID(PAY_ID);
    }

    static void advance(ServerPlayer player, ItemStack weapon, int slot, String signature, int stepCount) {
        int cursor = current(player, weapon, slot, signature, stepCount);
        commit(player, weapon, slot, signature, cursor, cursor, stepCount);
    }

    private static boolean carrierStillMatches(ServerPlayer player, ItemStack carrier, int slot, String signature) {
        if (player == null || !player.isAlive() || player.isRemoved() || signature == null) {
            return false;
        }
        ItemStack liveHand = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (!sameCarrier(carrier, liveHand, signature)) {
            return false;
        }
        return signature.equals(liveAssembly(player, liveHand, slot, signature));
    }

    private static boolean write(ServerPlayer player, ItemStack liveHand, int slot, String signature, int nextCursor) {
        if (signature.startsWith("peach\n")) {
            PEACH_SIGN.put(player.getUUID(), signature);
            PEACH_STEP.put(player.getUUID(), nextCursor);
            return true;
        }
        if (signature.startsWith("staff\n")) {
            if (!StaffItem.holds(liveHand)) {
                return false;
            }
            CompoundTag tag = liveHand.getOrCreateTag();
            tag.putString(SIGN, signature);
            tag.putInt(STEP, nextCursor);
            return true;
        }
        if (slot < 0 || slot > 3) {
            return false;
        }
        String[] signs = SWORD_SIGN.computeIfAbsent(player.getUUID(), playerId -> new String[4]);
        int[] cursors = SWORD_STEP.computeIfAbsent(player.getUUID(), playerId -> new int[4]);
        signs[slot] = signature;
        cursors[slot] = nextCursor;
        return true;
    }
}
