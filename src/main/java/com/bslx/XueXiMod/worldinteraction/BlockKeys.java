package com.bslx.XueXiMod.worldinteraction;

/**
 * 与 1.20.1 {@code BlockPos.asLong} 相同的打包。纯函数，供索引和离线核对共用。
 */
public final class BlockKeys {
    private static final int PACKED_X_LENGTH = 26;
    private static final int PACKED_Z_LENGTH = 26;
    private static final int PACKED_Y_LENGTH = 12;
    private static final long PACKED_X_MASK = (1L << PACKED_X_LENGTH) - 1L;
    private static final long PACKED_Y_MASK = (1L << PACKED_Y_LENGTH) - 1L;
    private static final long PACKED_Z_MASK = (1L << PACKED_Z_LENGTH) - 1L;
    private static final int Z_OFFSET = PACKED_Y_LENGTH;
    private static final int X_OFFSET = PACKED_Y_LENGTH + PACKED_Z_LENGTH;

    private BlockKeys() {
    }

    public static long pack(int x, int y, int z) {
        long packed = 0L;
        packed |= (x & PACKED_X_MASK) << X_OFFSET;
        packed |= (y & PACKED_Y_MASK);
        return packed | ((z & PACKED_Z_MASK) << Z_OFFSET);
    }

    public static int x(long packed) {
        return (int) (packed << (64 - X_OFFSET - PACKED_X_LENGTH) >> (64 - PACKED_X_LENGTH));
    }

    public static int y(long packed) {
        return (int) (packed << (64 - PACKED_Y_LENGTH) >> (64 - PACKED_Y_LENGTH));
    }

    public static int z(long packed) {
        return (int) (packed << (64 - Z_OFFSET - PACKED_Z_LENGTH) >> (64 - PACKED_Z_LENGTH));
    }

    public static int chunkX(long packed) {
        return x(packed) >> 4;
    }

    public static int chunkZ(long packed) {
        return z(packed) >> 4;
    }

    public static long chunkKey(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) ^ (chunkZ & 0xffffffffL);
    }
}
