package com.bslx.XueXiMod.status.wood.spectrum;

/** 花谱种类。序数会写入玩家存档，只能追加。 */
public enum FlowerSpectrumKind {
    ROSE,
    PEACH;

    public static FlowerSpectrumKind fromName(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        for (FlowerSpectrumKind kind : values()) {
            if (kind.name().equals(name)) {
                return kind;
            }
        }
        return null;
    }
}
