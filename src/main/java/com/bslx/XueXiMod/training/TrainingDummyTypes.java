package com.bslx.XueXiMod.training;

import com.bslx.XueXiMod.XueXiMod;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** 测试假人实体登记。保存且不随距离卸载。 */
public final class TrainingDummyTypes {
    public static final String ENTITY_ID = "training_dummy";

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, XueXiMod.MOD_ID);

    public static final RegistryObject<EntityType<TrainingDummyEntity>> TRAINING_DUMMY =
            ENTITY_TYPES.register(ENTITY_ID, () -> EntityType.Builder
                    .<TrainingDummyEntity>of(TrainingDummyEntity::new, MobCategory.CREATURE)
                    .sized(0.7F, 1.8F)
                    .clientTrackingRange(10)
                    .updateInterval(3)
                    .build(ENTITY_ID));

    private TrainingDummyTypes() {
    }

    public static void register(IEventBus eventBus) {
        ENTITY_TYPES.register(eventBus);
    }
}
