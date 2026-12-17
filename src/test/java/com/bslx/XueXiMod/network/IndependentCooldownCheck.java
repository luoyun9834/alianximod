package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.shu.ModTechniques;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.technique.release.IndependentCooldown;
import com.bslx.XueXiMod.shu.technique.release.batch.ListedRelease;
import com.bslx.XueXiMod.skill.Skill;
import com.bslx.XueXiMod.skill.SkillType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 独立冷却的纯规则、存档和三载体报价。不启动游戏。 */
public final class IndependentCooldownCheck {
    private static int assertions;
    private static int failures;

    private IndependentCooldownCheck() {
    }

    public static void main(String[] arguments) throws Exception {
        opening();
        gaps();
        carriers();
        projection();
        persistence();
        reservation();
        shortMarks();
        blockedWindows();
        revisionSignals();
        sessionReset();
        System.out.println("independent cooldown checks=" + assertions + " failures=" + failures);
        if (failures != 0) {
            System.exit(1);
        }
    }

    private static void opening() {
        same(220, IndependentCooldownRules.openingTicks(400, 200, 0.50d, 20), "test umbrella floor wins over 200");
        same(360, IndependentCooldownRules.openingTicks(400, 200, 0.10d, 20), "basic staff uses 10 percent once");
        same(400, IndependentCooldownRules.openingTicks(400, 200, 0.0d, 20), "wooden sword keeps full base");
        same(220, IndependentCooldownRules.openingTicks(400, 200, 0.90d, 20),
                "reduction above 50 percent stays capped");
        same(420, IndependentCooldownRules.openingTicks(400, 400, 0.50d, 20),
                "actual life plus buffer can outlast base");
        same(800, IndependentCooldownRules.openingTicks(800, 200, 0.0d, 20),
                "already effective base is not multiplied again");
        same(20, IndependentCooldownRules.openingTicks(0, 0, 1.0d, 20), "zero base still keeps the life buffer");
    }

    private static void gaps() {
        Technique gloom = ModTechniques.FIRE_NETHER_GLOOM;
        same(5, IndependentCooldownRules.carrierGap(gloom, 0.50d), "test umbrella gap is 5");
        same(9, IndependentCooldownRules.carrierGap(gloom, 0.10d), "basic staff gap is 9");
        same(10, IndependentCooldownRules.carrierGap(gloom, 0.0d), "wooden sword gap is 10");
        same(5, IndependentCooldownRules.carrierGap(gloom, 0.90d),
                "reduction above 50 percent stays at the capped 5 tick gap");
        same(0, IndependentCooldownRules.carrierGap(ModTechniques.FIRE_SPARK, 0.50d),
                "ordinary host stays on the old path");
        same(10, IndependentCooldown.gloom().carrierGapTicks(), "declared carrier gap stays 10");
        same(4, IndependentCooldown.gloom().minimumGapTicks(), "declared minimum gap stays 4");
        same(20, IndependentCooldown.gloom().lifetimeBufferTicks(), "declared life buffer stays 20");
    }

    private static void carriers() throws Exception {
        Skill mixed = chain(ModTechniques.FIRE_NETHER_GLOOM, ModTechniques.FIRE_SPARK);
        same(5, CooldownAvailability.gapTicks(mixed, 0.50d), "mixed test umbrella quotes 5");
        same(9, CooldownAvailability.gapTicks(mixed, 0.10d), "mixed basic staff quotes 9");
        same(10, CooldownAvailability.gapTicks(mixed, 0.0d), "mixed sword quotes 10");
        same(0, CooldownAvailability.gapTicks(chain(ModTechniques.FIRE_SPARK), 0.50d),
                "spark-only chain has no independent gap");
        java.lang.reflect.Method peek = com.bslx.XueXiMod.item.StaffItem.class.getDeclaredMethod("peekPayIdentity",
                net.minecraft.world.item.ItemStack.class);
        java.lang.reflect.Method create = com.bslx.XueXiMod.item.StaffItem.class.getDeclaredMethod("payIdentity",
                net.minecraft.world.item.ItemStack.class);
        check(java.lang.reflect.Modifier.isStatic(peek.getModifiers()), "identity peek stays static");
        check(peek.getReturnType().equals(UUID.class), "identity peek returns UUID");
        check(!peek.equals(create), "read and create remain separate methods");
    }

