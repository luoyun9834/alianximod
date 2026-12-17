package com.bslx.XueXiMod.worldinteraction;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 金土世界交互的纯判断。这里不读取世界，供离线断言直接调用。
 */
public final class MetalEarthRules {
    public static final int RIDGE_TICKS = 120;
    public static final int COMPACT_TICKS = 240;

    public enum FaceEdge {
        UP,
        DOWN,
        LEFT,
        RIGHT,
        INWARD
    }

    public enum Material {
        WALL,
        ORE,
        CONTAINER,
        MACHINE,
        UNKNOWN,
        FLUID,
        BLOCK_ENTITY,
        CONFLICT
    }

    public record Vein(boolean registered, boolean conflicted, String family) {
        public static Vein none() {
            return new Vein(false, false, "");
        }

        public static Vein one(String family) {
            return new Vein(true, false, family);
        }

        public static Vein conflict() {
            return new Vein(false, true, "");
        }
    }

    public record Echo(
            boolean reported,
            boolean exhausted,
            boolean up,
            boolean down,
            boolean left,
            boolean right,
            boolean inward) {
        public static Echo silent() {
            return new Echo(false, false, false, false, false, false, false);
        }
    }

    public record Guard(boolean enabled, boolean usable, List<Boolean> admitted) {
        public int count() {
            int total = 0;
            for (boolean value : admitted) {
                if (value) {
                    total++;
                }
            }
            return total;
        }
    }

    public record Ridge(boolean created, boolean compacted, boolean permanent, int ticks, List<String> cells) {
    }

    public enum RidgeAct {
        EXIT,
        CREATE,
        COMPACT,
        REFUSE
    }

    /** 出手时冻结的护脉意图。旧存档缺字段为未知，不能当成未选护脉。 */
    public enum PreserveIntent {
        OFF,
        ON,
        UNKNOWN
    }

    /**
     * 陨岩放置事件之后的处理。未加载或状态已经不是本次放下的原样时不动方块；
     * 取消、失权、失去承托或占位不安全，且仍是自己的状态、区块仍已加载，才撤回。
     */
    public enum PlaceVerdict {
        KEEP,
        ROLLBACK,
        LEAVE
    }

    /** 一格崩地候选。STOP 表示主人已不可改，后续候选也不再破坏。 */
    public enum BreakStep {
        SKIP,
        BREAK,
        STOP
    }

    /** 陨岩选址时的主人状态。离线、死亡、换维都不可用，冒险或旁观是受限。 */
    public enum PlaceOwner {
        READY,
        UNAVAILABLE,
        RESTRICTED
    }

    /** 一格选址。主人失效就停止，单格不合适只跳过。 */
    public enum SiteStep {
        WRITE,
        SKIP,
        STOP_UNAVAILABLE,
        STOP_RESTRICTED
    }

    public enum SiteStop {
        PLACED,
        NO_SITE,
        OWNER_UNAVAILABLE,
        OWNER_RESTRICTED
    }

    public record OwnerView(boolean online, boolean sameDimension, boolean canMutate) {
    }

    /** 一格候选在三个时点看到的主人和落点。 */
    public record SiteView(
            OwnerView atStart,
            boolean reachable,
            boolean permitted,
            boolean legalEmpty,
            OwnerView beforeWrite,
            OwnerView afterEvent,
            boolean stillOwn,
            boolean cancelled) {
        public static SiteView ready() {
            OwnerView owner = new OwnerView(true, true, true);
            return new SiteView(owner, true, true, true, owner, owner, true, false);
        }

        public SiteView occupied() {
            return new SiteView(atStart, reachable, permitted, false, beforeWrite, afterEvent, stillOwn, cancelled);
        }

        public SiteView denied() {
            return new SiteView(atStart, reachable, false, legalEmpty, beforeWrite, afterEvent, stillOwn, cancelled);
        }

        public SiteView start(OwnerView owner) {
            return new SiteView(owner, reachable, permitted, legalEmpty, beforeWrite, afterEvent, stillOwn, cancelled);
        }

        public SiteView before(OwnerView owner) {
            return new SiteView(atStart, reachable, permitted, legalEmpty, owner, afterEvent, stillOwn, cancelled);
        }

        public SiteView after(OwnerView owner, boolean ownState) {
            return new SiteView(atStart, reachable, permitted, legalEmpty, beforeWrite, owner, ownState, cancelled);
        }

        public SiteView markCancelled() {
            return new SiteView(atStart, reachable, permitted, legalEmpty, beforeWrite, afterEvent, stillOwn, true);
        }
    }

