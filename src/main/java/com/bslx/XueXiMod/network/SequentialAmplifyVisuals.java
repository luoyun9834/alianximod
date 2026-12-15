package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.shu.ModSounds;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.registries.RegistryObject;

/** 按逻辑攻击首份冻结的递势序号发一次短光和一声泛音。L0 不加光也不加声。 */
public final class SequentialAmplifyVisuals {
    private SequentialAmplifyVisuals() {
    }

    public static void publish(ServerPlayer player, int sequence) {
        if (player == null || sequence < 1 || sequence > 4) {
            return;
        }
        SequentialAmplifyVisualPacket.send(player, sequence);
        RegistryObject<SoundEvent> accent = accent(sequence);
        SoundEvent sound = accent == null ? null : accent.get();
        if (sound == null) {
            return;
        }
        player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                sound, SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    private static RegistryObject<SoundEvent> accent(int sequence) {
        return switch (sequence) {
            case 1 -> ModSounds.SEQUENTIAL_AMPLIFY_L1;
            case 2 -> ModSounds.SEQUENTIAL_AMPLIFY_L2;
            case 3 -> ModSounds.SEQUENTIAL_AMPLIFY_L3;
            case 4 -> ModSounds.SEQUENTIAL_AMPLIFY_L4;
            default -> null;
        };
    }
}
