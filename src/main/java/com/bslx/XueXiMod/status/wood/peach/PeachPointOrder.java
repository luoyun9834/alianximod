package com.bslx.XueXiMod.status.wood.peach;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** v3r6 的 12 个人形挂点和 10 套三枝。木桩 C0 不接入。 */
public final class PeachPointOrder {
    public static final String BODY = "body";
    public static final String LEFT_ARM = "leftArm";
    public static final String RIGHT_ARM = "rightArm";

    private static final long EFFECT_SALT = 0x7A0E5A31L;
    private static final Map<String, String> PARTS = parts();
    private static final List<String> COMBINATIONS = List.of(
            "A1,B1,C1",
            "A1,B4,C2",
            "A2,B2,C2",
            "A2,B1,C3",
            "A3,B3,C3",
            "A3,B1,C1",
            "A3,B4,C2",
            "A3,B4,C3",
            "A4,B2,C1",
            "A4,B4,C4");
    private static final Set<String> COMBINATION_SET = new LinkedHashSet<>(COMBINATIONS);

    private PeachPointOrder() {
    }

    public static boolean knownPoint(String pointId) {
        return pointId != null && PARTS.containsKey(pointId);
    }

    public static List<String> combinations() {
        return COMBINATIONS;
    }

    public static Set<String> standardParts() {
        return Set.of(BODY, LEFT_ARM, RIGHT_ARM);
    }

    /** 目标与本次灼灼桃花效果的稳定种子。不随刷新、转身或开花改变。 */
    public static long targetSeed(UUID targetId) {
        long bits = targetId == null ? 0x6d2b79f5L : targetId.getLeastSignificantBits();
        long mixed = (bits ^ EFFECT_SALT) & 0xffffffffL;
        return mixed == 0L ? 0x6d2b79f5L : mixed;
    }

    /**
     * 首次命中锁定一整套。同一种子和同一上一套得到同一结果。
     * 优先避开上一套以及相同首枝；缺部件或没有合法套时不选。
     */
    public static Draw open(long seed, String previous, Set<String> availableParts) {
        String blocked = legal(previous) ? previous : "";
        String blockedFirst = firstPoint(previous);
        List<String> preferred = new ArrayList<>();
        List<String> withoutExact = new ArrayList<>();
        for (String order : COMBINATIONS) {
            if (!partsPresent(order, availableParts)) {
                continue;
            }
            if (!blocked.isEmpty() && blocked.equals(order)) {
                continue;
            }
            withoutExact.add(order);
            if (!blockedFirst.isEmpty() && blockedFirst.equals(firstPoint(order))) {
                continue;
            }
            preferred.add(order);
        }
        List<String> options = preferred.isEmpty() ? withoutExact : preferred;
        long next = mix(seed);
        if (options.isEmpty()) {
            return new Draw(null, next);
        }
        int index = (int) ((next * (long) options.size()) >>> 32);
        return new Draw(options.get(index), next);
    }

    /** 已锁定组合的第 hitIndex 枝。非法组合、缺部件或槽位不对时返回 null。 */
    public static String step(String order, int hitIndex, Set<String> availableParts) {
        if (!legal(order) || hitIndex < 0 || hitIndex > 2 || !partsPresent(order, availableParts)) {
            return null;
        }
        String point = order.split(",", -1)[hitIndex];
        char expected = switch (hitIndex) {
            case 0 -> 'A';
            case 1 -> 'B';
            default -> 'C';
        };
        if (point.isEmpty() || point.charAt(0) != expected || !knownPoint(point)) {
            return null;
        }
        return point;
    }

    public static boolean legal(String order) {
        return order != null && COMBINATION_SET.contains(order);
    }

    private static boolean partsPresent(String order, Set<String> availableParts) {
        if (order == null || availableParts == null) {
            return false;
        }
        String[] points = order.split(",", -1);
        if (points.length != 3) {
            return false;
        }
        for (String point : points) {
            String part = PARTS.get(point);
            if (part == null || !availableParts.contains(part)) {
                return false;
            }
        }
        return true;
    }

    private static String firstPoint(String order) {
        if (order == null || order.isBlank()) {
            return "";
        }
        String first = order.split(",", -1)[0];
        return knownPoint(first) ? first : "";
    }

    private static long mix(long state) {
        long mixed = state & 0xffffffffL;
        if (mixed == 0L) {
            mixed = 0x6d2b79f5L;
        }
        mixed ^= (mixed << 13) & 0xffffffffL;
        mixed ^= mixed >>> 17;
        mixed ^= (mixed << 5) & 0xffffffffL;
        return mixed & 0xffffffffL;
    }

    private static Map<String, String> parts() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("A1", BODY);
        values.put("A2", BODY);
        values.put("A3", BODY);
        values.put("A4", LEFT_ARM);
        values.put("B1", RIGHT_ARM);
        values.put("B2", BODY);
        values.put("B3", BODY);
        values.put("B4", BODY);
        values.put("C1", BODY);
        values.put("C2", LEFT_ARM);
        values.put("C3", LEFT_ARM);
        values.put("C4", RIGHT_ARM);
        return Map.copyOf(values);
    }

    public record Draw(String order, long nextState) {
    }
}
