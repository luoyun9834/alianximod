package com.bslx.XueXiMod.mixin;

import com.bslx.XueXiMod.shu.technique.release.fire.PeriodicBurn;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 只包原版实体周期。火方块和熔岩的 {@code on_fire} 不在这一层里。 */
@Mixin(Entity.class)
public abstract class PeriodicBurnTickMixin {
    @Inject(method = "baseTick", at = @At("HEAD"))
    private void xuexiEnterPeriodicBurn(CallbackInfo callback) {
        PeriodicBurn.enterVanillaTick();
    }

    @Inject(method = "baseTick", at = @At("RETURN"))
    private void xuexiExitPeriodicBurn(CallbackInfo callback) {
        PeriodicBurn.exitVanillaTick();
    }
}
