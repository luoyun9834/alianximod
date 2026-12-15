package com.bslx.XueXiMod.mixin;

import com.bslx.XueXiMod.status.wood.peach.PeachAttackGuard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 本机 1.20.1-47.3.33：{@code hurtAndBreak} 先跳过客户端、创造和不可损耗，
 * 再走 {@code Item.damageItem}。正净损耗只在耐久附魔写回参数之后、
 * {@code setDamageValue} 之前代付；同一次挥击的后续 {@code hurt} 不再掷。
 */
@Mixin(ItemStack.class)
public abstract class PeachSwordDurabilityMixin {
    @Inject(method = "hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V",
            at = @At("HEAD"))
    private void xuexiNotePeachDurability(int amount, LivingEntity entity, java.util.function.Consumer<LivingEntity> broken,
                                          CallbackInfo callback) {
        if (amount <= 0 || entity == null || entity.level().isClientSide()) {
            return;
        }
        PeachAttackGuard.noteDurabilityAttempt((ItemStack) (Object) this, entity);
    }

    @Inject(method = "hurt(ILnet/minecraft/util/RandomSource;Lnet/minecraft/server/level/ServerPlayer;)Z",
            at = @At("HEAD"), cancellable = true)
    private void xuexiPeachOneDurabilityRoll(int amount, RandomSource random, ServerPlayer user,
                                             CallbackInfoReturnable<Boolean> callback) {
        if (amount <= 0 || user == null || random == null) {
            return;
        }
        if (PeachAttackGuard.blockRepeatDurabilityRoll((ItemStack) (Object) this, user)) {
            callback.setReturnValue(false);
        }
    }

    @Inject(method = "hurt(ILnet/minecraft/util/RandomSource;Lnet/minecraft/server/level/ServerPlayer;)Z",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/advancements/critereon/ItemDurabilityTrigger;trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;I)V"),
            cancellable = true)
    private void xuexiPeachPayBeforeDamage(int amount, RandomSource random, ServerPlayer user,
                                           CallbackInfoReturnable<Boolean> callback) {
        if (amount <= 0 || user == null || random == null) {
            return;
        }
        if (PeachAttackGuard.suppressVanillaDurability((ItemStack) (Object) this, user)) {
            callback.setReturnValue(false);
        }
    }
}
