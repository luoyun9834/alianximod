package com.bslx.XueXiMod.worldinteraction;

import java.util.List;

/**
 * 水生木的 3×3 选岸。九格以北为起点，按行展开，中心是第 4 格。
 * 只有一格浅洼时，它必须正对中心。多格时四边各计本边三格，
 * 最多的一边必须唯一、至少两格，并且包含该边中点。
 * 选出的岸上三格不能再有浅洼，否则回到普通散布。
 */
public final class BankSelector {
    public static final int CELLS = 9;
    public static final int CENTER = 4;
    public static final List<String> ORDER = List.of("north", "east", "south", "west");

    private static final int[][] EDGES = {
            {0, 1, 2},
            {2, 5, 8},
            {6, 7, 8},
            {0, 3, 6}
    };
    private static final int[] MIDPOINTS = {1, 5, 7, 3};
    private static final int[][] SHORES = {
            {3, 4, 5},
            {1, 4, 7},
            {3, 4, 5},
            {1, 4, 7}
    };

    private BankSelector() {
    }

    public static String select(boolean[] shallow) {
        if (shallow == null || shallow.length != CELLS) {
            return null;
        }
        int wet = 0;
        int only = -1;
        for (int cell = 0; cell < CELLS; cell++) {
            if (shallow[cell]) {
                wet++;
                only = cell;
            }
        }
        if (wet == 1) {
            String single = cardinalOf(only);
            if (single == null || !dry(shallow, SHORES[ORDER.indexOf(single)])) {
                return null;
            }
            return single;
        }
        if (wet < 2) {
            return null;
        }
        int best = -1;
        int bestCount = -1;
        boolean tied = false;
        for (int edge = 0; edge < EDGES.length; edge++) {
            int count = count(shallow, EDGES[edge]);
            if (count > bestCount) {
                bestCount = count;
                best = edge;
                tied = false;
            } else if (count == bestCount) {
                tied = true;
            }
        }
        if (tied || best < 0 || bestCount < 2 || !shallow[MIDPOINTS[best]] || !dry(shallow, SHORES[best])) {
            return null;
        }
        return ORDER.get(best);
    }

    public static int countSelections(boolean legalPlacement) {
        int selected = 0;
        boolean[] cells = new boolean[CELLS];
        for (int mask = 0; mask < (1 << CELLS); mask++) {
            for (int cell = 0; cell < CELLS; cell++) {
                cells[cell] = (mask & (1 << cell)) != 0;
            }
            if (select(cells) != null && legalPlacement) {
                selected++;
            }
        }
        return selected;
    }

    /** 九格里有任何一格不能确认时，整组不能选岸。 */
    public static boolean complete(boolean[] loaded) {
        if (loaded == null || loaded.length != CELLS) {
            return false;
        }
        for (boolean cell : loaded) {
            if (!cell) {
                return false;
            }
        }
        return true;
    }

    private static boolean dry(boolean[] shallow, int[] cells) {
        for (int cell : cells) {
            if (shallow[cell]) {
                return false;
            }
        }
        return true;
    }

    private static int count(boolean[] shallow, int[] cells) {
        int count = 0;
        for (int cell : cells) {
            if (shallow[cell]) {
                count++;
            }
        }
        return count;
    }

    private static String cardinalOf(int cell) {
        return switch (cell) {
            case 1 -> "north";
            case 5 -> "east";
            case 7 -> "south";
            case 3 -> "west";
            default -> null;
        };
    }
}
