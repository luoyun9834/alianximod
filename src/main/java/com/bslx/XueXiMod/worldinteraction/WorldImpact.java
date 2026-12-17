package com.bslx.XueXiMod.worldinteraction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** 一次已确认的真实地形接触。承托块和命中面都来自碰撞结果。 */
public record WorldImpact(ServerLevel level, ServerPlayer owner, BlockPos pos, Direction face, Vec3 point,
                           Vec3 forward, boolean manual, UUID member, String technique, int stage, boolean seeded) {
    public WorldImpact {
        if (level == null || owner == null || pos == null || face == null || point == null || forward == null
                || member == null || technique == null || technique.isBlank() || stage < 1 || stage > 3) {
            throw new IllegalArgumentException("世界接触缺少世界、施术者、承托块、命中面、成员或档位");
        }
    }
}
