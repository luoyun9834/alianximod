package com.bslx.XueXiMod.training;

import net.minecraft.world.item.ItemStack;

import java.util.ArrayDeque;

/** 只在弓、弩、三叉戟的原版发射方法内保留那件武器。不读取玩家当前手。 */
public final class TrainingShotScope {
    private static final ThreadLocal<ArrayDeque<ItemStack>> WEAPONS = ThreadLocal.withInitial(ArrayDeque::new);

    private TrainingShotScope() {
    }

    public static void begin(ItemStack stack) {
        ItemStack frozen = stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
        WEAPONS.get().addLast(frozen);
    }

    public static void end() {
        ArrayDeque<ItemStack> weapons = WEAPONS.get();
        if (!weapons.isEmpty()) {
            weapons.removeLast();
        }
        if (weapons.isEmpty()) {
            WEAPONS.remove();
        }
    }

    public static void clear() {
        WEAPONS.remove();
    }

    public static ItemStack currentStack() {
        ArrayDeque<ItemStack> weapons = WEAPONS.get();
        if (weapons.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack current = weapons.peekLast();
        return current == null ? ItemStack.EMPTY : current;
    }
}