    private static void projection() {
        Skill reversed = chain(ModTechniques.FIRE_SPARK, ModTechniques.FIRE_NETHER_GLOOM);
        List<IndependentCooldownRules.ProjectedStep> steps = IndependentCooldownRules.project(reversed);
        same(2, steps.size(), "spark then gloom stays two steps");
        check(steps.get(0).hosts().isEmpty(), "ordinary spark is not an independent host");
        same(1, steps.get(1).hosts().size(), "gloom remains its own host");
        Map<Integer, String> slots = IndependentCooldownRules.independentSlots(reversed);
        check("fire_nether_gloom".equals(slots.get(1)), "assembly slot follows the original gloom position");
        check(!slots.containsKey(0), "spark slot is not marked independent");
    }

    private static void persistence() {
        CompoundTag persistent = new CompoundTag();
        CompoundTag root = new CompoundTag();
        ListTag windows = new ListTag();
        CompoundTag gloom = new CompoundTag();
        gloom.putString("Technique", "fire_nether_gloom");
        gloom.putLong("Start", 1_000L);
        gloom.putLong("Ready", 1_400L);
        windows.add(gloom);
        root.put("Windows", windows);
        root.putLong("Revision", 7L);
        persistent.put(IndependentCooldownStore.ROOT, root.copy());
        CompoundTag cloned = new CompoundTag();
        copy(persistent, cloned, IndependentCooldownStore.ROOT);
        CompoundTag copiedRoot = cloned.getCompound(IndependentCooldownStore.ROOT);
        CompoundTag copiedWindow = copiedRoot.getList("Windows", 10).getCompound(0);
        same(1_400L, copiedWindow.getLong("Ready"), "death clone keeps the long cooldown");
        persistent.remove("Damage");
        check(cloned.getCompound(IndependentCooldownStore.ROOT).getLong("Revision") == 7L, "revision survives clone");
        check(!cloned.contains("xuexi_pay_id"), "player cooldown does not create a staff identity");
    }

    private static void reservation() {
        IndependentCooldownStore.CooldownOwner first = owner("11111111-1111-1111-1111-111111111111");
        IndependentCooldownStore.CooldownOwner second = owner("22222222-2222-2222-2222-222222222222");
        IndependentCooldownStore.clearAll();
        UUID castId = UUID.fromString("33333333-3333-3333-3333-333333333333");
        UUID otherCast = UUID.fromString("44444444-4444-4444-4444-444444444444");
        check(IndependentCooldownStore.reserve(first, "fire_nether_gloom", castId, 0L), "first reserve is accepted");
        check(IndependentCooldownStore.reserve(first, "fire_nether_gloom", castId, 0L), "same cast repeats safely");
        check(IndependentCooldownStore.reserve(second, "fire_nether_gloom", otherCast, 0L),
                "separate offline owners keep separate reservations");
        check(!IndependentCooldownStore.reserve(first, "fire_nether_gloom", otherCast, 0L),
                "same owner rejects a second opening");
        check(IndependentCooldownRules.capability(ModTechniques.FIRE_SPARK) == null,
                "ordinary technique has no independent capability");
        check(IndependentCooldownRules.capability(ModTechniques.FIRE_NETHER_GLOOM) != null,
                "gloom keeps its declared capability");
        check(!IndependentCooldownStore.commit(first, "fire_nether_gloom", otherCast, 0L, 220),
                "old callback does not commit a new lock");
        same(0L, IndependentCooldownStore.remaining(first, "fire_nether_gloom", 0L),
                "rejected callback leaves no cooldown");
        check(IndependentCooldownStore.commit(first, "fire_nether_gloom", castId, 0L, 220),
                "matching reservation commits");
        same(220L, IndependentCooldownStore.remaining(first, "fire_nether_gloom", 0L),
                "committed opening lasts 220 at clock zero");
        same(0L, IndependentCooldownStore.remaining(second, "fire_nether_gloom", 0L),
                "players do not share the stored cooldown");
        check(!IndependentCooldownStore.reserve(first, "fire_nether_gloom", otherCast, 0L),
                "active cooldown rejects another reserve");
        IndependentCooldownStore.release(first, castId);
        same(220L, IndependentCooldownStore.remaining(first, "fire_nether_gloom", 0L),
                "releasing a spent reservation keeps the cooldown");
        Map<String, CooldownSnapshot.Window> active = IndependentCooldownStore.active(first, 0L);
        same(220L, active.get("fire_nether_gloom").readyTick(), "snapshot window uses the supplied clock");
        same(1L, IndependentCooldownStore.revision(first), "one successful commit advances revision");
        IndependentCooldownStore.clearOwner(first);
        check(!IndependentCooldownStore.reserved(first, "fire_nether_gloom"),
                "logout clears the transient reservation");
        IndependentCooldownStore.clearAll();
    }

