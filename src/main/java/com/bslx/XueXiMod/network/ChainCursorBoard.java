package com.bslx.XueXiMod.network;

import java.util.concurrent.ConcurrentHashMap;

/** 纯游标账。签名不符视为第一格，只有预期游标仍在时才写成下一格。 */
final class ChainCursorBoard {
    private final ConcurrentHashMap<String, StoredCursor> stored = new ConcurrentHashMap<>();

    int current(String boardKey, String signature, int stepCount) {
        if (boardKey == null || signature == null || stepCount <= 0) {
            return 0;
        }
        StoredCursor mark = stored.get(boardKey);
        if (mark == null || !signature.equals(mark.signature())) {
            return 0;
        }
        int cursor = mark.cursor();
        return cursor >= 0 && cursor < stepCount ? cursor : 0;
    }

    boolean commit(String boardKey, String signature, int expectedCursor, int selectedCursor, int stepCount) {
        if (boardKey == null || signature == null) {
            return false;
        }
        int storedCursor = current(boardKey, signature, stepCount);
        int nextCursor = nextCursor(storedCursor, expectedCursor, selectedCursor, stepCount);
        if (nextCursor < 0) {
            return false;
        }
        stored.put(boardKey, new StoredCursor(signature, nextCursor));
        return true;
    }

    /** 拒绝越界或过期游标。合法时返回选中步的下一格。 */
    static int nextCursor(int storedCursor, int expectedCursor, int selectedCursor, int stepCount) {
        if (stepCount <= 0 || expectedCursor < 0 || expectedCursor >= stepCount) {
            return -1;
        }
        if (selectedCursor < 0 || selectedCursor >= stepCount || storedCursor != expectedCursor) {
            return -1;
        }
        return (selectedCursor + 1) % stepCount;
    }

    private record StoredCursor(String signature, int cursor) {
    }
}
