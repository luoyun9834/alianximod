package com.bslx.XueXiMod.playeranim;

import java.util.ArrayList;
import java.util.UUID;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.network.PeachFirstPersonSwingPacket;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * 灼灼桃花的玩家动作选段。视觉接触帧和玩法提交不是同一瞬间，
 * 命中、生枝和催花仍在原提交点结算，这里只选播放。
 */
public final class PeachZhuozhuoPlayerAnim {
    public static final String PRESENT = "present";
    public static final String IDLE = "idle";
    public static final String RISE = "rise";
    public static final String CROSS = "cross";
    public static final String POINT = "point";
    public static final String BLOOM = "bloom";
    public static final int PRESENT_CONTACT_TICK = 0;
    public static final int PRESENT_LENGTH_TICKS = 69;
    public static final int IDLE_LENGTH_TICKS = 28;
    public static final int RISE_CONTACT_TICK = 8;
    public static final int RISE_LENGTH_TICKS = 16;
    public static final int CROSS_CONTACT_TICK = 5;
    public static final int CROSS_LENGTH_TICKS = 11;
    public static final int POINT_CONTACT_TICK = 5;
    public static final int POINT_LENGTH_TICKS = 11;
    public static final int BLOOM_CONTACT_TICK = 8;
    public static final int BLOOM_LENGTH_TICKS = 19;
    public static final int PRESENT_FADE_TICKS = 2;
    public static final int ATTACK_FADE_TICKS = 1;
    /** @deprecated 旧测试名。亮相仍是 2 tick，四式改走 {@link #ATTACK_FADE_TICKS}。 */
    @Deprecated
    public static final int ACTION_FADE_TICKS = PRESENT_FADE_TICKS;
    public static final float MAX_VISUAL_DELAY_TICKS = 3.0F;

