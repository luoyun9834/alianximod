package com.bslx.XueXiMod.status.wood.peach;

import com.bslx.XueXiMod.status.wood.resource.FlowerKind;
import com.bslx.XueXiMod.status.wood.resource.FragmentTake;
import com.bslx.XueXiMod.status.wood.resource.GroundConsumeReceipt;
import com.bslx.XueXiMod.status.wood.resource.GroundFragmentView;
import com.bslx.XueXiMod.status.wood.resource.GroundQueryResult;
import com.bslx.XueXiMod.status.wood.resource.ResourceOrigin;
import com.bslx.XueXiMod.status.wood.resource.WoodResourceService;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 桃花落英的本人、种类和范围预检。取走后放弃该份岁华，不在这里结算伤害。 */
public final class PeachPetalTake {
    public record TakenLot(int pieces, Vec3 position, boolean enhanced) {
    }

    public record TakenFragment(UUID fragmentId, int pieces, int lotIndex, int intervalLow, int intervalHigh,
                                int capacityUnits, Vec3 position, Vec3 normal, double supportHalfAcross,
                                double supportHalfAlong, boolean layoutKnown, boolean enhanced, UUID layoutRootId) {
    }

    private PeachPetalTake() {
    }

    public static List<TakenLot> take(ServerPlayer player, Vec3 center, double radius,
                                      int minimum, int maximum, boolean preferLongest) {
        return takeDetailed(player, center, radius, minimum, maximum, preferLongest).stream()
                .map(fragment -> new TakenLot(fragment.pieces(), fragment.position(), fragment.enhanced()))
                .toList();
    }

    public static List<TakenFragment> takeDetailed(ServerPlayer player, Vec3 center, double radius,
                                                   int minimum, int maximum, boolean preferLongest) {
        return takeDetailed(player, center, radius, minimum, maximum, preferLongest, null);
    }

    public static List<TakenLot> takeLane(ServerPlayer player, Vec3 origin, Vec3 facing, double reach,
                                          double halfWidth, int minimum, int maximum, boolean preferLongest) {
        return takeDetailed(player, origin, reach, minimum, maximum, preferLongest,
                new Lane(origin, facing, reach, halfWidth)).stream()
                .map(fragment -> new TakenLot(fragment.pieces(), fragment.position(), fragment.enhanced()))
                .toList();
    }

    private static List<TakenFragment> takeDetailed(ServerPlayer player, Vec3 center, double radius,
                                                   int minimum, int maximum, boolean preferLongest, Lane lane) {
        if (!(player.level() instanceof ServerLevel level) || center == null
                || minimum <= 0 || maximum < minimum || !Double.isFinite(radius) || radius <= 0.0d) {
            return List.of();
        }
        List<GroundFragmentView> owned = WoodResourceService.livingFragments(level.getServer(), player.getUUID(), FlowerKind.PEACH);
        if (owned == null) {
            return List.of();
        }
        long now = level.getGameTime();
        double radiusSquared = radius * radius;
        List<GroundFragmentView> candidates = new ArrayList<>();
        for (GroundFragmentView view : owned) {
            if (view.length() <= 0 || view.expireGameTime() <= now || !level.dimension().location().toString().equals(view.dimensionId())) {
                continue;
            }
            if (!level.hasChunkAt(net.minecraft.core.BlockPos.containing(view.coordX(), view.coordY(), view.coordZ()))) {
                continue;
            }
            if (PeachPetalPublish.landing(level, new Vec3(view.coordX(), view.coordY(), view.coordZ()), null) == null) {
                continue;
            }
            Vec3 position = new Vec3(view.coordX(), view.coordY(), view.coordZ());
            if (lane == null) {
                if (position.distanceToSqr(center) > radiusSquared) {
                    continue;
                }
            } else if (!lane.contains(position)) {
                continue;
            }
            candidates.add(view);
        }
        if (candidates.size() < minimum) {
            return List.of();
        }
        Comparator<GroundFragmentView> order = preferLongest
                ? Comparator.comparingLong(GroundFragmentView::expireGameTime).reversed()
                .thenComparing(GroundFragmentView::coordX)
                .thenComparing(GroundFragmentView::coordZ)
                : Comparator.comparingDouble((GroundFragmentView view) -> distance(view, center))
                .thenComparing(GroundFragmentView::coordX);
        candidates.sort(order);
        int taken = Math.min(maximum, candidates.size());
        List<FragmentTake> takes = new ArrayList<>();
        List<GroundFragmentView> chosen = new ArrayList<>();
        for (int index = 0; index < taken; index++) {
            GroundFragmentView view = candidates.get(index);
            takes.add(new FragmentTake(view.fragmentId(), view.revision(), view.length()));
            chosen.add(view);
        }
        Map<UUID, PeachBranchRuntime.PublishedVisual> visuals = new HashMap<>();
        for (GroundFragmentView view : chosen) {
            visuals.put(view.fragmentId(), PeachBranchRuntime.visual(view.fragmentId()));
        }
        Optional<GroundConsumeReceipt> receipt = WoodResourceService.consumePrepared(player, takes, preview -> true);
        if (receipt.isEmpty()) {
            return List.of();
        }
        List<TakenFragment> result = new ArrayList<>();
        for (GroundFragmentView view : chosen) {
            PeachBranchRuntime.PublishedVisual visual = visuals.get(view.fragmentId());
            Vec3 position = new Vec3(view.coordX(), view.coordY(), view.coordZ());
            Vec3 normal = visual == null ? new Vec3(0.0d, 1.0d, 0.0d) : visual.normal();
            result.add(new TakenFragment(view.fragmentId(), Math.max(1, view.petalPieces()),
                    visual == null ? Math.max(0, view.lowInclusive()) : visual.lotIndex(),
                    view.lowInclusive(), view.highExclusive(), view.effectiveUnits(), position, normal,
                    visual == null ? 0.0d : visual.halfAcross(), visual == null ? 0.0d : visual.halfAlong(),
                    visual != null, view.origin() == ResourceOrigin.ENHANCED,
                    visual == null ? null : visual.rootId()));
        }
        return result;
    }

    public static int pieces(List<TakenLot> lots) {
        int total = 0;
        for (TakenLot lot : lots) {
            total += Math.max(0, lot.pieces());
        }
        return total;
    }

    private static double distance(GroundFragmentView view, Vec3 center) {
        double deltaX = view.coordX() - center.x;
        double deltaY = view.coordY() - center.y;
        double deltaZ = view.coordZ() - center.z;
        return deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ;
    }

    private record Lane(Vec3 origin, Vec3 facing, double reach, double halfWidth) {
        private boolean contains(Vec3 position) {
            Vec3 side = PeachCastSupport.sideways(facing);
            Vec3 relative = position.subtract(origin);
            double ahead = relative.dot(facing);
            double across = relative.dot(side);
            return ahead >= -0.2d && ahead <= reach + 0.2d && Math.abs(across) <= halfWidth + 0.2d;
        }
    }
}
