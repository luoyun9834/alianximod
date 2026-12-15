package com.bslx.XueXiMod.training;

/** 空手看向试炼傀儡的右键查看优先于操纵剑，直到物理松手。 */
public final class TrainingUseGuard {
    private boolean latched;

    public boolean consume(boolean aimedAtEmptyDummy, boolean useDown) {
        if (!useDown) {
            this.latched = false;
            return false;
        }
        if (aimedAtEmptyDummy) {
            this.latched = true;
        }
        return this.latched;
    }

    public boolean latched() {
        return this.latched;
    }
}
