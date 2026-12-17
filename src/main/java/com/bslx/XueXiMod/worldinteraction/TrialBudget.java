package com.bslx.XueXiMod.worldinteraction;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 每刻 64 个联动名额。按稳定在线顺序均分，余数从轮换起点依次补 1，每人最多 8。
 */
public final class TrialBudget {
    public static final int SERVER_CAP = 64;
    public static final int PLAYER_CAP = 8;

    private TrialBudget() {
    }

    public static int[] grant(int players, int rotationStart) {
        if (players <= 0) {
            return new int[0];
        }
        int[] grants = new int[players];
        int base = Math.min(PLAYER_CAP, SERVER_CAP / players);
        for (int index = 0; index < players; index++) {
            grants[index] = base;
        }
        int remaining = SERVER_CAP - base * players;
        int cursor = Math.floorMod(rotationStart, players);
        int idle = 0;
        while (remaining > 0 && idle < players) {
            if (grants[cursor] < PLAYER_CAP) {
                grants[cursor]++;
                remaining--;
                idle = 0;
            } else {
                idle++;
            }
            cursor++;
            if (cursor == players) {
                cursor = 0;
            }
        }
        return grants;
    }

    public static int sum(int[] grants) {
        int total = 0;
        if (grants == null) {
            return 0;
        }
        for (int grant : grants) {
            total += grant;
        }
        return total;
    }

    public static int max(int[] grants) {
        int highest = 0;
        if (grants == null) {
            return 0;
        }
        for (int grant : grants) {
            highest = Math.max(highest, grant);
        }
        return highest;
    }

    public static long[] rotationTotals(int players) {
        long[] totals = new long[Math.max(0, players)];
        for (int start = 0; start < players; start++) {
            int[] grants = grant(players, start);
            for (int index = 0; index < players; index++) {
                totals[index] += grants[index];
            }
        }
        return totals;
    }

    public static int[] grant(List<UUID> stableOrder, int rotationStart) {
        return grant(stableOrder == null ? 0 : stableOrder.size(), rotationStart);
    }

    public static List<Integer> grantList(int players, int rotationStart) {
        int[] grants = grant(players, rotationStart);
        List<Integer> values = new ArrayList<>(grants.length);
        for (int grant : grants) {
            values.add(grant);
        }
        return values;
    }

    public enum Gate {
        CLOSED,
        BUDGET,
        DUPLICATE,
        QUERY
    }

    /** 先看开关和名额，名额不足时不再让去重改变结果。未知的服务端形态按共享世界保护。 */
    public static Gate gate(boolean open, int remaining, boolean duplicate) {
        if (!open) {
            return Gate.CLOSED;
        }
        if (remaining <= 0) {
            return Gate.BUDGET;
        }
        if (duplicate) {
            return Gate.DUPLICATE;
        }
        return Gate.QUERY;
    }

    public static boolean indexSide(String mode) {
        return "OBSERVE".equals(mode) || "TRIAL".equals(mode);
    }

    public static boolean sharedServer(Boolean dedicated, Boolean published) {
        if (dedicated == null || published == null) {
            return true;
        }
        return dedicated || published;
    }
}
