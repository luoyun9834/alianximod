package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.item.SkillCarrier;
import com.bslx.XueXiMod.item.StaffItem;
import com.bslx.XueXiMod.item.StaffSkills;
import com.bslx.XueXiMod.player.PlayerBoundSkills;
import com.bslx.XueXiMod.skill.Skill;
import com.bslx.XueXiMod.status.wood.peach.PeachMixedChain;
import com.bslx.XueXiMod.status.wood.peach.PeachZhuozhuoState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** 从现有装配读出短间隔和最近可用时刻。不推进游标，也不编译施法计划。 */
public final class CooldownAvailability {
    public static final UUID ABSENT_STAFF = new UUID(0L, 0L);

    private CooldownAvailability() {
    }

    public static int gapTicks(ServerPlayer player, ItemStack carrier, int logicalSlot) {
        return gapTicks(resolve(player, carrier, logicalSlot).skill(), carrierReduction(carrier));
    }

    public static int gapTicks(Skill skill, double carrierReduction) {
        int longest = 0;
        for (IndependentCooldownRules.ProjectedStep step : IndependentCooldownRules.project(skill)) {
            for (IndependentCooldownRules.HostRef host : step.hosts()) {
                longest = Math.max(longest, IndependentCooldownRules.carrierGap(host.techniqueId(), carrierReduction));
            }
        }
        return longest;
    }

    public static ChainView resolve(ServerPlayer player, ItemStack carrier, int logicalSlot) {
        if (StaffItem.holds(carrier)) {
            return new ChainView(StaffSkills.asSkill(carrier), false);
        }
        if (player != null && logicalSlot == 0 && PeachZhuozhuoState.readsMixedChain(player)) {
            return new ChainView(PeachMixedChain.read(player), true);
        }
        if (player == null || logicalSlot < 0 || logicalSlot > 3 || !SkillCarrier.acceptsSwordSkill(carrier)) {
            return new ChainView(null, false);
        }
        return new ChainView(PlayerBoundSkills.get(player, logicalSlot), false);
    }

    public static List<CarrierView> visibleCarriers(ServerPlayer player, long now) {
        if (player == null) {
            return List.of();
        }
        List<CarrierView> carriers = new ArrayList<>();
        int selected = player.getInventory().selected;
        for (int inventorySlot = 0; inventorySlot < player.getInventory().getContainerSize(); inventorySlot++) {
            ItemStack stack = player.getInventory().getItem(inventorySlot);
            if (StaffItem.holds(stack)) {
                carriers.add(carrier(player, stack, inventorySlot, 0, now));
            }
        }
        ItemStack held = player.getInventory().getItem(selected);
        if (!StaffItem.holds(held) && SkillCarrier.acceptsSwordSkill(held)) {
            boolean mixedChain = PeachZhuozhuoState.readsMixedChain(player);
            for (HeldChain heldChain : heldChains(mixedChain)) {
                carriers.add(carrier(player, held, selected, heldChain.logicalSlot(), now));
            }
        }
        return List.copyOf(carriers);
    }

    /** 灼灼混排只占逻辑槽 0；其余剑技槽仍按各自链条显示。 */
    static List<HeldChain> heldChains(boolean mixedChain) {
        List<HeldChain> chains = new ArrayList<>(4);
        for (int logicalSlot = 0; logicalSlot <= 3; logicalSlot++) {
            chains.add(new HeldChain(logicalSlot, mixedChain && logicalSlot == 0));
        }
        return List.copyOf(chains);
    }

