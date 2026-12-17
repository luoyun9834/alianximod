package com.bslx.XueXiMod.worldinteraction;

/**
 * 蔷薇伏棘附生的三处偏移。只决定相对中心承托格的整组格子，不读世界、不改已有陷阱。
 * 单次沿岸验证只检查给出的那一条岸线。任一处不合法就返回空，验证自身不补发墙根、狭道或第二组。
 * 未采用有效岸时，外层 {@code WorldWood.attachOffsets} 回到与关闭模式相同的正常附生布局，再选墙根、狭道或普通散布。
 * 狭道先试横向封住入口，这一排不合法再沿通道；仍失败则整组回原散布。
 */
public final class WoodAttachLayout {
    public static final int NORTH = 0;
    public static final int EAST = 1;
    public static final int SOUTH = 2;
    public static final int WEST = 3;

    public static final int NONE = 0;
    public static final int SHORE = 1;
    public static final int WALL = 2;
    public static final int PASSAGE = 3;

    public static final int FEEDBACK_NONE = 0;
    public static final int FEEDBACK_SPREAD = 1;
    public static final int FEEDBACK_CONCENTRATE = 2;
    public static final int FEEDBACK_CLIMB = 3;
    public static final int FEEDBACK_WITHER = 4;

    private static final int ALONG_X = 0;
    private static final int ALONG_Z = 1;

    @FunctionalInterface
    public interface Column {
        boolean legal(int dx, int dz);
    }

    private WoodAttachLayout() {
    }

    /**
     * 返回三处 {@code dx,dz} 交替排列；无可靠布局或任一处不合法时返回空。
     * 距离为 1 格，因径小于 1 时直接放弃，不把间距缩进半格。
     */
    public static int[] cells(double spread, int shore, boolean[] walls, Column column) {
        if (column == null || !Double.isFinite(spread) || spread < 1.0d) {
            return null;
        }
        int kind = mode(shore, walls);
        if (kind == PASSAGE) {
            int[] across = passageLine(walls, true);
            if (accepted(across, column)) {
                return across.clone();
            }
            int[] along = passageLine(walls, false);
            if (accepted(along, column)) {
                return along.clone();
            }
            return null;
        }
        int[] line = line(shore, walls);
        return accepted(line, column) ? line.clone() : null;
    }

    /**
     * 一条岸向只算一次三处偏移。任一处不合法、不可靠或超出原半径就返回空，不改试另一条线。
     * 结果是 {@code x,z} 交替的 6 个数，调用方直接换成三处偏移，不再重算。
     */
    public static double[] shoreOffsets(double originX, double originZ, double spread,
                                        int centerX, int centerZ, int direction, Column column) {
        if (!Double.isFinite(originX) || !Double.isFinite(originZ) || direction < NORTH || direction > WEST) {
            return null;
        }
        int[] cells = cells(spread, direction, null, column);
        if (cells == null || cells.length != 6) {
            return null;
        }
        double[] offsets = new double[6];
        for (int index = 0; index < 3; index++) {
            double offsetX = centerX + cells[index * 2] + 0.5d - originX;
            double offsetZ = centerZ + cells[index * 2 + 1] + 0.5d - originZ;
            if (!within(spread, offsetX, offsetZ)) {
                return null;
            }
            offsets[index * 2] = offsetX;
            offsets[index * 2 + 1] = offsetZ;
        }
        return distinctOffsets(offsets) ? offsets : null;
    }

