package com.bslx.XueXiMod.network;

import java.util.Objects;

/** 每 tick 只比较已有标量。返回真才允许读取完整冷却快照。 */
public final class CastCooldownGate {
    private CastCooldownGate() {
    }

    public record Probe(long revision, int selectedSlot, String handIdentity, String assemblyMark,
                        boolean mixedActive, String carrierPulse) {
        public Probe {
            handIdentity = handIdentity == null ? "" : handIdentity;
            assemblyMark = assemblyMark == null ? "" : assemblyMark;
            carrierPulse = carrierPulse == null ? "" : carrierPulse;
        }
    }

    public static boolean changed(Probe previous, Probe current) {
        if (previous == null || current == null) {
            return true;
        }
        return previous.revision != current.revision
                || previous.selectedSlot != current.selectedSlot
                || previous.mixedActive != current.mixedActive
                || !previous.handIdentity.equals(current.handIdentity)
                || !previous.assemblyMark.equals(current.assemblyMark)
                || !previous.carrierPulse.equals(current.carrierPulse);
    }

    public static boolean due(Probe previous, Probe current, int tick, int lastSnapshotTick, int fallbackInterval) {
        if (changed(previous, current)) {
            return true;
        }
        return tick - lastSnapshotTick >= fallbackInterval;
    }
}
