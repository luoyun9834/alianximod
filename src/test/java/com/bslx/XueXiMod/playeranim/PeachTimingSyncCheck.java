package com.bslx.XueXiMod.playeranim;

import java.util.ArrayList;
import java.util.List;

import com.bslx.XueXiMod.client.playeranim.PlayerAnimCrossfade;
import com.bslx.XueXiMod.client.playeranim.PlayerAnimSpeed;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.resources.ResourceLocation;

/** 灼灼桃花接触帧、淡入和花枝双向对齐。不启动游戏。 */
public final class PeachTimingSyncCheck {
    private static int assertions;

    private PeachTimingSyncCheck() {
    }

    public static void main(String[] programArguments) {
        PlayerAnimVisualRate.reset();
        try {
            segmentedRates();
            frameStepsDoNotDrift();
            fastAttackShortens();
            attackFade();
            anchorStillReadsIncoming();
            alignment();
        } finally {
            PlayerAnimVisualRate.reset();
        }
        System.out.println("PeachTimingSyncCheck assertions " + assertions);
        System.out.println("灼灼桃花时序同步通过");
    }

    private static void segmentedRates() {
        expectContact("rise", 8, 2.5F);
        expectContact("cross", 5, 2.0F);
        expectContact("point", 5, 2.0F);
        expectContact("bloom", 8, 2.5F);
    }

    private static void expectContact(String name, int contactTick, float targetTicks) {
        ResourceLocation id = id(name);
        check(PeachZhuozhuoPlayerAnim.contactTickFor(id) == contactTick, name + " 接触帧");
        near(PeachZhuozhuoPlayerAnim.targetContactTicksFor(id), targetTicks, name + " 目标接触时间");
        Clock clock = new Clock();
        PlayerAnimSpeed speed = attack(clock, id, 1.0F);
        speed.advance(targetTicks);
        near(clock.exact, contactTick, name + " 原速准时到接触帧");
        near(speed.remainingTicksToContact(), 0.0F, name + " 到达后不再等待");
        float before = clock.exact;
        speed.advance(1.0F);
        near(clock.exact - before, 1.0F, name + " 接触后回到基础播放率");
    }

    private static void frameStepsDoNotDrift() {
        float[] steps = {0.05F, 0.25F, 0.5F, 1.0F, 2.5F};
        for (float step : steps) {
            Clock fine = new Clock();
            Clock coarse = new Clock();
            PlayerAnimSpeed fineSpeed = attack(fine, id("rise"), 1.0F);
            PlayerAnimSpeed coarseSpeed = attack(coarse, id("rise"), 1.0F);
            float elapsed = 0.0F;
            while (elapsed + 0.00001F < 4.0F) {
                float next = Math.min(step, 4.0F - elapsed);
                fineSpeed.advance(next);
                elapsed += next;
            }
            coarseSpeed.advance(2.4F);
            coarseSpeed.advance(1.6F);
            near(fine.exact, 9.5F, "步长 " + step + " 跨界后不漂移");
            near(coarse.exact, fine.exact, "不同分段积分到同一位置");
        }
        Clock crossing = new Clock();
        PlayerAnimSpeed crossingSpeed = attack(crossing, id("cross"), 1.0F);
        crossingSpeed.advance(1.25F);
        near(crossingSpeed.remainingTicksToContact(), 0.75F, "跨界前剩余时间按蓄力倍率折算");
        crossingSpeed.advance(1.75F);
        near(crossing.exact, 6.0F, "一步跨过接触帧后余量按原速");
    }

    private static void fastAttackShortens() {
        Clock clock = new Clock();
        PlayerAnimSpeed speed = attack(clock, id("rise"), 2.0F);
        near(PeachZhuozhuoPlayerAnim.boundedContactDelay(speed.remainingTicksToContact()), 1.25F,
                "两倍攻速把上挑等待压到 1.25 tick");
        float previous = speed.remainingTicksToContact();
        for (int step = 0; step < 5; step++) {
            speed.advance(0.25F);
            float remaining = speed.remainingTicksToContact();
            check(remaining <= previous + 0.0001F, "高攻速剩余时间单调下降");
            previous = remaining;
        }
        near(clock.exact, 8.0F, "两倍攻速仍在缩短后的时刻碰到接触帧");
        near(previous, 0.0F, "高攻速剩余时间归零");
        speed.advance(1.0F);
        near(clock.exact, 10.0F, "高攻速接触后保持两倍");
    }

    private static void attackFade() {
        float ticks = PlayerAnimTempo.layerFadeSeconds(PlayerAnimLayer.ACTION,
                PeachZhuozhuoPlayerAnim.ATTACK_FADE_TICKS) / PlayerAnimTempo.SECONDS_PER_TICK;
        near(ticks, 1.0F, "四式淡入是 1.0 tick");
        PlayerAnimCrossfade fade = new PlayerAnimCrossfade(ticks, Ease.OUTQUAD);
        near(fade.incomingAlpha(0, 0.5F), 0.75F, "半 tick 快入到四分之三");
        PlayerAnimCrossfade present = new PlayerAnimCrossfade(PlayerAnimTempo.layerFadeSeconds(
                PlayerAnimLayer.ACTION, PeachZhuozhuoPlayerAnim.PRESENT_FADE_TICKS)
                / PlayerAnimTempo.SECONDS_PER_TICK);
        near(present.incomingAlpha(0, 1.0F), 0.5F, "亮相仍按线性淡入");
    }

