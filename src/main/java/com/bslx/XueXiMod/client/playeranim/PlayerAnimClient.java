package com.bslx.XueXiMod.client.playeranim;

import java.util.UUID;
import java.util.Objects;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.network.PlayerAnimSyncS2CPacket;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** 客户端登记三层架子，并接收服务端的轻量动作指令。 */
public final class PlayerAnimClient {
    public static final ResourceLocation RIG_ID =
            ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "player_anim_rig");

    private static boolean registered;

    private PlayerAnimClient() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        com.bslx.XueXiMod.client.umbrella.UmbrellaPose.register();
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(
                RIG_ID,
                1000,
                animatedPlayer -> {
                    Objects.requireNonNull(animatedPlayer);
                    return new PlayerAnimRig(animatedPlayer);
                });
    }

    public static void accept(PlayerAnimSyncS2CPacket packet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || packet == null || !packet.valid()) {
            return;
        }
        Entity entity = minecraft.level.getEntity(packet.entityId());
        if (!(entity instanceof AbstractClientPlayer animatedPlayer)) {
            return;
        }
        IAnimation stored = PlayerAnimationAccess.getPlayerAssociatedData(animatedPlayer).get(RIG_ID);
        if (stored instanceof PlayerAnimRig rig) {
            rig.play(packet, animatedPlayer);
        }
    }

    /** 新轨道正在驱动这名玩家时，旧桃花写骨和手臂覆写让位。 */
    public static boolean driving(Player player) {
        if (!(player instanceof AbstractClientPlayer animatedPlayer)) {
            return false;
        }
        IAnimation stored = PlayerAnimationAccess.getPlayerAssociatedData(animatedPlayer).get(RIG_ID);
        return stored instanceof PlayerAnimRig rig && rig.isActive();
    }

    /** 当前桃花攻击离接触帧还剩多少游戏 tick。没有匹配动作时不推迟特效。 */
    public static float peachContactRemainingTicks(UUID casterId, boolean bloomOnly) {
        PlayerAnimRig rig = rig(player(casterId));
        return rig == null ? 0.0F : rig.peachContactRemaining(bloomOnly);
    }

    /** 桃花攻击的采样精确 tick 落在接触帧前后 2 tick 时，游瓣拖尾才采样。 */
    public static boolean inPeachSwingSnap(Player player) {
        PlayerAnimRig rig = rig(player);
        return rig != null && rig.peachSwingSnap();
    }

    /** 断潮或斩击主动作已经开始时，返回这次播放经过的秒数。停播、抢占或结束后为 -1。 */
    public static float swordElapsed(Player player, ResourceLocation actionId) {
        if (!(player instanceof AbstractClientPlayer animatedPlayer) || actionId == null) {
            return -1.0F;
        }
        IAnimation stored = PlayerAnimationAccess.getPlayerAssociatedData(animatedPlayer).get(RIG_ID);
        if (!(stored instanceof PlayerAnimRig rig)) {
            return -1.0F;
        }
        return rig.swordElapsed(actionId);
    }

    /** 另一条剑术占有正在绘制时，这条旧采样让出身体和手，特效时钟不在这里停。 */
    public static boolean blocksLegacy(Player player, ResourceLocation legacyAction) {
        if (!(player instanceof AbstractClientPlayer animatedPlayer) || legacyAction == null) {
            return false;
        }
        IAnimation stored = PlayerAnimationAccess.getPlayerAssociatedData(animatedPlayer).get(RIG_ID);
        return stored instanceof PlayerAnimRig rig && rig.blocks(legacyAction);
    }

    /** 当前主动作正是这一条，并且它的时钟还在走。别的层在播不算。 */
    public static boolean ownsLegacy(Player player, ResourceLocation legacyAction) {
        if (!(player instanceof AbstractClientPlayer animatedPlayer) || legacyAction == null) {
            return false;
        }
        IAnimation stored = PlayerAnimationAccess.getPlayerAssociatedData(animatedPlayer).get(RIG_ID);
        return stored instanceof PlayerAnimRig rig && rig.owns(legacyAction);
    }

    public static void claimCooperative(Player player, ResourceLocation legacyAction) {
        if (!(player instanceof AbstractClientPlayer animatedPlayer)) {
            return;
        }
        IAnimation stored = PlayerAnimationAccess.getPlayerAssociatedData(animatedPlayer).get(RIG_ID);
        if (stored instanceof PlayerAnimRig rig) {
            rig.claimCooperative(legacyAction);
        }
    }

    public static void releaseCooperative(Player player, ResourceLocation legacyAction) {
        if (!(player instanceof AbstractClientPlayer animatedPlayer)) {
            return;
        }
        IAnimation stored = PlayerAnimationAccess.getPlayerAssociatedData(animatedPlayer).get(RIG_ID);
        if (stored instanceof PlayerAnimRig rig) {
            rig.releaseCooperative(legacyAction);
        }
    }

    /** 当前帧前臂只有一条可弯曲轴时，旧分段手臂让给 Player Animator。 */
    public static boolean consumesForearm(Player player) {
        if (!(player instanceof AbstractClientPlayer animatedPlayer)) {
            return false;
        }
        IAnimation stored = PlayerAnimationAccess.getPlayerAssociatedData(animatedPlayer).get(RIG_ID);
        return stored instanceof PlayerAnimRig rig && rig.consumesForearm();
    }

    /**
     * 当前有效手臂采样是否全部来自桃花六式专属第一人称轨。
     * 查询不推进动画，也不采样骨骼。
     */
    public static boolean fpAnchorFor(Player player) {
        if (!(player instanceof AbstractClientPlayer animatedPlayer)) {
            return false;
        }
        IAnimation stored = PlayerAnimationAccess.getPlayerAssociatedData(animatedPlayer).get(RIG_ID);
        return stored instanceof PlayerAnimRig rig && rig.peachFpAnchored();
    }

    private static PlayerAnimRig rig(Player player) {
        if (!(player instanceof AbstractClientPlayer animatedPlayer)) {
            return null;
        }
        IAnimation stored = PlayerAnimationAccess.getPlayerAssociatedData(animatedPlayer).get(RIG_ID);
        return stored instanceof PlayerAnimRig found ? found : null;
    }

    private static Player player(UUID casterId) {
        if (casterId == null) {
            return null;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return null;
        }
        for (Player candidate : minecraft.level.players()) {
            if (casterId.equals(candidate.getUUID())) {
                return candidate;
            }
        }
        return null;
    }
}
