package com.bslx.XueXiMod.mixin;

import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 只读取弹体自己的拾取物品，不改发射。 */
@Mixin(AbstractArrow.class)
public interface AbstractArrowPickupAccess {
    @Invoker("getPickupItem")
    ItemStack xuexiPickupItem();
}
