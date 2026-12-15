package com.bslx.XueXiMod.client.peach;

import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPetals.NodeDraw;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPetals.PetalId;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.TrackData;

import java.util.ArrayList;
import java.util.List;

/**
 * 催花接触与枝身退场的纯判断。渲染器按同一接触时刻调用，
 * 重复包和不可见花瓣都不能把旧枝留在画面上。
 */
public final class PeachZhuozhuoVisualLife {
    private PeachZhuozhuoVisualLife() {
    }

    public static boolean bloomAccepted(long seenNotice, long packetNotice) {
        return packetNotice > Math.max(0L, seenNotice);
    }

    public static boolean duplicateEvent(boolean eventAlreadySeen) {
        return eventAlreadySeen;
    }

    public static long tombNotice(long previousNotice, long packetNotice) {
        return Math.max(previousNotice, packetNotice);
    }

    public static boolean groupRevives(long packetNotice, long tombNotice) {
        return packetNotice > tombNotice;
    }

    /** 完整键匹配后，接触前留旧含苞，接触及之后退休。 */
    public static boolean groupRetired(boolean exactKey, double renderNow, double visualStartTick) {
        return exactKey && Double.isFinite(renderNow) && Double.isFinite(visualStartTick)
                && renderNow >= visualStartTick;
    }

    public static boolean showPlanted(boolean groupRetired, double renderNow, double visualStartTick) {
        return !groupRetired && Double.isFinite(renderNow) && Double.isFinite(visualStartTick)
                && renderNow < visualStartTick;
    }

    public static boolean showBloom(boolean exactKey, double renderNow, double visualStartTick) {
        return exactKey && Double.isFinite(renderNow) && Double.isFinite(visualStartTick)
                && renderNow >= visualStartTick;
    }

    public static boolean finishedGroup(boolean retired) {
        return retired;
    }

    public static double preservedStart(boolean duplicate, double existingStart, double proposedStart) {
        return duplicate && Double.isFinite(existingStart) ? existingStart : proposedStart;
    }

    /** 已离萼、不可见或没有主人的瓣不挡住枝身。可见未离萼的瓣仍按原轨道等待。 */
    public static boolean branchReleased(List<PetalWitness> petals, float ageSeconds, float openLimit,
                                         TrackData fallbackTrack) {
        boolean any = false;
        boolean waiting = false;
        if (petals != null) {
            for (PetalWitness petal : petals) {
                if (petal == null) {
                    continue;
                }
                any = true;
                if (petal.present() && !petal.released()) {
                    waiting = true;
                }
            }
        }
        if (any && !waiting) {
            return true;
        }
        if (!any && ageSeconds >= openLimit) {
            return true;
        }
        float scheduled = fallbackTrack == null ? Float.POSITIVE_INFINITY : fallbackTrack.release();
        return Float.isFinite(scheduled) && ageSeconds >= scheduled;
    }

    /** 凋萼只留枝身。ScalePose 对未列出的花苞会回到 1，所以这里显式隐藏。 */
    public static List<NodeDraw> calyxNodes(int branchIndex, float seconds) {
        List<NodeDraw> source = PeachZhuozhuoPetals.calyx(branchIndex, seconds);
        if (source.isEmpty()) {
            return source;
        }
        List<NodeDraw> hidden = new ArrayList<>(source);
        String letter = branchIndex == 0 ? "A" : branchIndex == 1 ? "B" : "C";
        hidden.add(new NodeDraw("BUD_" + letter, 0.0001F));
        hidden.add(new NodeDraw("BLOOM_" + letter, 0.0001F));
        return List.copyOf(hidden);
    }

    public record PetalWitness(PetalId id, boolean present, boolean released, float releaseSecond) {
    }
}
