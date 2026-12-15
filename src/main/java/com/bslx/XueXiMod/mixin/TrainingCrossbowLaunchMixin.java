package com.bslx.XueXiMod.mixin;

import com.bslx.XueXiMod.training.TrainingShotScope;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 弩的 performShooting 收到的就是当前手上那张弩。 */
@Mixin(CrossbowItem.class)
public class TrainingCrossbowLaunchMixin {
    @Inject(method = "performShooting", at = @At("HEAD"))
    private static void xuexiBeginLaunch(Level level, LivingEntity shooter, InteractionHand hand, ItemStack crossbow,
                                         float velocity, float inaccuracy, CallbackInfo callback) {
        TrainingShotScope.begin(crossbow);
    }

    @Inject(method = "performShooting", at = @At("RETURN"))
    private static void xuexiEndLaunch(Level level, LivingEntity shooter, InteractionHand hand, ItemStack crossbow,
                                       float velocity, float inaccuracy, CallbackInfo callback) {
        TrainingShotScope.end();
    }
}
