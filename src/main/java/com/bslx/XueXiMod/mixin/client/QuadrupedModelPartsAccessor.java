package com.bslx.XueXiMod.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.model.QuadrupedModel;
import net.minecraft.client.model.geom.ModelPart;

@Mixin(QuadrupedModel.class)
public interface QuadrupedModelPartsAccessor {
    @Accessor("body")
    ModelPart xuexiBody();

    @Accessor("rightHindLeg")
    ModelPart xuexiRightHindLeg();

    @Accessor("leftHindLeg")
    ModelPart xuexiLeftHindLeg();

    @Accessor("rightFrontLeg")
    ModelPart xuexiRightFrontLeg();

    @Accessor("leftFrontLeg")
    ModelPart xuexiLeftFrontLeg();
}
