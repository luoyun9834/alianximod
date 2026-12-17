package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.network.prison.PrisonSyncPacket;
import com.bslx.XueXiMod.shu.balance.BalanceSyncPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * 网络通道注册
 * 登记顺序：SkillUsePacket（技使用）、ShuSyncPacket（术数据同步）、
 * OpenShuGuiPacket（打开术管理）、ImprintPacket（刻印确认）
 */
public class ModNetwork {
    private static final String PROTOCOL_VERSION = "28";
    public static final String PROTOCOL = PROTOCOL_VERSION;

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    static String protocolVersion() {
        return PROTOCOL_VERSION;
    }

    public static void sendToPlayer(ServerPlayer player, Object message) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message);
    }

    public static void register() {
        SkillUsePacket.register(CHANNEL, 0);
        ShuSyncPacket.register(CHANNEL, 1);
        OpenShuGuiPacket.register(CHANNEL, 2);
        ImprintPacket.register(CHANNEL, 3);
        SkillAssemblyPacket.register(CHANNEL, 4);
        BoundSkillSyncPacket.register(CHANNEL, 5);
        WaterMomentumNotice.register(CHANNEL, 6);
        GuardSyncPacket.register(CHANNEL, 7);
        DomainSyncPacket.register(CHANNEL, 8);
        ActionSyncS2CPacket.register(CHANNEL, 9);
        PrisonSyncPacket.register(CHANNEL, 10);
        FireVisualPacket.register(CHANNEL, 11);
        FireSeedVisualPacket.register(CHANNEL, 12);
        LiaoliRingPacket.register(CHANNEL, 13);
        NetherDomainSync.register(CHANNEL, 14);
        BalanceSyncPacket.register(CHANNEL, 15);
        ClonePresentationS2CPacket.register(CHANNEL, 16);
        CooperativeActionS2CPacket.register(CHANNEL, 17);
        FlowIntentS2CPacket.register(CHANNEL, 18);
        FlowMoveC2SPacket.register(CHANNEL, 19);
        FlowCorrectionS2CPacket.register(CHANNEL, 20);
        FlowCorrectionAckC2SPacket.register(CHANNEL, 21);
        SuihuaSyncPacket.register(CHANNEL, 22);
        DaozhangActionPacket.register(CHANNEL, 23);
        DaozhangSyncPacket.register(CHANNEL, 24);
        SwordGuardContactPacket.register(CHANNEL, 25);
        TrainingDummyReportPacket.register(CHANNEL, 26);
        TrainingDummyDpsPacket.register(CHANNEL, 29);
        TrainingDetailPacket.register(CHANNEL, 46);
        TrainingAimLockPacket.register(CHANNEL, 27);
        WaterWaveVisualPacket.register(CHANNEL, 28);
        WaterDisperseVisualPacket.register(CHANNEL, 30);
        GuidedReleaseVisualPacket.register(CHANNEL, 31);
        VineMarkVisualPacket.register(CHANNEL, 32);
        VineMarkLitterPacket.register(CHANNEL, 33);
        RoseThornWhipVisualPacket.register(CHANNEL, 34);
        RoseThornDrawVisualPacket.register(CHANNEL, 35);
        ObliqueSlashFpS2CPacket.register(CHANNEL, 36);
        RoseBriarBloomVisualPacket.register(CHANNEL, 37);
        TidebreakFpS2CPacket.register(CHANNEL, 38);
        SequentialAmplifyVisualPacket.register(CHANNEL, 39);
        PeachZhuozhuoVisualPacket.register(CHANNEL, 40);
        PeachFlyingVisualPacket.register(CHANNEL, 41);
        PeachGatheredVisualPacket.register(CHANNEL, 44);
        PeachSnapVisualPacket.register(CHANNEL, 45);
        PeachFirstPersonSwingPacket.register(CHANNEL, 42);
        PlayerAnimSyncS2CPacket.register(CHANNEL, 43);
        InsightActionPacket.register(CHANNEL, 47);
        CastCooldownSyncPacket.register(CHANNEL, 48);
        UmbrellaVisual.register(CHANNEL, 49);
    }
}
