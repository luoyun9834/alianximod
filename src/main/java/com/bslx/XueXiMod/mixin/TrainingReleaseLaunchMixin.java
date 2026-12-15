package com.bslx.XueXiMod.mixin;

import com.bslx.XueXiMod.training.TrainingShotScope;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 弓和三叉戟的 releaseUsing 第一参数就是当时正在使用的那一件，不区分主副手。 */
@Mixin({BowItem.class, TridentItem.class})
public class TrainingReleaseLaunchMixin {
    @Inject(method = "releaseUsing", at = @At("HEAD"))
    private void xuexiBeginLaunch(ItemStack stack, Level level, LivingEntity living, int timeLeft, CallbackInfo callback) {
        TrainingShotScope.begin(stack);
    }

    @Inject(method = "releaseUsing", at = @At("RETURN"))
    private void xuexiEndLaunch(ItemStack stack, Level level, LivingEntity living, int timeLeft, CallbackInfo callback) {
        TrainingShotScope.end();
    }
}
