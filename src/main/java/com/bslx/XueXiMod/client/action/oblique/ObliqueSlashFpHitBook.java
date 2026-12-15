package com.bslx.XueXiMod.client.action.oblique;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 本地命中卡片的账。施法按寿命、结算延迟和余量留着，卡片从自己收到的亚刻走完 140 ms。
 */
public final class ObliqueSlashFpHitBook {
    public static final float CARD_SECONDS = 0.14F;

    private final List<Cast> casts = new ArrayList<>();
    private final List<Spark> sparks = new ArrayList<>();

    public void clear() {
        casts.clear();
        sparks.clear();
    }

    public void start(UUID castId, double nowSeconds, int retainTicks) {
        if (castId == null) {
            return;
        }
        casts.removeIf(cast -> cast.castId.equals(castId));
        casts.add(new Cast(castId, finite(nowSeconds),
                ObliqueSlashFpMath.boundedRetain(retainTicks)));
    }

    public boolean record(UUID castId, UUID targetId, int entityId, double hitX, double hitY, double hitZ,
                          double offsetX, double offsetY, double offsetZ, boolean anchored,
                          double nowSeconds) {
        double now = finite(nowSeconds);
        if (castId == null || targetId == null || !retained(castId, now)) {
            return false;
        }
        for (Spark spark : sparks) {
            if (spark.castId.equals(castId) && spark.targetId.equals(targetId)) {
                return false;
            }
        }
        sparks.add(new Spark(castId, targetId, entityId, hitX, hitY, hitZ, offsetX, offsetY, offsetZ, anchored,
                now));
        return true;
    }

    public boolean retained(UUID castId, double nowSeconds) {
        double now = finite(nowSeconds);
        for (Cast cast : casts) {
            double ageTicks = ObliqueSlashFpMath.elapsedSeconds(cast.startedSeconds, now) * 20.0D;
            if (cast.castId.equals(castId) && ageTicks <= cast.retainTicks) {
                return true;
            }
        }
        return false;
    }

    public List<Spark> sparks() {
        return List.copyOf(sparks);
    }

    public int visibleCount(double nowSeconds) {
        double now = finite(nowSeconds);
        int count = 0;
        for (Spark spark : sparks) {
            if (showing(spark, now)) {
                count += 1;
            }
        }
        return count;
    }

    public void expire(double nowSeconds) {
        double now = finite(nowSeconds);
        casts.removeIf(cast -> ObliqueSlashFpMath.elapsedSeconds(cast.startedSeconds, now) * 20.0D > cast.retainTicks);
        sparks.removeIf(spark -> ageSeconds(spark, now) >= CARD_SECONDS);
    }

    public static boolean showing(Spark spark, double nowSeconds) {
        float ageSeconds = ageSeconds(spark, nowSeconds);
        return ageSeconds >= 0.0F && ageSeconds < CARD_SECONDS;
    }

    public static float ageSeconds(Spark spark, double nowSeconds) {
        return ObliqueSlashFpMath.elapsedSeconds(spark.startedSeconds, finite(nowSeconds));
    }

    public record Spark(UUID castId, UUID targetId, int entityId, double hitX, double hitY, double hitZ,
                        double offsetX, double offsetY, double offsetZ, boolean anchored, double startedSeconds) {
    }

    private record Cast(UUID castId, double startedSeconds, int retainTicks) {
    }

    private static double finite(double seconds) {
        return Double.isFinite(seconds) ? seconds : 0.0D;
    }
}
