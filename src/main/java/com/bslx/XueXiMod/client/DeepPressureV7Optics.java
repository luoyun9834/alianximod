package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.shu.technique.release.domain.DomainSightStore;
import com.bslx.XueXiMod.shu.technique.release.domain.DomainVisual;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;

/** 深海重压 v7 的视觉时谱。只读客户端快照，不改领域寿命或体积。 */
public final class DeepPressureV7Optics {
    static final int[] BUILD = {0, 6, 10, 15, 21};
    static final int[] RELEASE = {181, 188, 194, 198};
    static final int[][] STEPS = {
            {0, 0, 0, 0},
            {1, 0, 0, 0},
            {1, 1, 0, 0},
            {1, 2, 1, 1},
            {1, 2, 3, 3},
            {1, 2, 4, 5}
    };

    private DeepPressureV7Optics() {
    }

    static boolean active(Minecraft minecraft) {
        if (minecraft.level == null) {
            return false;
        }
        long now = minecraft.level.getGameTime();
        for (DomainSightStore.Sight sight : DomainSightStore.all()) {
            if (sight.visual() == DomainVisual.PRESSURE && now < sight.visualEnd()) {
                return true;
            }
        }
        return false;
    }

    /** 返回浅、中、深、底四段的整数纹素。解除阶段按原段反向走，对齐后全零。 */
    public static int[] steps(long age) {
        if (age < 6L || age >= 198L) {
            return STEPS[0];
        }
        if (age >= 28L && age < 181L) {
            return STEPS[STEPS.length - 1];
        }
        if (age < 181L) {
            int index = 0;
            for (int mark : BUILD) {
                if (mark > 0 && age >= mark && index < STEPS.length - 1) {
                    index++;
                }
            }
            return STEPS[index];
        }
        int index = STEPS.length - 1;
        for (int mark : RELEASE) {
            if (age < mark) {
                break;
            }
            if (index > 0) {
                index--;
            }
        }
        return STEPS[index];
    }

    static float toe(long age, int seed) {
        int[] steps = steps(age);
        if (steps[3] < 5 || age < 28L || age >= 181L) {
            return 0f;
        }
        int slot = (int) Math.floorMod(age - 28L, 13L);
        boolean left = (slot % 2) == ((seed & 1));
        return left ? 1f : -1f;
    }

    static void write(float[] target, int slot, DomainSightStore.Sight sight, long now) {
        AABB box = sight.bounds();
        long age = Math.max(0L, Math.min(199L, now - sight.visualOrigin()));
        int[] steps = steps(age);
        int base = slot * 12;
        target[base] = (float) box.minX;
        target[base + 1] = (float) box.minY;
        target[base + 2] = (float) box.minZ;
        target[base + 3] = (float) box.maxX;
        target[base + 4] = (float) box.maxY;
        target[base + 5] = (float) box.maxZ;
        target[base + 6] = steps[0];
        target[base + 7] = steps[1];
        target[base + 8] = steps[2];
        target[base + 9] = steps[3];
        target[base + 10] = toe(age, sight.animSeed());
        target[base + 11] = 0f;
    }
}