    /**
     * 步骤内取最晚的实际长冷却，步骤间取最早结束。
     * 有普通步骤或当前就能放的步骤时不阻断。预留没有结束时刻就不编造时长。
     */
    public static CooldownSnapshot.Window nearestBlocked(List<IndependentCooldownRules.ProjectedStep> steps,
                                                         Map<String, CooldownSnapshot.Window> committed,
                                                         Set<String> reserved) {
        if (steps == null || steps.isEmpty()) {
            return CooldownSnapshot.INACTIVE;
        }
        CooldownSnapshot.Window nearest = null;
        for (IndependentCooldownRules.ProjectedStep step : steps) {
            if (step.hosts().isEmpty()) {
                return CooldownSnapshot.INACTIVE;
            }
            long stepReady = Long.MIN_VALUE;
            long stepStart = 0L;
            boolean blocked = false;
            boolean openEnded = false;
            for (IndependentCooldownRules.HostRef host : step.hosts()) {
                CooldownSnapshot.Window window = committed == null ? null : committed.get(host.techniqueId());
                if (window != null && window.readyTick() > window.startTick()) {
                    blocked = true;
                    if (window.readyTick() > stepReady) {
                        stepReady = window.readyTick();
                        stepStart = window.startTick();
                    }
                    continue;
                }
                if (reserved != null && reserved.contains(host.techniqueId())) {
                    blocked = true;
                    openEnded = true;
                }
            }
            if (!blocked) {
                return CooldownSnapshot.INACTIVE;
            }
            if (openEnded) {
                continue;
            }
            CooldownSnapshot.Window candidate = new CooldownSnapshot.Window(stepStart, stepReady);
            if (nearest == null || candidate.readyTick() < nearest.readyTick()) {
                nearest = candidate;
            }
        }
        return nearest == null ? CooldownSnapshot.INACTIVE : nearest;
    }

    private static CarrierView carrier(ServerPlayer player, ItemStack stack, int inventorySlot,
                                       int logicalSlot, long now) {
        ChainView chain = resolve(player, stack, logicalSlot);
        List<IndependentCooldownRules.ProjectedStep> steps = IndependentCooldownRules.project(chain.skill());
        int serverTick = player == null || player.getServer() == null ? 0 : player.getServer().getTickCount();
        return new CarrierView(StaffItem.holds(stack), staffId(stack), inventorySlot, logicalSlot, chain.peach(),
                markedGap(player, stack, logicalSlot, serverTick),
                blockedWindow(player, steps, now),
                CastCooldown.executionVisible(player, stack, logicalSlot),
                slotsOf(steps));
    }

    private static CooldownSnapshot.Window markedGap(ServerPlayer player, ItemStack stack,
                                                     int logicalSlot, int serverTick) {
        if (player == null || CastCooldown.cooldownIgnored()) {
            return CooldownSnapshot.INACTIVE;
        }
        if (StaffItem.holds(stack)) {
            return CastCooldown.staffWindow(stack.getTag(), serverTick);
        }
        return CastCooldown.swordWindow(player.getUUID(), logicalSlot, serverTick);
    }

    private static CooldownSnapshot.Window blockedWindow(ServerPlayer player,
                                                         List<IndependentCooldownRules.ProjectedStep> steps,
                                                         long now) {
        Map<String, CooldownSnapshot.Window> committed = new LinkedHashMap<>();
        Set<String> reserved = new LinkedHashSet<>();
        for (IndependentCooldownRules.ProjectedStep step : steps) {
            for (IndependentCooldownRules.HostRef host : step.hosts()) {
                String techniqueId = host.techniqueId();
                if (committed.containsKey(techniqueId) || reserved.contains(techniqueId)) {
                    continue;
                }
                CooldownSnapshot.Window window = IndependentCooldownStore.activeWindow(player, techniqueId, now);
                if (window.readyTick() > window.startTick()) {
                    committed.put(techniqueId, window);
                } else if (IndependentCooldownStore.reserved(player, techniqueId)) {
                    reserved.add(techniqueId);
                }
            }
        }
        return nearestBlocked(steps, committed, reserved);
    }

    private static Map<Integer, String> slotsOf(List<IndependentCooldownRules.ProjectedStep> steps) {
        Map<Integer, String> slots = new LinkedHashMap<>();
        for (IndependentCooldownRules.ProjectedStep step : steps) {
            for (IndependentCooldownRules.HostRef host : step.hosts()) {
                slots.putIfAbsent(host.assemblySlot(), host.techniqueId());
            }
        }
        return Map.copyOf(slots);
    }

    private static UUID staffId(ItemStack stack) {
        UUID identity = StaffItem.peekPayIdentity(stack);
        return identity == null ? ABSENT_STAFF : identity;
    }

    private static double carrierReduction(ItemStack stack) {
        return IndependentCooldownRules.carrierReduction(stack);
    }

    public record ChainView(Skill skill, boolean peach) {
    }

    public record HeldChain(int logicalSlot, boolean peach) {
    }

    public record CarrierView(boolean staff, UUID staffId, int inventorySlot, int logicalSlot, boolean peach,
                              CooldownSnapshot.Window gap, CooldownSnapshot.Window allBlocked, boolean executing,
                              Map<Integer, String> independentSlots) {
    }
}