    public record SiteWalk(SiteStop result, int writes, int examined) {
    }

    /** 一次落地要不要崩地、安放或留下会改地的残骸。 */
    public record MeteorLanding(boolean breaks, boolean places, boolean delayedWreckage, boolean laterBreak) {
    }

    /** 从存档读回的旧残骸。缺字段仍保留，但不新放行破坏。 */
    public record LoadedRemnant(boolean keep, boolean mayBreak, boolean mayPlace, PreserveIntent preserve) {
    }

    /**
     * 一格临时土垄的成员账。只记这一格已经贡献过的成员，满额后拒绝新的续命。
     */
    public static final class RidgeLedger {
        public static final int LIMIT = 32;
        private final String[] members = new String[LIMIT];
        private int used;
        private boolean placed;
        private boolean compacted;
        private String owner = "";
        private long expiresAt;

        public boolean placed() {
            return placed;
        }

        public boolean compacted() {
            return compacted;
        }

        public long expiresAt() {
            return expiresAt;
        }

        public String owner() {
            return owner;
        }

        public boolean contains(String member) {
            if (member == null) {
                return false;
            }
            for (int index = 0; index < used; index++) {
                if (member.equals(members[index])) {
                    return true;
                }
            }
            return false;
        }

        public boolean live(long now) {
            return placed && now < expiresAt;
        }

        public boolean create(String owner, String member, long now, int lifeTicks) {
            if (placed || !openFor(member)) {
                return false;
            }
            this.owner = owner == null ? "" : owner;
            this.expiresAt = now + Math.max(1, lifeTicks);
            this.compacted = false;
            this.placed = true;
            members[used++] = member;
            return true;
        }

        public boolean compact(String owner, String member, long now, int lifeTicks,
                               boolean placeable, boolean temporary) {
            if (!placed || !temporary || !placeable || now >= expiresAt) {
                return false;
            }
            if (owner == null || !owner.equals(this.owner) || !openFor(member)) {
                return false;
            }
            long requested = now + Math.max(1, lifeTicks);
            if (requested > expiresAt) {
                expiresAt = requested;
            }
            compacted = true;
            members[used++] = member;
            return true;
        }

        public RidgeAct offer(String owner, String member, String face, boolean ground, boolean temporary,
                              boolean ridgeSelected, boolean compactSelected, long now,
                              int ridgeTicks, int compactTicks) {
            if (!topFace(face)) {
                return RidgeAct.EXIT;
            }
            if (!placed) {
                if (!temporary || !ridgeSelected || !ground) {
                    return RidgeAct.REFUSE;
                }
                return create(owner, member, now, ridgeTicks) ? RidgeAct.CREATE : RidgeAct.REFUSE;
            }
            if (!compactSelected) {
                return RidgeAct.REFUSE;
            }
            return compact(owner, member, now, compactTicks, ground, temporary)
                    ? RidgeAct.COMPACT : RidgeAct.REFUSE;
        }

        private boolean openFor(String member) {
            return member != null && !member.isBlank() && used < LIMIT && !contains(member);
        }
    }

    /**
     * 听脉名额。探测读取和正式结论分开，普通石头不写入玩家冷却。
     */
    public static final class EchoBudget {
        public static final int DECISION_LIMIT = 8;
        public static final int SAMPLE_LIMIT = 56;
        public static final int READ_LIMIT = 7;
        private long tick = Long.MIN_VALUE;
        private int probes;
        private int decisions;
        private int samples;
        private int readSamples;
        private final Map<String, Long> readyAt = new HashMap<>();

