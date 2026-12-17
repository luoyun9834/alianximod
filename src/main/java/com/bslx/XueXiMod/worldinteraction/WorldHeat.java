package com.bslx.XueXiMod.worldinteraction;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.UUID;

/** 热地公共入口。落点、查询和消耗都读同一份热地状态。 */
public final class WorldHeat {
    private WorldHeat() {
    }

    public static void hit(WorldImpact impact) {
        HeatRuntime.SHARED.accept(impact);
    }

    static void hit(WorldImpact impact, HeatPlans.Focus focus, int interval) {
        HeatRuntime.SHARED.accept(impact, focus, interval, null);
    }

    static void hit(WorldImpact impact, HeatRing.Budget budget) {
        HeatRuntime.SHARED.accept(impact, null, 0, budget);
    }

    public static boolean hot(ServerLevel level, UUID owner, BlockPos ground) {
        return HeatRuntime.SHARED.hot(level, owner, ground);
    }

    public static boolean canCool(ServerLevel level, UUID owner, BlockPos ground) {
        return HeatRuntime.SHARED.canCool(level, owner, ground);
    }

    public static boolean cool(ServerLevel level, UUID owner, BlockPos ground) {
        return HeatRuntime.SHARED.cool(level, owner, ground);
    }
}