    private static boolean distinctOffsets(double[] offsets) {
        for (int left = 0; left < offsets.length; left += 2) {
            for (int right = left + 2; right < offsets.length; right += 2) {
                if (offsets[left] == offsets[right] && offsets[left + 1] == offsets[right + 1]) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * 近处已有墙就沿用近处。近处全空且两格外是唯一一对相对墙时，才把它当狭道入口。
     */
    public static boolean[] supportWalls(boolean[] adjacent, boolean[] twoAway) {
        if (adjacent == null || adjacent.length != 4) {
            return null;
        }
        if (wallCount(adjacent) > 0 || twoAway == null || twoAway.length != 4 || !opposite(twoAway)) {
            return adjacent.clone();
        }
        return twoAway.clone();
    }

    /** 未开启没有反馈。热优先于贴附，贴附优先于草地，草地优先于干岩。 */
    public static int feedback(boolean enabled, boolean hot, boolean cling, boolean grass, boolean dryRock) {
        if (!enabled) {
            return FEEDBACK_NONE;
        }
        if (hot) {
            return FEEDBACK_WITHER;
        }
        if (cling) {
            return FEEDBACK_CLIMB;
        }
        if (grass) {
            return FEEDBACK_SPREAD;
        }
        if (dryRock) {
            return FEEDBACK_CONCENTRATE;
        }
        return FEEDBACK_NONE;
    }

    /** 同一落点只放行一次。越界或已经放行都不再放。 */
    public static boolean claimOnce(boolean[] claimed, int index) {
        if (claimed == null || index < 0 || index >= claimed.length || claimed[index]) {
            return false;
        }
        claimed[index] = true;
        return true;
    }

    /**
     * 施放当下冻结的选岸资格。自动、分身回放、发布拒绝或没有可靠成员都不查询。
     * 调用方传入已经取到的来源，落地回调不能再猜。
     */
    public static boolean shoreTrial(boolean automatic, boolean cloneReplay,
                                     boolean publicationDenied, boolean memberReady) {
        return memberReady && !automatic && !cloneReplay && !publicationDenied;
    }

    /** 岸向优先于墙根，墙根优先于狭道。得不到唯一直线时为平地。 */
    public static int mode(int shore, boolean[] walls) {
        if (shore >= NORTH && shore <= WEST) {
            return SHORE;
        }
        int count = wallCount(walls);
        if (count == 1) {
            return WALL;
        }
        if (count == 2 && opposite(walls)) {
            return PASSAGE;
        }
        return NONE;
    }

    /** 水平偏移是否仍在原散布半径内。相等也算内，不放大射程。 */
    public static boolean within(double spread, double offsetX, double offsetZ) {
        if (!Double.isFinite(spread) || spread < 0.0d || !Double.isFinite(offsetX) || !Double.isFinite(offsetZ)) {
            return false;
        }
        return offsetX * offsetX + offsetZ * offsetZ <= spread * spread + 1.0E-6d;
    }

    public static boolean distinct(int[] cells) {
        if (cells == null || cells.length != 6) {
            return false;
        }
        for (int left = 0; left < cells.length; left += 2) {
            for (int right = left + 2; right < cells.length; right += 2) {
                if (cells[left] == cells[right] && cells[left + 1] == cells[right + 1]) {
                    return false;
                }
            }
        }
        return true;
    }

    private static int[] line(int shore, boolean[] walls) {
        int axis = axis(shore, walls);
        if (axis == ALONG_X) {
            return new int[] {-1, 0, 0, 0, 1, 0};
        }
        if (axis == ALONG_Z) {
            return new int[] {0, -1, 0, 0, 0, 1};
        }
        return null;
    }

    /** 东西墙的通道沿南北，封口横排在东西；南北墙则相反。 */
    private static int[] passageLine(boolean[] walls, boolean across) {
        if (walls == null || walls.length != 4 || !opposite(walls)) {
            return null;
        }
        boolean eastWestWalls = walls[EAST] && walls[WEST];
        boolean alongX = across == eastWestWalls;
        if (alongX) {
            return new int[] {-1, 0, 0, 0, 1, 0};
        }
        return new int[] {0, -1, 0, 0, 0, 1};
    }

    private static boolean accepted(int[] cells, Column column) {
        if (cells == null || !distinct(cells) || !throughCenter(cells)) {
            return false;
        }
        for (int index = 0; index < cells.length; index += 2) {
            if (!column.legal(cells[index], cells[index + 1])) {
                return false;
            }
        }
        return true;
    }

    /**
     * 水在北或南侧时沿东西干岸；单面墙也沿墙根横向排。
     * 相对两墙不从这里取线，封口和沿通道由 {@link #passageLine} 决定。
     */
    private static int axis(int shore, boolean[] walls) {
        if (shore >= NORTH && shore <= WEST) {
            return shore == NORTH || shore == SOUTH ? ALONG_X : ALONG_Z;
        }
        int count = wallCount(walls);
        if (count == 1) {
            return walls[NORTH] || walls[SOUTH] ? ALONG_X : ALONG_Z;
        }
        if (count == 2 && walls[NORTH] && walls[SOUTH]) {
            return ALONG_X;
        }
        if (count == 2 && walls[EAST] && walls[WEST]) {
            return ALONG_Z;
        }
        return -1;
    }

    private static int wallCount(boolean[] walls) {
        if (walls == null || walls.length != 4) {
            return 0;
        }
        int count = 0;
        for (boolean wall : walls) {
            if (wall) {
                count++;
            }
        }
        return count;
    }

    private static boolean opposite(boolean[] walls) {
        return (walls[NORTH] && walls[SOUTH] && !walls[EAST] && !walls[WEST])
                || (walls[EAST] && walls[WEST] && !walls[NORTH] && !walls[SOUTH]);
    }

    private static boolean throughCenter(int[] cells) {
        for (int index = 0; index < cells.length; index += 2) {
            if (cells[index] == 0 && cells[index + 1] == 0) {
                return true;
            }
        }
        return false;
    }
}
