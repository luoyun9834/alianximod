package com.bslx.XueXiMod.client.action.spacecut;

import java.util.ArrayDeque;

import net.minecraft.world.entity.player.Player;

/** 只在这一次玩家绘制或第一人称手绘制期间持有九骨帧。结束、换手和异常都弹出。 */
public final class SpaceCutScope {
    private static final ThreadLocal<ArrayDeque<SpaceCutFrame>> FRAMES = ThreadLocal.withInitial(ArrayDeque::new);

    private SpaceCutScope() {
    }

    public static boolean push(Player player, float partialTick) {
        return push(player, partialTick, false);
    }

    public static boolean push(Player player, float partialTick, boolean mainHandLeft) {
        SpaceCutFrame frame = SpaceCutSampler.sample(player, partialTick, mainHandLeft);
        if (frame == null) {
            return false;
        }
        FRAMES.get().push(frame);
        return true;
    }

    public static void pop() {
        ArrayDeque<SpaceCutFrame> frames = FRAMES.get();
        if (!frames.isEmpty()) {
            frames.pop();
        }
        if (frames.isEmpty()) {
            FRAMES.remove();
        }
    }

    public static SpaceCutFrame current() {
        ArrayDeque<SpaceCutFrame> frames = FRAMES.get();
        return frames.isEmpty() ? null : frames.peek();
    }

    public static boolean activeFor(Player player) {
        SpaceCutFrame frame = current();
        return frame != null && player != null && player.getUUID().equals(frame.ownerId());
    }

    public static int depth() {
        return FRAMES.get().size();
    }

    public static void pushFrame(SpaceCutFrame frame) {
        if (frame != null) {
            FRAMES.get().push(frame);
        }
    }
}