        public void clear() {
            tick = Long.MIN_VALUE;
            probes = 0;
            decisions = 0;
            samples = 0;
            readSamples = 0;
            readyAt.clear();
        }

        public boolean cooling(String player, long now) {
            roll(now);
            Long ready = readyAt.get(player);
            return ready != null && now < ready;
        }

        public boolean beginProbe(long now) {
            roll(now);
            if (probes >= DECISION_LIMIT) {
                return false;
            }
            probes++;
            readSamples = 0;
            return true;
        }

        public boolean sample() {
            if (samples >= SAMPLE_LIMIT || readSamples >= READ_LIMIT) {
                return false;
            }
            samples++;
            readSamples++;
            return true;
        }

        public boolean commit(String player, long now, int interval) {
            roll(now);
            if (decisions >= DECISION_LIMIT) {
                return false;
            }
            decisions++;
            readyAt.put(player, now + Math.max(1, interval));
            return true;
        }

        private void roll(long now) {
            if (tick == now) {
                return;
            }
            tick = now;
            probes = 0;
            decisions = 0;
            samples = 0;
            readSamples = 0;
            readyAt.entrySet().removeIf(entry -> entry.getValue() <= now);
        }
    }

    private MetalEarthRules() {
    }

    public static Map<String, Vein> families(Map<String, List<String>> membership) {
        Map<String, Vein> result = new HashMap<>();
        if (membership == null) {
            return result;
        }
        for (Map.Entry<String, List<String>> entry : membership.entrySet()) {
            Set<String> names = new HashSet<>();
            if (entry.getValue() != null) {
                for (String name : entry.getValue()) {
                    if (name != null && !name.isBlank()) {
                        names.add(name);
                    }
                }
            }
            if (names.size() == 1) {
                result.put(entry.getKey(), Vein.one(names.iterator().next()));
            } else if (names.size() > 1) {
                result.put(entry.getKey(), Vein.conflict());
            }
        }
        return Map.copyOf(result);
    }

    public static boolean usable(Vein vein) {
        return vein != null && vein.registered() && !vein.conflicted();
    }

    public static Echo echo(
            boolean manual,
            boolean visibleOreFace,
            boolean outsideOpen,
            boolean admitted,
            boolean readable,
            Vein struck,
            Map<FaceEdge, Vein> neighbors) {
        if (!manual || !visibleOreFace || !outsideOpen || !admitted || !readable || !usable(struck)) {
            return Echo.silent();
        }
        boolean[] marks = new boolean[FaceEdge.values().length];
        for (FaceEdge edge : FaceEdge.values()) {
            Vein neighbor = neighbors == null ? null : neighbors.get(edge);
            if (neighbor != null && neighbor.conflicted()) {
                return Echo.silent();
            }
            marks[edge.ordinal()] = usable(neighbor) && struck.family().equals(neighbor.family());
        }
        boolean any = false;
        for (boolean mark : marks) {
            any |= mark;
        }
        if (!any) {
            return new Echo(true, true, false, false, false, false, false);
        }
        return new Echo(true, false,
                marks[FaceEdge.UP.ordinal()],
                marks[FaceEdge.DOWN.ordinal()],
                marks[FaceEdge.LEFT.ordinal()],
                marks[FaceEdge.RIGHT.ordinal()],
                marks[FaceEdge.INWARD.ordinal()]);
    }

    public static Guard guard(boolean enabled, boolean listsUsable, List<Material> materials) {
        List<Material> source = materials == null ? List.of() : materials;
        if (!enabled) {
            return new Guard(false, listsUsable, source.stream().map(ignored -> true).toList());
        }
        if (!listsUsable) {
            return new Guard(true, false, source.stream().map(ignored -> false).toList());
        }
        ArrayList<Boolean> admitted = new ArrayList<>();
        for (Material material : source) {
            admitted.add(material == Material.WALL);
        }
        return new Guard(true, true, List.copyOf(admitted));
    }

