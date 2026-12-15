package com.bslx.XueXiMod.shu.technique.release.sword;

import com.bslx.XueXiMod.shu.technique.release.bind.PublicationAttempt;
import com.bslx.XueXiMod.shu.technique.release.chain.PiercingQuota;

/**
 * 生成时持有切片 1 的贯穿额度。
 * 额度按宿主槽和复制号取；本类不编译链，也不改额度规则。
 */
public final class SwordLightPierce {
    private static final ThreadLocal<PiercingQuota> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<QuotaSource> SOURCE = new ThreadLocal<>();
    private static final ThreadLocal<PierceTrajectory> TRAJECTORY = new ThreadLocal<>();

    /** 当前这条释放会话。构造命中体之前由实际发布路径装上，效果返回后卸下。 */
    public interface QuotaSource {
        PiercingQuota piercingQuota(PierceTrajectory trajectory);
    }

    private SwordLightPierce() {
    }

    /**
     * 切片 1 在效果执行前调用。
     * 宿主没有贯穿绑定时传空。调用结束后必须 {@link #clear()}。
     */
    public static void install(PiercingQuota quota) {
        if (quota == null) {
            CURRENT.remove();
            return;
        }
        CURRENT.set(quota);
    }

    /** 效果返回后清掉，避免下一发读到上一发额度。 */
    public static void clear() {
        CURRENT.remove();
        SOURCE.remove();
        TRAJECTORY.remove();
    }

    /** 实际发布前记下这条轨迹。宿主槽和复制号都保留，不在这里合并。 */
    public static void installTrajectory(PierceTrajectory trajectory) {
        if (trajectory == null) {
            TRAJECTORY.remove();
            return;
        }
        TRAJECTORY.set(trajectory);
    }

    public static PierceTrajectory trajectory() {
        return TRAJECTORY.get();
    }

    public static void bind(QuotaSource source) {
        if (source == null) {
            SOURCE.remove();
            return;
        }
        SOURCE.set(source);
    }

    /** 当前发布没有贯穿绑定时返回空。 */
    public static PiercingQuota current() {
        PiercingQuota installed = CURRENT.get();
        if (installed != null) {
            return installed;
        }
        return supplied(TRAJECTORY.get());
    }

    /**
     * 按完整轨迹向当前发布会话取额度。
     * 没有装上额度来源时返回空，命中侧保持普通单目标收束。
     */
    public static PiercingQuota supplied(PierceTrajectory trajectory) {
        QuotaSource source = SOURCE.get();
        if (source == null || trajectory == null) {
            return null;
        }
        return source.piercingQuota(trajectory);
    }
}
