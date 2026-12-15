package com.bslx.XueXiMod.shu;

import com.bslx.XueXiMod.XueXiMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** 凝锋 v8 的两次原声。音量和音高保持原样，不另加随机。 */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, XueXiMod.MOD_ID);
    public static final RegistryObject<SoundEvent> CONDENSED_EDGE_RELEASE = register("condensed_edge_v8.edge_release");
    public static final RegistryObject<SoundEvent> CONDENSED_EDGE_CUTOFF = register("condensed_edge_v8.edge_cutoff");
    public static final RegistryObject<SoundEvent> SEQUENTIAL_AMPLIFY_L1 = register("sequential_amplify.accent_l1");
    public static final RegistryObject<SoundEvent> SEQUENTIAL_AMPLIFY_L2 = register("sequential_amplify.accent_l2");
    public static final RegistryObject<SoundEvent> SEQUENTIAL_AMPLIFY_L3 = register("sequential_amplify.accent_l3");
    public static final RegistryObject<SoundEvent> SEQUENTIAL_AMPLIFY_L4 = register("sequential_amplify.accent_l4");

    private ModSounds() {
    }

    public static void register(IEventBus bus) {
        SOUND_EVENTS.register(bus);
    }

    private static RegistryObject<SoundEvent> register(String path) {
        ResourceLocation location = ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, path);
        return SOUND_EVENTS.register(path, () -> SoundEvent.createFixedRangeEvent(location, 16.0F));
    }
}
