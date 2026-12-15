package com.bslx.XueXiMod.shu.technique.release.momentum;

import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayDeque;

/** 只拦住当前这一下水伤的通用掉血返势。嵌套的其他伤害仍按自己的来源入账。 */
public final class MomentumCreditGate {
    private static final ThreadLocal<ArrayDeque<LivingEntity>> SUPPRESSED = ThreadLocal.withInitial(ArrayDeque::new);

    private MomentumCreditGate() {
    }

    /** 记下这次不走通用返势的受害者。 */
    public static Token suppress(LivingEntity entity) {
        if (entity == null) {
            return Token.NONE;
        }
        SUPPRESSED.get().push(entity);
        return new Token(entity);
    }

    /** 当前受害者正在被单独结算替代返势时返回真。 */
    public static boolean suppresses(LivingEntity entity) {
        return entity != null && SUPPRESSED.get().contains(entity);
    }

    /** 退出一层替代返势。空标记或对不上时不动。 */
    public static final class Token {
        private static final Token NONE = new Token(null);
        private final LivingEntity entity;
        private boolean closed;

        private Token(LivingEntity entity) {
            this.entity = entity;
        }

        public void close() {
            if (closed || entity == null) {
                return;
            }
            closed = true;
            ArrayDeque<LivingEntity> stack = SUPPRESSED.get();
            if (!stack.isEmpty() && stack.peek() == entity) {
                stack.pop();
                return;
            }
            stack.remove(entity);
        }
    }
}