    private static void shortMarks() {
        CastCooldown.beginSession();
        UUID swordPlayer = UUID.fromString("55555555-5555-5555-5555-555555555555");
        UUID otherPlayer = UUID.fromString("66666666-6666-6666-6666-666666666666");
        check(CastCooldown.swordWindow(swordPlayer, 0, 100).equals(CooldownSnapshot.INACTIVE),
                "idle sword gap stays inactive");
        check(CastCooldown.rememberSword(swordPlayer, 0, 100, 5_000L, 103), "three tick sprout mark is stored");
        check(CastCooldown.rememberSword(swordPlayer, 1, 100, 5_000L, 105),
                "five tick sprout mark stays on its own slot");
        window(5_000L, 5_003L, CastCooldown.swordWindow(swordPlayer, 0, 102),
                "partial three tick gap keeps the original start");
        window(5_000L, 5_005L, CastCooldown.swordWindow(swordPlayer, 1, 102),
                "five tick slot keeps its own interval");
        check(CastCooldown.swordWindow(swordPlayer, 2, 102).equals(CooldownSnapshot.INACTIVE),
                "unmarked sword slot stays inactive");
        check(CastCooldown.swordWindow(swordPlayer, 0, 103).equals(CooldownSnapshot.INACTIVE),
                "expired three tick gap becomes inactive");
        check(CastCooldown.swordWindow(swordPlayer, 1, 103).equals(CooldownSnapshot.INACTIVE) == false,
                "other slot remains after the short mark expires");
        check(!CastCooldown.rememberSword(swordPlayer, 1, 103, 9_000L, 105),
                "same ready tick does not rewrite the mark");
        window(5_000L, 5_005L, CastCooldown.swordWindow(swordPlayer, 1, 103),
                "unchanged mark keeps its original world start");
        check(CastCooldown.rememberSword(swordPlayer, 1, 103, 9_000L, 112), "active mark can extend");
        window(5_000L, 5_012L, CastCooldown.swordWindow(swordPlayer, 1, 104),
                "extension keeps the original sword start");
        check(CastCooldown.rememberSword(otherPlayer, 0, 100, 7_000L, 110),
                "another player gets an independent sword mark");
        window(7_000L, 7_010L, CastCooldown.swordWindow(otherPlayer, 0, 100), "players do not share sword gaps");
        same(10, CooldownAvailability.gapTicks(chain(ModTechniques.FIRE_NETHER_GLOOM, ModTechniques.FIRE_SPARK), 0.0d),
                "quote helper can still describe the independent gap");
        long beforeStaff = CastCooldown.combinedRevision(swordPlayer, 0L);
        check(CastCooldown.staffWindow(null, 200) == CooldownSnapshot.INACTIVE, "unused staff stays idle");
        check(CastCooldown.applyStaffMark(swordPlayer, null, 200, 8_000L, 200) == null,
                "expired mark creates no staff tag");
        same(beforeStaff, CastCooldown.combinedRevision(swordPlayer, 0L), "expired mark does not send an update");
        CompoundTag umbrella = CastCooldown.applyStaffMark(swordPlayer, null, 200, 8_000L, 205);
        same(beforeStaff + 1, CastCooldown.combinedRevision(swordPlayer, 0L), "real staff mark signals once");
        CompoundTag basicStaff = CastCooldown.applyStaffMark(swordPlayer, null, 200, 8_000L, 203);
        check(umbrella != null && !umbrella.contains("xuexi_pay_id"), "staff mark does not create a pay identity");
        window(8_000L, 8_005L, CastCooldown.staffWindow(umbrella, 201), "five tick staff mark uses the real interval");
        window(8_000L, 8_003L, CastCooldown.staffWindow(basicStaff, 201), "three tick staff mark stays separate");
        check(CastCooldown.applyStaffMark(swordPlayer, umbrella, 201, 9_500L, 205) == null,
                "staff mark is not rewritten every tick");
        CompoundTag extended = CastCooldown.applyStaffMark(swordPlayer, umbrella, 201, 9_500L, 214);
        check(extended == umbrella, "extending a staff mutates its existing tag");
        window(8_000L, 8_014L, CastCooldown.staffWindow(umbrella, 202),
                "staff extension keeps the original world start");
        window(8_000L, 8_003L, CastCooldown.staffWindow(basicStaff, 202), "extending one staff leaves the other alone");
        check(CastCooldown.staffWindow(umbrella, 214).equals(CooldownSnapshot.INACTIVE),
                "expired staff gap becomes inactive");
    }

