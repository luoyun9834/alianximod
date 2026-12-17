package com.bslx.XueXiMod.terrain;

import com.bslx.XueXiMod.XueXiMod;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 临时土垄的实体类型。构造放进注册供应器，只由模组入口挂接一次。
 */
public final class EarthRidgeTypes {
    public static final String ENTITY_ID = "earth_ridge";
    public static final DeferredRegister<EntityType<?>> TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, XueXiMod.MOD_ID);
    public static final RegistryObject<EntityType<EarthRidgeHost>> RIDGE =
            TYPES.register(ENTITY_ID, () -> EntityType.Builder
                    .<EarthRidgeHost>of(EarthRidgeHost::new, MobCategory.MISC)
                    .sized(1.0F, 1.0F)
                    .clientTrackingRange(64)
                    .updateInterval(10)
                    .fireImmune()
                    .noSave()
                    .noSummon()
                    .build(ENTITY_ID));

    private EarthRidgeTypes() {
    }

    public static void register(IEventBus eventBus) {
        TYPES.register(eventBus);
    }

    public static boolean ready() {
        return RIDGE.isPresent();
    }

    public static EntityType<EarthRidgeHost> ridge() {
        if (!RIDGE.isPresent()) {
            return null;
        }
        return RIDGE.get();
    }
}