    public static Ridge ridge(
            boolean directEntityHit,
            boolean ridgeSelected,
            boolean compactSelected,
            boolean temporaryAllowed,
            List<String> cells,
            List<Boolean> occupied) {
        if (directEntityHit || !temporaryAllowed || cells == null || cells.isEmpty()) {
            return new Ridge(false, false, false, 0, List.of());
        }
        boolean blocked = occupied != null && occupied.stream().anyMatch(Boolean::booleanValue);
        if (ridgeSelected && !blocked) {
            return new Ridge(true, false, false, RIDGE_TICKS, List.copyOf(cells));
        }
        if (compactSelected) {
            return new Ridge(false, true, false, COMPACT_TICKS, List.copyOf(cells));
        }
        return new Ridge(false, false, false, 0, List.of());
    }

    public static boolean chargeFormal(boolean exposed, boolean readable, boolean uniqueFamily) {
        return exposed && readable && uniqueFamily;
    }

    public static boolean acceptServerTags(boolean serverDataLoad, boolean tableEmpty, boolean previousReady) {
        if (!serverDataLoad) {
            return previousReady;
        }
        return !tableEmpty;
    }

    public static boolean mayBreak(boolean rulesAllow) {
        return rulesAllow;
    }

    public static boolean stillBreakable(boolean rulesAllow, boolean permitted, boolean sameState, boolean eventCancelled) {
        return mayBreak(rulesAllow) && permitted && sameState && !eventCancelled;
    }

    public static boolean sameRidgeCell(int x, int y, int z, int otherX, int otherY, int otherZ) {
        return x == otherX && y == otherY && z == otherZ;
    }

    public static boolean mayPlaceRidge(boolean loaded, boolean permitted, boolean air,
                                        boolean livingInside, boolean foreignRidge) {
        return loaded && permitted && air && !livingInside && !foreignRidge;
    }

    public static int spawnTicks(boolean compactSelected) {
        return RIDGE_TICKS;
    }

    public static boolean compactExisting(boolean compactSelected, boolean temporaryAllowed, boolean alreadyPresent) {
        return compactSelected && temporaryAllowed && alreadyPresent;
    }

    public static boolean shouldDiscard(boolean tracked, boolean alreadyRemoved, boolean levelAlive) {
        return tracked && !alreadyRemoved && levelAlive;
    }

    public static List<String> ridgeCells(String support, String forward) {
        String side = switch (forward) {
            case "north" -> "west";
            case "south" -> "east";
            case "west" -> "south";
            case "east" -> "north";
            default -> "";
        };
        if (side.isEmpty()) {
            return List.of();
        }
        String center = support + "/" + forward;
        return List.of(center + "/" + opposite(side), center, center + "/" + side);
    }

    public static int extend(int currentRemaining, int requested, boolean sameOwner, boolean sameTemporary) {
        if (!sameOwner || !sameTemporary) {
            return currentRemaining;
        }
        return Math.max(currentRemaining, requested);
    }

    public static boolean echoActor(boolean alive, boolean connected, boolean sameDimension, boolean valid) {
        return alive && connected && sameDimension && valid;
    }

    public static boolean cellReadable(boolean loaded, boolean inBounds, boolean permitted) {
        return loaded && inBounds && permitted;
    }

    public static boolean countOutsideRead(boolean probed, boolean sampled) {
        return probed && sampled;
    }

    public static int listenSamples(boolean outsideRead, boolean struckRead, int otherNeighbors) {
        return (outsideRead ? 1 : 0) + (struckRead ? 1 : 0) + Math.max(0, otherNeighbors);
    }

    public static boolean sameFamilyLink(boolean knownEmpty, boolean registered, boolean conflicted,
                                         String struckFamily, String neighborFamily) {
        if (knownEmpty || !registered || conflicted || struckFamily == null || struckFamily.isBlank()) {
            return false;
        }
        return struckFamily.equals(neighborFamily);
    }

    public static boolean tagTableEmpty(boolean wallEmpty, boolean protectedEmpty) {
        return wallEmpty || protectedEmpty;
    }

