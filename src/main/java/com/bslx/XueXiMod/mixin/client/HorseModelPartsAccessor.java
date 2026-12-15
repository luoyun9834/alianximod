package com.bslx.XueXiMod.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.model.HorseModel;
import net.minecraft.client.model.geom.ModelPart;

@Mixin(HorseModel.class)
public interface HorseModelPartsAccessor {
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

    @Accessor("rightHindBabyLeg")
    ModelPart xuexiRightHindBabyLeg();

    @Accessor("leftHindBabyLeg")
    ModelPart xuexiLeftHindBabyLeg();

    @Accessor("rightFrontBabyLeg")
    ModelPart xuexiRightFrontBabyLeg();

    @Accessor("leftFrontBabyLeg")
    ModelPart xuexiLeftFrontBabyLeg();
}