    private static void anchorStillReadsIncoming() {
        PlayerAnimCrossfade fade = new PlayerAnimCrossfade(1.0F, Ease.OUTQUAD);
        ModifierLayer<IAnimation> layer = new ModifierLayer<>();
        layer.setAnimation(new SteadyAnimation(0.0F));
        layer.replaceAnimationWithFade(fade, new SteadyAnimation(1.0F));
        check(layer.isActive(), "淡入层在首帧已经有效");
        Vec3f value = layer.get3DTransform("rightArm", TransformType.POSITION, 0.5F, Vec3f.ZERO);
        near(value.getX(), 0.75F, "第一人称锚点读到的进入权重仍是快入值");
    }

    private static void alignment() {
        Wait previous = new Wait(false, 100L, 102.5D);
        Wait freshBranch = new Wait(false, 110L, 110.0D);
        Wait freshBloom = new Wait(true, 110L, 110.0D);
        align(List.of(previous, freshBranch, freshBloom), false, 110.0D, 110L, 2.5F);
        near(previous.start, 110.0D, "连砍清掉上一击还在等的花枝");
        check(!previous.waiting, "清掉的延迟不再等待");
        near(freshBranch.start, 112.5D, "同 tick 后到的动作校准新花枝");
        near(freshBloom.start, 110.0D, "花枝动作不改催花");

        Wait bloom = new Wait(true, 200L, 200.0D);
        align(List.of(bloom), true, 200.0D, 200L, 2.5F);
        near(bloom.start, 202.5D, "催花动作后到时对准接触帧");
        check(PeachZhuozhuoPlayerAnim.retainBuds(202.0D, bloom.start), "等待期间三枝花苞还在");
        check(!PeachZhuozhuoPlayerAnim.retainBuds(202.5D, bloom.start), "到达视觉起点才换开花");

        Wait stale = new Wait(true, 300L, 303.0D);
        Wait next = new Wait(false, 320L, 320.0D);
        align(List.of(stale, next), false, 320.0D, 320L, 2.0F);
        near(stale.start, 320.0D, "高攻速下一击冲掉上一类等待");
        near(next.start, 322.0D, "新一类按自己的剩余时间排期");

        near(PeachZhuozhuoPlayerAnim.boundedContactDelay(0.0F), 0.0F, "没有匹配动画时不推迟");
        near(PeachZhuozhuoPlayerAnim.boundedContactDelay(8.0F), 3.0F, "延迟上限是 3 tick");
        check(PeachZhuozhuoPlayerAnim.contactTickFor(id("present")) == 0, "亮相不走分段加速");
        near(PeachZhuozhuoPlayerAnim.targetContactTicksFor(null), 0.0F, "空动作没有目标接触时间");
    }

    private static void align(List<Wait> waits, boolean bloom, double now, long gameNow, float delay) {
        PeachZhuozhuoPlayerAnim.alignWaits(new ArrayList<>(waits), bloom, now, gameNow, delay);
    }

    private static PlayerAnimSpeed attack(Clock clock, ResourceLocation id, float playback) {
        PlayerAnimSpeed speed = new PlayerAnimSpeed(playback, PeachZhuozhuoPlayerAnim.contactTickFor(id),
                PeachZhuozhuoPlayerAnim.targetContactTicksFor(id), clock);
        speed.setAnim(clock);
        return speed;
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath("xueximod", "peach/zhuozhuo_" + name);
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }

    private static void near(float actual, float expected, String message) {
        check(Math.abs(actual - expected) < 0.0001F, message + " actual=" + actual);
    }

    private static void near(double actual, double expected, String message) {
        check(Math.abs(actual - expected) < 0.0001D, message + " actual=" + actual);
    }

    private static final class Clock implements PlayerAnimSpeed.ExactTick, IAnimation {
        private int tick;
        private float partial;
        private float exact;

        @Override
        public float current() {
            return this.tick + this.partial;
        }

        @Override
        public void tick() {
            this.tick++;
            this.exact = this.tick + this.partial;
        }

        @Override
        public boolean isActive() {
            return true;
        }

        @Override
        public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
            return value0;
        }

        @Override
        public void setupAnim(float tickDelta) {
            this.partial = tickDelta;
            this.exact = this.tick + this.partial;
        }
    }

    private static final class SteadyAnimation implements IAnimation {
        private final float x;

        private SteadyAnimation(float x) {
            this.x = x;
        }

        @Override
        public boolean isActive() {
            return true;
        }

        @Override
        public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
            return new Vec3f(this.x, 0.0F, 0.0F);
        }

        @Override
        public void setupAnim(float tickDelta) {
        }
    }

    private static final class Wait implements PeachZhuozhuoPlayerAnim.VisualWait {
        private final boolean bloom;
        private long received;
        private double start;
        private boolean waiting = true;

        private Wait(boolean bloom, long received, double start) {
            this.bloom = bloom;
            this.received = received;
            this.start = start;
        }

        @Override
        public boolean sameCategory(boolean bloomCategory) {
            return this.bloom == bloomCategory;
        }

        @Override
        public long receivedTick() {
            return this.waiting ? this.received : 0L;
        }

        @Override
        public boolean waiting() {
            return this.waiting;
        }

        @Override
        public void clearDelay(double now) {
            this.start = now;
            this.received = 0L;
            this.waiting = false;
        }

        @Override
        public void schedule(double startTick) {
            this.start = startTick;
        }

        @Override
        public void retainCarrier() {
        }
    }
}
