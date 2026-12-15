package com.bslx.XueXiMod.status.wood.spectrum;

/** 一条仍有效的花谱。武器绑定只限制该花谱自己的普攻，不限制其他花谱。 */
public final class FlowerSpectrumRecord {
    private final FlowerSpectrumKind kind;
    private final long openedGameTime;
    private final long expireGameTime;
    private final String boundItemKey;

    public FlowerSpectrumRecord(FlowerSpectrumKind kind, long openedGameTime, long expireGameTime,
                                String boundItemKey) {
        this.kind = kind;
        this.openedGameTime = openedGameTime;
        this.expireGameTime = expireGameTime;
        this.boundItemKey = boundItemKey == null ? "" : boundItemKey;
    }

    public FlowerSpectrumKind kind() {
        return kind;
    }

    public long openedGameTime() {
        return openedGameTime;
    }

    public long expireGameTime() {
        return expireGameTime;
    }

    public String boundItemKey() {
        return boundItemKey;
    }

    public boolean weaponBound() {
        return !boundItemKey.isEmpty();
    }
}
