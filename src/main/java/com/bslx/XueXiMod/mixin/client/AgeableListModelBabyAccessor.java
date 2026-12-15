package com.bslx.XueXiMod.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.model.AgeableListModel;

@Mixin(AgeableListModel.class)
public interface AgeableListModelBabyAccessor {
    @Accessor("babyBodyScale")
    float xuexiBabyBodyScale();

    @Accessor("bodyYOffset")
    float xuexiBodyYOffset();
}