    private static void blockedWindows() {
        IndependentCooldownStore.clearAll();
        IndependentCooldownStore.CooldownOwner stored = owner("77777777-7777-7777-7777-777777777777");
        UUID castId = UUID.fromString("88888888-8888-8888-8888-888888888888");
        check(IndependentCooldownStore.reserve(stored, "fire_nether_gloom", castId, 1_000L),
                "long cooldown reserve is accepted");
        check(IndependentCooldownStore.commit(stored, "fire_nether_gloom", castId, 1_000L, 400),
                "long cooldown commits at its real start");
        window(1_000L, 1_400L, IndependentCooldownStore.activeWindow(stored, "fire_nether_gloom", 1_100L),
                "refresh keeps the committed long cooldown start");
        window(1_000L, 1_400L, IndependentCooldownStore.activeWindow(stored, "fire_nether_gloom", 1_399L),
                "later refresh still does not move the long cooldown start");
        check(IndependentCooldownStore.activeWindow(stored, "fire_nether_gloom",
                1_400L).equals(CooldownSnapshot.INACTIVE),
                "expired long cooldown is inactive");
        CompoundTag cloned = new CompoundTag();
        com.bslx.XueXiMod.event.PlayerConnectionHandler.copyIndependentCooldown(stored.persistentData(), cloned);
        IndependentCooldownStore.CooldownOwner revived = new IndependentCooldownStore.CooldownOwner(
                stored.playerId(), cloned, null);
        window(1_000L, 1_400L, IndependentCooldownStore.activeWindow(revived, "fire_nether_gloom", 1_200L),
                "death clone keeps the original long cooldown start");
        CooldownSnapshot.Window gloom = new CooldownSnapshot.Window(1_000L, 1_400L);
        List<IndependentCooldownRules.ProjectedStep> single = List.of(step(0, "fire_nether_gloom"));
        window(1_000L, 1_400L, CooldownAvailability.nearestBlocked(single, Map.of("fire_nether_gloom", gloom),
                Set.of()),
                "single blocked step uses the stored long cooldown");
        List<IndependentCooldownRules.ProjectedStep> mixed = IndependentCooldownRules.project(
                chain(ModTechniques.FIRE_SPARK, ModTechniques.FIRE_NETHER_GLOOM));
        check(CooldownAvailability.nearestBlocked(mixed, Map.of("fire_nether_gloom", gloom), Set.of())
                .equals(CooldownSnapshot.INACTIVE), "an ordinary step keeps the chain from being fully blocked");
        CooldownSnapshot.Window earlier = new CooldownSnapshot.Window(1_200L, 1_500L);
        CooldownSnapshot.Window later = new CooldownSnapshot.Window(1_000L, 1_800L);
        List<IndependentCooldownRules.ProjectedStep> twoSteps = List.of(step(0, "later_host"), step(1, "earlier_host"));
        window(1_200L, 1_500L, CooldownAvailability.nearestBlocked(twoSteps,
                Map.of("later_host", later, "earlier_host", earlier), Set.of()),
                "nearest blocked step is the earliest real ending");
        List<IndependentCooldownRules.ProjectedStep> paired = List.of(new IndependentCooldownRules.ProjectedStep(
                List.of(0, 1), List.of(host(0, "left_host"), host(1, "right_host"))));
        window(1_400L, 1_500L, CooldownAvailability.nearestBlocked(paired,
                Map.of("left_host", new CooldownSnapshot.Window(1_100L, 1_300L),
                        "right_host", new CooldownSnapshot.Window(1_400L, 1_500L)), Set.of()),
                "a step waits for its latest real host cooldown");
        check(CooldownAvailability.nearestBlocked(single, Map.of(), Set.of("fire_nether_gloom"))
                .equals(CooldownSnapshot.INACTIVE), "a reservation without an end does not invent a duration");
        check(CooldownAvailability.nearestBlocked(paired,
                Map.of("left_host", gloom), Set.of("right_host")).equals(CooldownSnapshot.INACTIVE),
                "a reserved partner does not borrow the other host duration");
        List<CooldownAvailability.HeldChain> mixedSlots = CooldownAvailability.heldChains(true);
        List<CooldownAvailability.HeldChain> plainSlots = CooldownAvailability.heldChains(false);
        same(4, mixedSlots.size(), "peach sword still exposes every logical slot");
        check(mixedSlots.get(0).peach() && !mixedSlots.get(1).peach() && !mixedSlots.get(2).peach()
                && !mixedSlots.get(3).peach(), "peach overlay stays on the mixed slot only");
        check(plainSlots.stream().noneMatch(CooldownAvailability.HeldChain::peach),
                "ordinary sword slots are not marked peach");
    }

