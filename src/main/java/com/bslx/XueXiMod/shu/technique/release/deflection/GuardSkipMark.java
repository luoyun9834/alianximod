package com.bslx.XueXiMod.shu.technique.release.deflection;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import java.util.ArrayDeque;

/**
 * 优先承接后的这一击跳过息澜、水环偏转和水环卸伤。
 * 还没进入 hurt 时只做预认领；玩家入口只遮住外层，真正的 LivingEntity.hurt 才生效。
 * 每个调用按自己的令牌关闭，不按栈顶或伤害来源撤外层。
 */
public final class GuardSkipMark {
    private static final ThreadLocal<ArrayDeque<Frame>> CALLS = ThreadLocal.withInitial(ArrayDeque::new);

    private GuardSkipMark() {
    }

    /**
     * 承接已经完成。当前正在未标记的真实 hurt 帧里时直接记上；
     * 否则只压一层预认领，反击和其他回调都看不到。
     */
    public static void stage(Entity victim, DamageSource source, float kept) {
        if (victim == null || source == null || !Float.isFinite(kept)) {
            return;
        }
        Frame current = peek();
        if (current instanceof Active active && active.mark == null) {
            active.assign(victim, source, kept);
            return;
        }
        CALLS.get().addLast(new Reservation(victim, source, kept));
    }

    /** 这一次承接刚压上的预认领。已经直接记入真实帧时为空。 */
    public static Hold stagedReservation() {
        Frame current = peek();
        if (current instanceof Reservation reservation && !reservation.isClosed()) {
            return reservation;
        }
        return null;
    }

    /** 只把这一层预认领交给紧接着的 hurt。不是栈顶或来源不符就不动。 */
    public static Hold handoff(Hold reservation, Entity victim, DamageSource source) {
        ArrayDeque<Frame> calls = CALLS.get();
        if (!(reservation instanceof Reservation staged) || staged.isClosed() || calls.peekLast() != staged
                || !sameTarget(staged.mark, victim, source)) {
            return null;
        }
        calls.removeLast();
        staged.markClosed();
        Handoff handed = new Handoff(staged.mark);
        calls.addLast(handed);
        return handed;
    }

    /** 箭矢立即结算只包住紧接着的这一次 hurt。调用方释放返回的令牌。 */
    public static Hold open(Entity victim, DamageSource source, float kept) {
        Armed opened = new Armed(victim, source, kept);
        CALLS.get().addLast(opened);
        return opened;
    }

    /** ServerPlayer.hurt 的遮蔽帧。不消费预认领，也不让玩家入口提前返回看到外层。 */
    public static Hold beginShield() {
        Shield opened = new Shield();
        CALLS.get().addLast(opened);
        return opened;
    }

    /**
     * LivingEntity.hurt 的真实帧。顶上已经是真实帧时另开空帧遮住外层；
     * 只接过玩家遮蔽之上的交接或立即标记，不把外层真实帧当成这一次。
     */
    public static Hold beginCall() {
        ArrayDeque<Frame> calls = CALLS.get();
        Frame current = calls.peekLast();
        if (current instanceof Active) {
            Active hidden = new Active(null);
            calls.addLast(hidden);
            return hidden;
        }
        Mark marker = markerForCall();
        Active opened = new Active(marker);
        calls.addLast(opened);
        return opened;
    }

    /** 当前真实帧和这一次伤害事件对上时才绑定。 */
    public static boolean bind(LivingHurtEvent event) {
        Active active = currentActive();
        if (event == null || active == null || active.mark == null || active.event != null
                || !sameTarget(active.mark, event.getEntity(), event.getSource())) {
            return false;
        }
        active.event = event;
        return true;
    }

    /** 水环卸伤只认已经绑到这一个伤害事件的承接。 */
    public static boolean skips(LivingHurtEvent event) {
        Active active = currentActive();
        return event != null && active != null && active.mark != null && active.event == event;
    }

    public static float keptDamage(Entity victim, DamageSource source) {
        Active active = currentActive();
        if (active == null || active.mark == null || !sameTarget(active.mark, victim, source)) {
            return -1.0F;
        }
        return active.mark.kept;
    }

    public static boolean skips(Entity victim, DamageSource source) {
        Active active = currentActive();
        return active != null && active.mark != null && sameTarget(active.mark, victim, source);
    }

    /** 这一次伤害事件的资格结束。真实帧留到 hurt 返回时由令牌回收。 */
    public static void retire(LivingHurtEvent event) {
        Active active = currentActive();
        if (active != null && event != null && active.event == event) {
            active.mark = null;
            active.event = null;
        }
    }

    /** 只关闭返回的这一层。重复关闭不动；不在栈顶也只拿掉自己，不撤外层。 */
    public static void release(Hold hold) {
        if (!(hold instanceof Frame frame) || frame.closed) {
            return;
        }
        frame.closed = true;
        ArrayDeque<Frame> calls = CALLS.get();
        calls.remove(frame);
        if (calls.isEmpty()) {
            CALLS.remove();
        }
    }

    private static Mark markerForCall() {
        Frame[] frames = CALLS.get().toArray(new Frame[0]);
        for (int frameIndex = frames.length - 1; frameIndex >= 0; frameIndex--) {
            Frame frame = frames[frameIndex];
            if (frame instanceof Shield) {
                continue;
            }
            if (frame instanceof Handoff handoff) {
                return handoff.mark;
            }
            if (frame instanceof Armed armed) {
                return armed.mark;
            }
            return null;
        }
        return null;
    }

    private static Active currentActive() {
        Frame[] frames = CALLS.get().toArray(new Frame[0]);
        for (int frameIndex = frames.length - 1; frameIndex >= 0; frameIndex--) {
            Frame frame = frames[frameIndex];
            if (frame instanceof Shield) {
                return null;
            }
            if (frame instanceof Active active) {
                return active;
            }
        }
        return null;
    }

    private static Frame peek() {
        return CALLS.get().peekLast();
    }

    private static boolean sameTarget(Mark mark, Entity victim, DamageSource source) {
        return mark != null && victim != null && source != null
                && victim == mark.victim && source == mark.source;
    }

    public abstract static class Hold {
        private Hold() {
        }
    }

    private abstract static class Frame extends Hold {
        private boolean closed;

        private Frame() {
        }

        final boolean isClosed() {
            return closed;
        }

        final void markClosed() {
            closed = true;
        }
    }

    private static final class Mark {
        private final Entity victim;
        private final DamageSource source;
        private final float kept;

        private Mark(Entity victim, DamageSource source, float kept) {
            this.victim = victim;
            this.source = source;
            this.kept = kept;
        }
    }

    private static final class Reservation extends Frame {
        private final Mark mark;

        private Reservation(Entity victim, DamageSource source, float kept) {
            this.mark = new Mark(victim, source, kept);
        }
    }

    private static final class Handoff extends Frame {
        private final Mark mark;

        private Handoff(Mark mark) {
            this.mark = mark;
        }
    }

    private static final class Armed extends Frame {
        private final Mark mark;

        private Armed(Entity victim, DamageSource source, float kept) {
            this.mark = new Mark(victim, source, kept);
        }
    }

    private static final class Shield extends Frame {
        private Shield() {
        }
    }

    private static final class Active extends Frame {
        private Mark mark;
        private LivingHurtEvent event;

        private Active(Mark mark) {
            this.mark = mark;
        }

        private void assign(Entity victim, DamageSource source, float kept) {
            if (mark != null || victim == null || source == null) {
                return;
            }
            mark = new Mark(victim, source, kept);
        }
    }

}
