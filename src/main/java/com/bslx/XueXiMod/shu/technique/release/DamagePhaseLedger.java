package com.bslx.XueXiMod.shu.technique.release;

import com.bslx.XueXiMod.XueXiMod;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;

/**
 * 同一次伤害调用的攻击、受伤和最终伤害阶段。
 * 按本次伤害来源实例和目标关联，已取消的事件也接收。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID)
public final class DamagePhaseLedger {
    private static final ThreadLocal<ArrayDeque<Call>> CALLS = new ThreadLocal<>();

    private DamagePhaseLedger() {
    }

    public static Token open(LivingEntity target, DamageSource source) {
        if (target == null || source == null) {
            return Token.NONE;
        }
        Call call = new Call(target, source);
        calls().addLast(call);
        return new Token(call);
    }

    /** 这一下是否在攻击或受伤阶段被取消。没有观察到阶段时不算取消。 */
    public static boolean cancelled(LivingEntity target, DamageSource source) {
        Call call = matching(target, source);
        return call != null && call.cancelled;
    }

    @SubscribeEvent(receiveCanceled = true)
    public static void onAttack(LivingAttackEvent event) {
        remember(event == null ? null : event.getEntity(), event == null ? null : event.getSource(),
                event == null ? null : event);
    }

    @SubscribeEvent(receiveCanceled = true)
    public static void onHurt(LivingHurtEvent event) {
        remember(event == null ? null : event.getEntity(), event == null ? null : event.getSource(),
                event == null ? null : event);
    }

    @SubscribeEvent(receiveCanceled = true)
    public static void onDamage(LivingDamageEvent event) {
        remember(event == null ? null : event.getEntity(), event == null ? null : event.getSource(),
                event == null ? null : event);
    }

    private static void remember(LivingEntity target, DamageSource source, Object event) {
        Call call = matching(target, source);
        if (call != null && event != null) {
            call.events.add(event);
        }
    }

    private static Call matching(LivingEntity target, DamageSource source) {
        ArrayDeque<Call> calls = CALLS.get();
        if (calls == null || target == null || source == null) {
            return null;
        }
        for (Call call : calls) {
            if (call.target == target && call.source == source) {
                return call;
            }
        }
        return null;
    }

    private static ArrayDeque<Call> calls() {
        ArrayDeque<Call> calls = CALLS.get();
        if (calls == null) {
            calls = new ArrayDeque<>();
            CALLS.set(calls);
        }
        return calls;
    }

    public static final class Token implements AutoCloseable {
        private static final Token NONE = new Token(null);

        private final Call call;
        private boolean closed;
        private boolean retired;

        private Token(Call call) {
            this.call = call;
            this.closed = call == null;
        }

        /** 伤害返回后读最终取消状态，但仍留给命中侧查询。 */
        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            if (call != null) {
                call.readFinalCancellation();
            }
        }

        /** 命中侧已经读完取消结果后，才从调用栈拿掉。 */
        public void retire() {
            close();
            if (retired || call == null) {
                return;
            }
            retired = true;
            ArrayDeque<Call> calls = CALLS.get();
            if (calls != null) {
                calls.remove(call);
                if (calls.isEmpty()) {
                    CALLS.remove();
                }
            }
        }
    }

    private static final class Call {
        private final LivingEntity target;
        private final DamageSource source;
        private final java.util.ArrayList<Object> events = new java.util.ArrayList<>();
        private boolean cancelled;

        private Call(LivingEntity target, DamageSource source) {
            this.target = target;
            this.source = source;
        }

        /** hurt 返回后才读事件最终状态。同优先级稍后取消的监听也能被看见。 */
        private void readFinalCancellation() {
            for (Object event : events) {
                if (event instanceof net.minecraftforge.eventbus.api.Event forgeEvent && forgeEvent.isCanceled()) {
                    cancelled = true;
                    return;
                }
            }
        }
    }
}