    private static void revisionSignals() {
        CastCooldown.beginSession();
        UUID playerId = UUID.fromString("99999999-9999-9999-9999-999999999999");
        IndependentCooldownStore.CooldownOwner stored = owner(playerId.toString());
        UUID castId = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        try {
            long beforeMark = CastCooldown.combinedRevision(playerId, 4L);
            check(CastCooldown.rememberSword(playerId, 0, 50, 2_000L, 60), "revision sample mark is stored");
            long marked = CastCooldown.combinedRevision(playerId, 4L);
            check(marked > beforeMark, "a new short cooldown advances revision");
            check(!CastCooldown.rememberSword(playerId, 0, 51, 3_000L, 60),
                    "duplicate short mark does not count as a change");
            same(marked, CastCooldown.combinedRevision(playerId, 4L), "unchanged short mark does not advance revision");
            check(CastCooldown.rememberSword(playerId, 0, 52, 3_000L, 70), "extended short mark is a change");
            check(CastCooldown.combinedRevision(playerId, 4L) > marked, "extending a short cooldown advances revision");
            String carrierKey = "sword:" + playerId + ":0";
            long beforeLock = CastCooldown.combinedRevision(playerId, 4L);
            check(CastCooldown.acquire(carrierKey), "execution lock is acquired");
            check(CastCooldown.executionHeld(carrierKey), "execution lock is visible");
            check(CastCooldown.combinedRevision(playerId, 4L) > beforeLock,
                    "taking the execution lock advances revision");
            CastCooldown.release(carrierKey);
            check(!CastCooldown.executionHeld(carrierKey), "cancel releases the execution lock");
            check(CastCooldown.combinedRevision(playerId, 4L) > beforeLock + 1L,
                    "releasing the execution lock advances revision");
            check(CastCooldown.acquire(carrierKey), "execution lock can be acquired again");
            CastCooldown.setCooldownIgnored(true);
            check(CastCooldown.executionHeld(carrierKey), "cooldown waiver keeps the execution lock");
            check(CastCooldown.swordWindow(playerId, 0, 52).equals(CooldownSnapshot.INACTIVE),
                    "waived short gap is inactive");
            check(!CastCooldown.rememberSword(playerId, 1, 52, 3_000L, 80), "waiver does not record a new short mark");
            long waived = CastCooldown.combinedRevision(playerId, 4L);
            CastCooldown.setCooldownIgnored(true);
            same(waived, CastCooldown.combinedRevision(playerId, 4L), "unchanged waiver stays quiet");
            CastCooldown.setCooldownIgnored(false);
            check(CastCooldown.combinedRevision(playerId, 4L) > waived, "restoring cooldown checks advances revision");
            check(CastCooldown.executionHeld(carrierKey), "restoring cooldown checks does not drop the execution lock");
            long storedRevision = IndependentCooldownStore.revision(stored);
            long beforeReserve = CastCooldown.combinedRevision(playerId, storedRevision);
            check(IndependentCooldownStore.reserve(stored, "fire_nether_gloom", castId, 0L),
                    "reservation sample is accepted");
            check(IndependentCooldownStore.reserve(stored, "fire_nether_gloom", castId, 0L),
                    "same cast can reuse its reservation");
            long beforeRelease = CastCooldown.combinedRevision(playerId, storedRevision);
            same(beforeReserve + 1, beforeRelease, "reservation signals only on first acquisition");
            check(IndependentCooldownStore.release(stored, castId), "reservation release is counted");
            check(CastCooldown.combinedRevision(playerId, IndependentCooldownStore.revision(stored)) > beforeRelease,
                    "releasing a reservation advances runtime revision");
            same(storedRevision, IndependentCooldownStore.revision(stored),
                    "reservation release does not rewrite stored revision");
            check(!IndependentCooldownStore.release(stored, castId),
                    "unknown reservation release is a no-op");
            same(beforeRelease + 1, CastCooldown.combinedRevision(playerId, storedRevision),
                    "duplicate cancellation does not send an update");
            UUID spectator = UUID.randomUUID();
            long spectatorRevision = CastCooldown.combinedRevision(spectator, 0L);
            String staffKey = CastCooldown.staffLockKey(playerId, UUID.randomUUID());
            check(CastCooldown.acquire(staffKey), "staff execution starts");
            same(beforeRelease + 2, CastCooldown.combinedRevision(playerId, storedRevision), "holder sees staff lock");
            CastCooldown.release(staffKey);
            same(beforeRelease + 3, CastCooldown.combinedRevision(playerId, storedRevision), "holder sees cancellation");
            same(spectatorRevision, CastCooldown.combinedRevision(spectator, 0L), "staff lock stays player-local");
        } finally {
            CastCooldown.setCooldownIgnored(false);
            CastCooldown.release("sword:" + playerId + ":0");
            IndependentCooldownStore.clearAll();
        }
    }

