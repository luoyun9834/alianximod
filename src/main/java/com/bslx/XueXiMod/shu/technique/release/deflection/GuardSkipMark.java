package com.bslx.XueXiMod.shu.technique.release.deflection;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import java.util.ArrayDeque;

/**
 * 这一击已被优先承接改写后，跳过息澜、水环偏转和水环卸伤。
 * 近战可先预认领；只有真正进入当前 hurt 调用帧后，标记才对伤害事件可见。
 * 每次 hurt 调用都有自己的帧，按返回的令牌关闭，不撤外层。
 */
public final class GuardSkipMark {
    private static final ThreadLocal<ArrayDeque<CallFrame>> CALLS = ThreadLocal.withInitial(ArrayDeque::new);

    private GuardSkipMark() {
    }

    /** 近战在进入 hurt 之前预认领。这一帧里的反击看不到它。 */
    public static Hold reserve(Entity victim, DamageSource source, float kept) {
        return push(new Reservation(victim, source, kept));
    }

    /** 把预认领交给即将发生的这一次 hurt。交接失败时原预认领仍在。 */
    public static boolean handoff(Hold reservation) {
        ArrayDeque<CallFrame> calls = CALLS.get();
        if (!(reservation instanceof Reservation staged) || staged.released || calls.isEmpty()
                || calls.peekLast() != staged) {
            return false;
        }
        calls.removeLast();
        calls.addLast(new Handoff(staged.markedVictim, staged.markedSource, staged.keptAmount));
        return true;
    }

    /** 箭矢等立即结算只包住这一次 hurt。调用方必须释放返回的令牌。 */
    public static Hold open(Entity victim, DamageSource source, float kept) {
        return push(new Armed(victim, source, kept));
    }

    /** 每次真实 hurt 调用开始。没有交接时也开一帧，用来遮住外层。 */
    public static Hold beginCall() {
        ArrayDeque<CallFrame> calls = CALLS.get();
        CallFrame waiting = calls.peekLast();
        CallFrame opened = waiting instanceof Handoff handoff
                ? new Active(handoff.markedVictim, handoff.markedSource, handoff.keptAmount, handoff)
                : new Active(null, null, -1.0F, null);
        calls.addLast(opened);
        return opened;
    }

    /** 伤害事件只能认当前调用帧里已经生效的标记。 */
    public static boolean bind(LivingHurtEvent event) {
        Active active = currentActive();
        if (event == null || active == null || active.event != null || active.bound
                || !matches(active, event.getEntity(), event.getSource())) {
            return false;
        }
        active.event = event;
        active.bound = true;
        return true;
    }

    /** 水环卸伤只跳过已经绑到这一个伤害事件的承接。 */
    public static boolean skips(LivingHurtEvent event) {
        Active active = currentActive();
        return event != null && active != null && active.event == event && active.bound;
    }

    public static float keptDamage(Entity victim, DamageSource source) {
        Active active = currentActive();
        return active != null && active.bound && matches(active, victim, source) ? active.keptAmount : -1.0F;
    }

    public static boolean skips(Entity victim, DamageSource source) {
        Active active = currentActive();
        return active != null && active.bound && matches(active, victim, source);
    }

    /** 这一个伤害事件不再使用承接资格。真正的帧留到 hurt 返回。 */
    public static void retire(LivingHurtEvent event) {
        Active active = currentActive();
        if (active != null && event != null && active.event == event) {
            active.bound = false;
        }
    }

    /** 只关闭返回的这一帧。重复关闭和不在栈顶的令牌都不动外层。 */
    public static void release(Hold hold) {
        if (hold == null || hold.released) {
            return;
        }
        ArrayDeque<CallFrame> calls = CALLS.get();
        if (calls.isEmpty() || calls.peekLast() != hold) {
            return;
        }
        calls.removeLast();
        hold.released = true;
        if (calls.isEmpty()) {
            CALLS.remove();
        }
    }

    private static Hold push(CallFrame frame) {
        CALLS.get().addLast(frame);
        return frame;
    }

    private static Active currentActive() {
        ArrayDeque<CallFrame> calls = CALLS.get();
        CallFrame top = calls.peekLast();
        return top instanceof Active active ? active : null;
    }

    private static boolean matches(CallFrame frame, Entity victim, DamageSource source) {
        return frame != null && victim != null && source != null
                && victim == frame.markedVictim && source == frame.markedSource;
    }

    public abstract static class Hold {
        private boolean released;

        private Hold() {
        }
    }

    private abstract static class CallFrame extends Hold {
        private final Entity markedVictim;
        private final DamageSource markedSource;
        private final float keptAmount;

        private CallFrame(Entity markedVictim, DamageSource markedSource, float keptAmount) {
            this.markedVictim = markedVictim;
            this.markedSource = markedSource;
            this.keptAmount = keptAmount;
        }
    }

    private static final class Reservation extends CallFrame {
        private Reservation(Entity markedVictim, DamageSource markedSource, float keptAmount) {
            super(markedVictim, markedSource, keptAmount);
        }
    }

    private static final class Handoff extends CallFrame {
        private Handoff(Entity markedVictim, DamageSource markedSource, float keptAmount) {
            super(markedVictim, markedSource, keptAmount);
        }
    }

    private static final class Armed extends CallFrame {
        private Armed(Entity markedVictim, DamageSource markedSource, float keptAmount) {
            super(markedVictim, markedSource, keptAmount);
        }
    }

    private static final class Active extends CallFrame {
        private final Handoff handoff;
        private LivingHurtEvent event;
        private boolean bound;

        private Active(Entity markedVictim, DamageSource markedSource, float keptAmount, Handoff handoff) {
            super(markedVictim, markedSource, keptAmount);
            this.handoff = handoff;
            this.bound = handoff != null;
        }
    }
}