    public static boolean sameDimensionOwner(boolean present, boolean sameDimension) {
        return present && sameDimension;
    }

    public static boolean confirmedBreak(boolean rulesAllow, boolean loaded, boolean permitted,
                                         boolean sameState, boolean sameBlock, boolean skips,
                                         boolean guardAdmits, boolean eventCancelled) {
        return stillBreakable(rulesAllow, permitted, sameState && sameBlock, eventCancelled)
                && loaded && !skips && guardAdmits;
    }

    public static boolean meteoriteOnEmpty(boolean legalAir) {
        return legalAir;
    }

    public static boolean mayShapeEarth(boolean sameDimension, boolean alive, boolean canBuild,
                                        boolean openMode, boolean realPlayer) {
        return sameDimension && alive && canBuild && openMode && realPlayer;
    }

    public static boolean mayRenewRidge(boolean actorOk, boolean loaded, boolean inBounds, boolean permitted) {
        return actorOk && loaded && inBounds && permitted;
    }

    public static boolean trackOnServer(boolean serverSide) {
        return serverSide;
    }

    public static boolean keepRidge(boolean temporaryAllowed, boolean loaded, boolean timeUp) {
        return temporaryAllowed && loaded && !timeUp;
    }

    /**
     * 承托消失、上方碰撞非空或有液体就失效。solid 表示非空碰撞，不是 isSolid。
     * 活物贴近不参与判断。
     */
    public static boolean ridgeInvalid(boolean supportHolds, boolean solid, boolean liquid, boolean livingNearby) {
        return !supportHolds || solid || liquid;
    }

    /** 与起垄相同，只把非空碰撞形状当占位。 */
    public static boolean collisionOccupied(boolean collisionEmpty) {
        return !collisionEmpty;
    }

    public static boolean ridgeSpaceInvalid(boolean supportHolds, boolean collisionEmpty, boolean liquid,
                                            boolean livingNearby) {
        return ridgeInvalid(supportHolds, collisionOccupied(collisionEmpty), liquid, livingNearby);
    }

    /** 已经失效的土垄不会因为承托恢复而复活。 */
    public static boolean retainRidge(boolean alive, boolean temporaryAllowed, boolean loaded, boolean timeUp,
                                      boolean supportHolds, boolean solid, boolean liquid, boolean livingNearby) {
        if (!alive) {
            return false;
        }
        return keepRidge(temporaryAllowed, loaded, timeUp)
                && !ridgeInvalid(supportHolds, solid, liquid, livingNearby);
    }

    public static boolean renewRidge(boolean actorOk, boolean loaded, boolean inBounds, boolean permitted,
                                     boolean supportHolds, boolean solid, boolean liquid, boolean livingNearby) {
        return mayRenewRidge(actorOk, loaded, inBounds, permitted)
                && !ridgeInvalid(supportHolds, solid, liquid, livingNearby);
    }

    /** 读不到格子时不把承托判成已经挖空。 */
    public static boolean dropRidgeOnRenew(boolean readable, boolean supportHolds, boolean solid, boolean liquid,
                                           boolean livingNearby) {
        return readable && ridgeInvalid(supportHolds, solid, liquid, livingNearby);
    }

    public static boolean serverOnly(boolean clientSide) {
        return !clientSide;
    }

    public static boolean acceptRidgeHost(boolean clientSideEntity) {
        return !clientSideEntity;
    }

    public static PlaceVerdict afterMeteoritePlace(boolean loaded, boolean stillOwnState, boolean cancelled,
                                                   boolean landingOk, boolean supportOk, boolean ownerOnlineSameDim,
                                                   boolean ownerCanMutate, boolean territoryOk, boolean occupancySafe) {
        if (!loaded || !stillOwnState) {
            return PlaceVerdict.LEAVE;
        }
        boolean failed = cancelled
                || !landingOk
                || !supportOk
                || !ownerOnlineSameDim
                || !ownerCanMutate
                || !territoryOk
                || !occupancySafe;
        return failed ? PlaceVerdict.ROLLBACK : PlaceVerdict.KEEP;
    }