    private static void sessionReset() throws Exception {
        CastCooldown.setCooldownIgnored(false);
        IndependentCooldownStore.clearAll();
        IndependentCooldownStore.CooldownOwner offlineOwner = owner("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
        IndependentCooldownStore.CooldownOwner serverPlayer = IndependentCooldownStore.CooldownOwner.onServer(
                UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc"), new CompoundTag(), "live-server-a");
        IndependentCooldownStore.CooldownOwner serverPartner = IndependentCooldownStore.CooldownOwner.onServer(
                UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd"), new CompoundTag(), "live-server-a");
        IndependentCooldownStore.CooldownOwner otherServer = IndependentCooldownStore.CooldownOwner.onServer(
                UUID.fromString("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee"), new CompoundTag(), "live-server-b");
        int beforeReads = IndependentCooldownStore.reservationTables();
        IndependentCooldownStore.remaining(offlineOwner, "fire_nether_gloom", 0L);
        IndependentCooldownStore.reserved(offlineOwner, "fire_nether_gloom");
        IndependentCooldownStore.active(offlineOwner, 0L);
        IndependentCooldownStore.revision(offlineOwner);
        IndependentCooldownStore.release(offlineOwner, UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff"));
        IndependentCooldownStore.clearOwner(offlineOwner);
        same(beforeReads, IndependentCooldownStore.reservationTables(),
                "reading cooldowns does not create reservation tables");
        UUID castId = UUID.fromString("12121212-1212-1212-1212-121212121212");
        check(IndependentCooldownStore.reserve(offlineOwner, "fire_nether_gloom", castId, 0L),
                "offline reservation is stored");
        check(IndependentCooldownStore.reserve(serverPlayer, "fire_nether_gloom", castId, 0L),
                "live server reservation is stored");
        check(IndependentCooldownStore.reserve(serverPartner, "fire_nether_gloom", UUID.randomUUID(), 0L),
                "same server can track another player");
        check(IndependentCooldownStore.reserve(otherServer, "fire_nether_gloom", castId, 0L),
                "other server reservation is stored");
        IndependentCooldownStore.clearServer(null);
        check(IndependentCooldownStore.reserved(offlineOwner, "fire_nether_gloom"),
                "null server clear leaves offline player tokens");
        check(IndependentCooldownStore.reserved(serverPlayer, "fire_nether_gloom"),
                "null server clear leaves live server tokens");
        IndependentCooldownStore.clearOwner(serverPlayer);
        check(!IndependentCooldownStore.reserved(serverPlayer, "fire_nether_gloom"),
                "disconnect releases the departing player's reservation");
        check(IndependentCooldownStore.reserved(serverPartner, "fire_nether_gloom"),
                "disconnect leaves a different player on the same server alone");
        check(IndependentCooldownStore.reserve(serverPlayer, "fire_nether_gloom", castId, 0L),
                "reconnected player can reserve without a stale lock");
        IndependentCooldownStore.clearServerToken("live-server-a");
        check(!IndependentCooldownStore.reserved(serverPlayer, "fire_nether_gloom"),
                "stopping one server clears its token");
        check(!IndependentCooldownStore.reserved(serverPartner, "fire_nether_gloom"),
                "stopping one server clears every player on it");
        check(IndependentCooldownStore.reserved(otherServer, "fire_nether_gloom"),
                "another server token stays reserved");
        check(IndependentCooldownStore.reserved(offlineOwner, "fire_nether_gloom"),
                "offline token survives another server stop");
        IndependentCooldownStore.clearOwner(offlineOwner);
        check(!IndependentCooldownStore.reserved(offlineOwner, "fire_nether_gloom"),
                "logout clears only that offline player");
        check(IndependentCooldownStore.reserved(otherServer, "fire_nether_gloom"),
                "logout does not clear another server");
        CastCooldown.beginSession();
        check(!IndependentCooldownStore.reserved(otherServer, "fire_nether_gloom"),
                "session start clears remaining reservations");
        check(IndependentCooldownStore.reserve(offlineOwner, "fire_nether_gloom", castId, 0L),
                "offline reservation can be stored again");
        check(IndependentCooldownStore.reserve(serverPlayer, "fire_nether_gloom", castId, 0L),
                "live reservation can be stored again");
        CastCooldown.endSession();
        check(!IndependentCooldownStore.reserved(offlineOwner, "fire_nether_gloom"),
                "session end clears offline reservations");
        check(!IndependentCooldownStore.reserved(serverPlayer, "fire_nether_gloom"),
                "session end clears live reservations");
        check(IndependentCooldownEvents.class.getDeclaredMethod("serverStopping",
                Class.forName("net.minecraftforge.event.server.ServerStoppingEvent")) != null,
                "shutdown listens on the real server event");
        check(IndependentCooldownEvents.class.getDeclaredMethod("loggedOut",
                Class.forName("net.minecraftforge.event.entity.player.PlayerEvent$PlayerLoggedOutEvent")) != null,
                "logout listens on the player disconnect event");
        same(0, IndependentCooldownStore.reservationTables(), "session end leaves no reservation tables");
    }

    private static IndependentCooldownRules.ProjectedStep step(int assemblySlot, String techniqueId) {
        IndependentCooldownRules.HostRef host = host(assemblySlot, techniqueId);
        return new IndependentCooldownRules.ProjectedStep(List.of(assemblySlot), List.of(host));
    }

    private static IndependentCooldownRules.HostRef host(int assemblySlot, String techniqueId) {
        return new IndependentCooldownRules.HostRef(techniqueId, assemblySlot, assemblySlot);
    }

    private static void window(long startTick, long readyTick, CooldownSnapshot.Window actual, String label) {
        check(actual != null && actual.startTick() == startTick && actual.readyTick() == readyTick,
                label + " expected " + startTick + ".." + readyTick
                        + " actual " + (actual == null ? "null" : actual.startTick() + ".." + actual.readyTick()));
    }

    private static IndependentCooldownStore.CooldownOwner owner(String identifier) {
        return new IndependentCooldownStore.CooldownOwner(UUID.fromString(identifier), new CompoundTag(), null);
    }

    private static Skill chain(Technique... techniques) {
        return new Skill("check", SkillType.MAGIC, List.of(techniques),
                java.util.Collections.nCopies(techniques.length, ShuAttribute.NONE));
    }

    private static void copy(CompoundTag from, CompoundTag target, String key) {
        if (from.contains(key)) {
            target.put(key, from.get(key).copy());
        }
    }

    private static void same(long expected, long actual, String label) {
        check(expected == actual, label + " expected " + expected + " actual " + actual);
    }

    private static void check(boolean passed, String label) {
        assertions++;
        if (!passed) {
            failures++;
            System.out.println("FAIL " + label);
        }
    }
}