    public record Clip(String name, int contactTick, int lengthTicks, boolean attack) {
        public ResourceLocation animationId() {
            return ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "peach/zhuozhuo_" + this.name);
        }
    }

    private PeachZhuozhuoPlayerAnim() {
    }

    public static int availableTicks(float attackStrengthDelay) {
        if (!Float.isFinite(attackStrengthDelay) || attackStrengthDelay <= 0.0F) {
            return 0;
        }
        return Math.max(1, (int) attackStrengthDelay);
    }

    public static int contactTickFor(ResourceLocation id) {
        return switch (clipName(id)) {
            case RISE -> RISE_CONTACT_TICK;
            case CROSS -> CROSS_CONTACT_TICK;
            case POINT -> POINT_CONTACT_TICK;
            case BLOOM -> BLOOM_CONTACT_TICK;
            default -> 0;
        };
    }

    public static float targetContactTicksFor(ResourceLocation id) {
        return switch (clipName(id)) {
            case RISE, BLOOM -> 2.5F;
            case CROSS, POINT -> 2.0F;
            default -> 0.0F;
        };
    }

    public static boolean branchAttack(ResourceLocation id) {
        String name = clipName(id);
        return RISE.equals(name) || CROSS.equals(name) || POINT.equals(name);
    }

    public static boolean bloomAttack(ResourceLocation id) {
        return BLOOM.equals(clipName(id));
    }

    /** 无动画、已过接触帧或非数都不再推迟特效。 */
    public static float boundedContactDelay(float remainingTicks) {
        if (!Float.isFinite(remainingTicks) || remainingTicks <= 0.0F) {
            return 0.0F;
        }
        return Math.min(MAX_VISUAL_DELAY_TICKS, remainingTicks);
    }

    public static float clampVisualDelay(float delayTicks) {
        return boundedContactDelay(delayTicks);
    }

    public static boolean recentReceipt(long gameNow, long receivedTick) {
        return receivedTick > 0L && gameNow >= receivedTick && gameNow - receivedTick <= 1L;
    }

    public static boolean flushWait(boolean sameCategory, boolean recent, boolean waiting) {
        return waiting && !(sameCategory && recent);
    }

    public static boolean retargetWait(boolean sameCategory, boolean recent, boolean waiting) {
        return waiting && sameCategory && recent;
    }

    /** 花包要留到催花视觉真正开始那一刻。 */
    public static boolean retainBuds(double now, double visualStartTick) {
        return Double.isFinite(now) && Double.isFinite(visualStartTick) && now < visualStartTick;
    }

    /**
     * 先清掉更早或另一类还在等的延迟，再把同一收包窗口里还没开播的本次特效对到接触帧。
     */
    public static void alignWaits(Iterable<? extends VisualWait> waits, boolean bloomCategory, double now,
                                  long gameNow, float delayTicks) {
        if (waits == null || !Double.isFinite(now)) {
            return;
        }
        float delay = clampVisualDelay(delayTicks);
        ArrayList<VisualWait> material = new ArrayList<>();
        for (VisualWait wait : waits) {
            if (wait != null) {
                material.add(wait);
            }
        }
        for (VisualWait wait : material) {
            if (flushWait(wait.sameCategory(bloomCategory), recentReceipt(gameNow, wait.receivedTick()),
                    wait.waiting())) {
                wait.clearDelay(now);
            }
        }
        for (VisualWait wait : material) {
            if (retargetWait(wait.sameCategory(bloomCategory), recentReceipt(gameNow, wait.receivedTick()),
                    wait.waiting())) {
                wait.schedule(now + delay);
                wait.retainCarrier();
            }
        }
    }

    private static String clipName(ResourceLocation id) {
        if (id == null || id.getPath() == null || !XueXiMod.MOD_ID.equals(id.getNamespace())) {
            return "";
        }
        String path = id.getPath();
        if (path.endsWith(PlayerAnimFirstPerson.TRACK_SUFFIX)) {
            path = path.substring(0, path.length() - PlayerAnimFirstPerson.TRACK_SUFFIX.length());
        }
        String prefix = "peach/zhuozhuo_";
        return path.startsWith(prefix) ? path.substring(prefix.length()) : "";
    }

    public static Clip present() {
        return new Clip(PRESENT, PRESENT_CONTACT_TICK, PRESENT_LENGTH_TICKS, false);
    }

    public static Clip idle() {
        return new Clip(IDLE, 0, IDLE_LENGTH_TICKS, false);
    }

    /** 空挥或形式还没有实证时返回 null，不猜催花。 */
    public static Clip attack(int liveBranchesBefore, boolean bloomed) {
        if (bloomed) {
            return new Clip(BLOOM, BLOOM_CONTACT_TICK, BLOOM_LENGTH_TICKS, true);
        }
        return switch (liveBranchesBefore) {
            case 0 -> new Clip(RISE, RISE_CONTACT_TICK, RISE_LENGTH_TICKS, true);
            case 1 -> new Clip(CROSS, CROSS_CONTACT_TICK, CROSS_LENGTH_TICKS, true);
            case 2 -> new Clip(POINT, POINT_CONTACT_TICK, POINT_LENGTH_TICKS, true);
            default -> null;
        };
    }

    public static Clip attack(int form, int liveBranchesBefore) {
        if (form == PeachFirstPersonSwingPacket.MISS) {
            return null;
        }
        return attack(liveBranchesBefore, form == PeachFirstPersonSwingPacket.BLOOM);
    }

    public static void playPresent(ServerPlayer player) {
        play(player, present(), 0, null);
        play(player, idle(), 0, null);
    }

    public static void playIdle(ServerPlayer player) {
        play(player, idle(), 0, null);
    }

    /** 重跟踪只补架势层持势，不替换观察者看不见的主动作。 */
    public static void resendIdle(ServerPlayer source, ServerPlayer watcher) {
        Clip clip = idle();
        PlayerAnimServer.playTo(
                source,
                watcher,
                clip.animationId(),
                PlayerAnimLayer.STANCE,
                clip.contactTick,
                0,
                clip.lengthTicks,
                0,
                true);
    }

    public static void playAttack(ServerPlayer player, UUID actionId, int liveBranchesBefore, boolean bloomed) {
        if (actionId == null) {
            return;
        }
        Clip clip = attack(liveBranchesBefore, bloomed);
        if (clip == null) {
            return;
        }
        int available = player == null ? 0 : availableTicks(player.getCurrentItemAttackStrengthDelay());
        play(player, clip, available, actionId);
    }

    public static void stop(ServerPlayer player) {
        PlayerAnimServer.stop(player, PlayerAnimPacketSchema.BOTH_BODY);
    }

    private static void play(ServerPlayer player, Clip clip, int availableTicks, UUID actionId) {
        if (player == null || clip == null) {
            return;
        }
        PlayerAnimServer.play(
                player,
                clip.animationId(),
                clip.name.equals(PRESENT) || clip.attack ? PlayerAnimLayer.ACTION : PlayerAnimLayer.STANCE,
                clip.contactTick,
                availableTicks,
                clip.lengthTicks,
                clip.attack ? ATTACK_FADE_TICKS : clip.name.equals(PRESENT) ? PRESENT_FADE_TICKS : 0,
                true,
                actionId);
    }

    /** 一条还没开播的花枝或催花。清零后不再算等待，避免连砍把上一击又推到下一个接触帧。 */
    public interface VisualWait {
        boolean sameCategory(boolean bloomCategory);

        long receivedTick();

        boolean waiting();

        void clearDelay(double now);

        void schedule(double startTick);

        void retainCarrier();
    }
}
