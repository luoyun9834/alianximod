package com.bslx.XueXiMod.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读取本拍是否按下跳跃，不改移动。 */
@Mixin(LivingEntity.class)
public interface StillnessJumpAccess {
    @Accessor("jumping")
    boolean xuexiStillnessJumping();
}