    public static PlaceOwner placeOwner(boolean online, boolean sameDimension, boolean canMutate) {
        if (!sameDimensionOwner(online, sameDimension)) {
            return PlaceOwner.UNAVAILABLE;
        }
        if (!canMutate) {
            return PlaceOwner.RESTRICTED;
        }
        return PlaceOwner.READY;
    }

    public static SiteStep beforeWrite(PlaceOwner owner) {
        if (owner == PlaceOwner.RESTRICTED) {
            return SiteStep.STOP_RESTRICTED;
        }
        if (owner != PlaceOwner.READY) {
            return SiteStep.STOP_UNAVAILABLE;
        }
        return SiteStep.WRITE;
    }

    /** 先看主人。主人仍可改地时，某一格没权限或不是空位只跳过。 */
    public static SiteStep beginSite(PlaceOwner owner, boolean reachable, boolean permitted, boolean legalEmpty) {
        SiteStep gate = beforeWrite(owner);
        if (gate != SiteStep.WRITE) {
            return gate;
        }
        if (!reachable || !permitted || !legalEmpty) {
            return SiteStep.SKIP;
        }
        return SiteStep.WRITE;
    }

    public static SiteStep afterWrite(PlaceOwner owner, PlaceVerdict verdict) {
        SiteStep gate = beforeWrite(owner);
        if (gate != SiteStep.WRITE) {
            return gate;
        }
        return verdict == PlaceVerdict.KEEP ? SiteStep.WRITE : SiteStep.SKIP;
    }

    /**
     * 按候选顺序决定写几次。主人在某一格失效后不再看后面的候选。
     */
    public static SiteWalk walkSites(List<SiteView> sites) {
        int writes = 0;
        int examined = 0;
        if (sites == null) {
            return new SiteWalk(SiteStop.NO_SITE, 0, 0);
        }
        for (SiteView site : sites) {
            examined++;
            if (site == null) {
                return new SiteWalk(SiteStop.OWNER_UNAVAILABLE, writes, examined);
            }
            SiteStep begin = beginSite(viewOwner(site.atStart()), site.reachable(), site.permitted(), site.legalEmpty());
            SiteStop stopped = siteStop(begin);
            if (stopped != null) {
                return new SiteWalk(stopped, writes, examined);
            }
            if (begin != SiteStep.WRITE) {
                continue;
            }
            SiteStep ready = beforeWrite(viewOwner(site.beforeWrite()));
            stopped = siteStop(ready);
            if (stopped != null) {
                return new SiteWalk(stopped, writes, examined);
            }
            writes++;
            OwnerView afterView = site.afterEvent();
            boolean online = afterView != null && afterView.online();
            boolean sameDimension = afterView != null && afterView.sameDimension();
            boolean canMutate = afterView != null && afterView.canMutate();
            PlaceVerdict verdict = afterMeteoritePlace(
                    true, site.stillOwn(), site.cancelled(), true, true,
                    online && sameDimension, canMutate, site.permitted(), true);
            SiteStep after = afterWrite(viewOwner(afterView), verdict);
            stopped = siteStop(after);
            if (stopped != null) {
                return new SiteWalk(stopped, writes, examined);
            }
            if (verdict == PlaceVerdict.KEEP) {
                return new SiteWalk(SiteStop.PLACED, writes, examined);
            }
        }
        return new SiteWalk(SiteStop.NO_SITE, writes, examined);
    }

    private static PlaceOwner viewOwner(OwnerView view) {
        if (view == null) {
            return PlaceOwner.UNAVAILABLE;
        }
        return placeOwner(view.online(), view.sameDimension(), view.canMutate());
    }

    private static SiteStop siteStop(SiteStep step) {
        if (step == SiteStep.STOP_UNAVAILABLE) {
            return SiteStop.OWNER_UNAVAILABLE;
        }
        if (step == SiteStep.STOP_RESTRICTED) {
            return SiteStop.OWNER_RESTRICTED;
        }
        return null;
    }

