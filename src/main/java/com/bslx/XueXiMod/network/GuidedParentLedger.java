package com.bslx.XueXiMod.network;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** 引导父份的排程账。只认已经排出的对象，不把列表下标当成成员序号。 */
final class GuidedParentLedger {
    private final Set<Object> scheduled = Collections.newSetFromMap(new IdentityHashMap<>());
    private int pending;
    private boolean settled;

    // 开组时首个零延迟回调可能同步返回，此时其余并行份尚未登记。
    private boolean opening = true;
    private boolean closed;
    private int children;

    boolean markScheduled(Object birth) {
        if (birth == null || closed || settled || !scheduled.add(birth)) {
            return false;
        }
        pending++;
        return true;
    }

    boolean endOpening() {
        opening = false;
        return !settled && pending == 0;
    }

    /** 这一份实际跑完。已经收口后的旧回调不再改账。 */
    boolean noteFinished() {
        if (settled || pending <= 0) {
            return false;
        }
        pending--;
        return !opening && pending == 0;
    }

    void closeScheduling() {
        closed = true;
    }

    void beginChildren(int count) {
        if (!settled) {
            children += Math.max(0, count);
        }
    }

    boolean childFinished() {
        return !settled && children > 0 && --children == 0;
    }

    void markSettled() {
        settled = true;
    }

    int pending() {
        return pending;
    }

    boolean ready(int openLatches) {
        return !opening && !settled && pending == 0 && children == 0 && openLatches == 0;
    }

    static boolean stallsCursor(boolean explicitCancel, boolean parentPublished, boolean assemblyMatches) {
        return explicitCancel || !parentPublished || !assemblyMatches;
    }

    static boolean advancesCursor(boolean explicitCancel, boolean aborted, boolean parentPublished,
                                  boolean assemblyMatches) {
        return !stallsCursor(explicitCancel, parentPublished, assemblyMatches) && !aborted;
    }

    /** 旧会话只能放开仍然挂在自己名下的执行锁。 */
    static boolean releasesOwnLock(Object openSession, Object self) {
        return self != null && openSession == self;
    }
}