    public static BreakStep breakStep(boolean ownerSameDimension, boolean ownerCanMutate, boolean cellAdmitted) {
        if (!ownerSameDimension || !ownerCanMutate) {
            return BreakStep.STOP;
        }
        return cellAdmitted ? BreakStep.BREAK : BreakStep.SKIP;
    }

    public static boolean stopLaterCandidates(BreakStep step) {
        return step == null || step == BreakStep.STOP;
    }

    public static int applyBreaks(List<BreakStep> steps) {
        int broken = 0;
        if (steps == null) {
            return 0;
        }
        for (BreakStep step : steps) {
            if (stopLaterCandidates(step)) {
                break;
            }
            if (step == BreakStep.BREAK) {
                broken++;
            }
        }
        return broken;
    }

    public static boolean topFace(String face) {
        return "up".equals(face);
    }

    public static boolean groundHolds(boolean sturdy) {
        return sturdy;
    }

    public static boolean terrainAuthorized(boolean manualApi, boolean automatic, boolean cloneReplay,
                                            boolean confirmable) {
        return confirmable && manualApi && !automatic && !cloneReplay;
    }

    public static PreserveIntent freezePreserve(boolean casterPresent, boolean selected) {
        if (!casterPresent) {
            return PreserveIntent.UNKNOWN;
        }
        return selected ? PreserveIntent.ON : PreserveIntent.OFF;
    }

    public static PreserveIntent storedPreserve(boolean known, boolean selected) {
        if (!known) {
            return PreserveIntent.UNKNOWN;
        }
        return selected ? PreserveIntent.ON : PreserveIntent.OFF;
    }

    public static boolean mayAlterWorld(boolean authorized) {
        return authorized;
    }

    public static boolean mayBreakGround(boolean authorized, boolean breakRequested) {
        return authorized && breakRequested;
    }

    public static boolean mayPlaceMeteorite(boolean authorized) {
        return authorized;
    }

    public static boolean maySpawnAlteringWreckage(boolean authorized) {
        return authorized;
    }

    public static MeteorLanding landing(boolean authorized, boolean terrainImpact, boolean breakRequested,
                                        boolean breakMarked, boolean placed) {
        if (!mayAlterWorld(authorized)) {
            return new MeteorLanding(false, false, false, false);
        }
        if (!terrainImpact) {
            return new MeteorLanding(false, false, true, mayBreakGround(true, breakRequested));
        }
        boolean breaks = mayBreakGround(true, breakRequested);
        boolean later = !placed && mayBreakGround(true, breakRequested && !breakMarked);
        return new MeteorLanding(breaks, true, !placed, later);
    }

    public static boolean legacyKeepsRemnant(boolean manualPresent, boolean storedManual) {
        return !manualPresent || storedManual;
    }

    public static LoadedRemnant loadRemnant(boolean manualPresent, boolean storedManual, boolean preservePresent,
                                            boolean preserveKnown, boolean preserveSelected, boolean breakRequested) {
        boolean keep = legacyKeepsRemnant(manualPresent, storedManual);
        PreserveIntent preserve = preservePresent
                ? storedPreserve(preserveKnown, preserveSelected)
                : PreserveIntent.UNKNOWN;
        return new LoadedRemnant(keep, mayBreakGround(keep, breakRequested), mayPlaceMeteorite(keep), preserve);
    }

    public static boolean guardFilters(PreserveIntent intent) {
        return intent != PreserveIntent.OFF;
    }

    public static boolean guardAdmit(PreserveIntent intent, boolean listsUsable, Material material) {
        PreserveIntent frozen = intent == null ? PreserveIntent.UNKNOWN : intent;
        if (!guardFilters(frozen)) {
            return true;
        }
        return listsUsable && material == Material.WALL;
    }

    private static String opposite(String side) {
        return switch (side) {
            case "north" -> "south";
            case "south" -> "north";
            case "west" -> "east";
            case "east" -> "west";
            default -> "";
        };
    }
}
