package com.bslx.XueXiMod.network;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.animation.runtime.ActionRuntime;
import com.bslx.XueXiMod.animation.runtime.DaojueActionIds;
import com.bslx.XueXiMod.animation.runtime.SkeletalActionCatalog;
import com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseLibrary;
import com.bslx.XueXiMod.item.DaojueChargeStaff;
import com.bslx.XueXiMod.item.StaffSkills;
import com.bslx.XueXiMod.player.PlayerShuData;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueAccess;
import com.bslx.XueXiMod.shu.TechniqueManager;
import com.bslx.XueXiMod.skill.Skill;
import com.bslx.XueXiMod.shu.technique.chain.ChainScheduler;
import com.bslx.XueXiMod.shu.technique.release.momentum.ChargeGate;
import com.bslx.XueXiMod.shu.technique.release.water.CarrierWatch;
import com.bslx.XueXiMod.shu.technique.release.water.CastSource;
import com.bslx.XueXiMod.shu.technique.release.water.WaterBeatBridge;
import com.bslx.XueXiMod.shu.technique.release.castpose.DaojueCastPose;

import com.bslx.XueXiMod.player.ManaPaymentReceipt;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;

/**
 * 标记测试法杖的试玩蓄力。按下播起势，满 21 服务端拍后接护诀；
 * 真实松键才走原来的施法链，失败和中断只清这一次。
 */
public final class DaojueChargeSession {
    static final int HOLD_READY_TICKS = 21;

    private static final ConcurrentHashMap<UUID, Session> SESSIONS = new ConcurrentHashMap<>();

    private DaojueChargeSession() {
    }

    public static boolean begin(ServerPlayer player, int slot) {
        if (!markedCarrier(player, slot)) {
            return false;
        }
        HoldRepeat.drop(player, slot);
        if (!chargeReady(player, slot)) {
            return true;
        }
        retire(player.getUUID(), false, null);
        CastSource source = WaterBeatBridge.capture(player, slot);
        int epoch = ChargeGate.epoch(player.getUUID());
        Session session = new Session(player, slot, source, epoch);
        SESSIONS.put(player.getUUID(), session);
        play(session, player, DaojueActionIds.RISE);
        int readyTick = player.getServer().getTickCount() + HOLD_READY_TICKS;
        ChainScheduler.schedule(player.getServer(), readyTick, () -> promote(player.getUUID(), session.sessionId, readyTick));
        return true;
    }

    public static void release(ServerPlayer player, int slot, boolean realRelease) {
        Session session = player == null ? null : SESSIONS.get(player.getUUID());
        if (session == null || session.slot != slot) {
            return;
        }
        if (!realRelease || !same(player, session) || session.serverTick(player) < session.readyTick) {
            retire(player.getUUID(), true, session);
            return;
        }
        retire(player.getUUID(), false, session);
        int markId = DaojueCastPose.openRelease(player);
        if (markId == 0) {
            stopOwned(player, session);
            return;
        }
        boolean published = false;
        try {
            published = SkillUsePacket.offer(player, slot, true, true);
        } finally {
            boolean finishedNow = DaojueCastPose.holders(markId) == 0;
            if (finishedNow) {
                boolean released = actuallyPublished(published, markId);
                DaojueCastPose.close(markId);
                if (!released) {
                    stopOwned(player, session);
                }
            } else {
                ChainScheduler.schedule(player.getServer(), player.getServer().getTickCount() + 1, () -> finishRelease(player.getUUID(), session, markId));
            }
        }
    }

    /** offer 返回真只表示继续按住或重试。真实发布必须已经记到扣费并播过敕出。 */
    private static boolean actuallyPublished(boolean offerKept, int markId) {
        ManaPaymentReceipt receipt = DaojueCastPose.receipt(markId);
        return offerKept && receipt != null && DaojueCastPose.played(markId);
    }

    private static void finishRelease(UUID playerId, Session session, int markId) {
        if (DaojueCastPose.holders(markId) > 0) {
            MinecraftServer server = session == null ? null : session.server;
            if (server != null) {
                ChainScheduler.schedule(server, server.getTickCount() + 1, () -> finishRelease(playerId, session, markId));
            }
            return;
        }
        boolean released = actuallyPublished(true, markId);
        DaojueCastPose.close(markId);
        if (released || session == null || session.server == null) {
            return;
        }
        ServerPlayer player = session.server.getPlayerList().getPlayer(playerId);
        stopOwned(player, session);
    }

    public static void end(ServerPlayer player, boolean stopPose) {
        if (player == null) {
            return;
        }
        retire(player.getUUID(), stopPose, null);
    }

    public static boolean holding(ServerPlayer player) {
        Session session = player == null ? null : SESSIONS.get(player.getUUID());
        return session != null && session.holding;
    }

    private static void retire(UUID playerId, boolean stopPose, Session expected) {
        if (playerId == null) {
            return;
        }
        Session removed = expected == null ? SESSIONS.remove(playerId) : removeExact(playerId, expected);
        if (removed == null || !stopPose || removed.server == null) {
            return;
        }
        ServerPlayer player = removed.server.getPlayerList().getPlayer(playerId);
        if (player != null) {
            stopOwned(player, removed);
        }
    }

    private static Session removeExact(UUID playerId, Session expected) {
        return SESSIONS.remove(playerId, expected) ? expected : null;
    }

    private static void promote(UUID playerId, long sessionId, int readyTick) {
        Session session = SESSIONS.get(playerId);
        if (session == null || session.sessionId != sessionId || session.holding) {
            return;
        }
        MinecraftServer server = session.server;
        ServerPlayer player = server == null ? null : server.getPlayerList().getPlayer(playerId);
        if (!same(player, session) || session.serverTick(player) < readyTick) {
            retire(playerId, player != null, session);
            return;
        }
        ActionRuntime.Receipt current = ActionRuntime.inspectReceipt(player);
        boolean riseStillOwned = current != null && current.accepted()
                && current.sequence() == session.poseSequence
                && DaojueActionIds.RISE.equals(current.actionId());
        boolean riseFinishedNaturally = current == null
                && ActionRuntime.matchesTerminal(player, session.poseSequence, DaojueActionIds.RISE);
        if (session.poseAccepted && !riseStillOwned && !riseFinishedNaturally) {
            retire(playerId, false, session);
            return;
        }
        session.holding = true;
        play(session, player, DaojueActionIds.HOLD);
    }

    private static boolean markedCarrier(ServerPlayer player, int slot) {
        if (player == null || slot != 0 || player.getServer() == null || !player.isAlive()) {
            return false;
        }
        ItemStack stack = player.getMainHandItem();
        return DaojueChargeStaff.marked(stack);
    }

    private static boolean chargeReady(ServerPlayer player, int slot) {
        ItemStack stack = player.getMainHandItem();
        Skill skill = StaffSkills.asSkill(stack);
        if (skill == null || StaffSkills.castRefusal(player, stack) != null
                || HeldSwordGate.refusal(stack, skill.getTechniques()) != null) {
            return false;
        }
        Technique missile = TechniqueManager.getById(DaojueChargeStaff.MISSILE);
        PlayerShuData learned = PlayerShuData.get(player);
        return missile != null && learned.hasLearned(missile.getId()) && learned.isUnlocked(missile)
                && TechniqueAccess.skillAllowed(skill)
                && ChainAdmission.refusal(skill.getTechniques()) == null
                && !CastCooldown.busy(player, stack, slot);
    }

    private static boolean same(ServerPlayer player, Session session) {
        if (!markedCarrier(player, session.slot) || !ChargeGate.same(player.getUUID(), session.epoch)) {
            return false;
        }
        if (player.level().dimension() != session.dimension || player.getInventory().selected != session.selectedSlot) {
            return false;
        }
        ItemStack stack = player.getItemInHand(InteractionHand.MAIN_HAND);
        CarrierWatch.observe(player.getUUID(), stack, player.getInventory().selected);
        return CarrierWatch.allows(player.getUUID(), session.source);
    }

    private static void play(Session session, ServerPlayer player, net.minecraft.resources.ResourceLocation actionId) {
        if (!trackReady(actionId)) {
            return;
        }
        try {
            ActionRuntime.Receipt receipt = ActionRuntime.play(
                    player, actionId, 1.0F, DaojueActionIds.loops(actionId), player.getYRot(), null);
            if (receipt.accepted()) {
                session.poseSequence = receipt.sequence();
                session.poseAction = receipt.actionId();
                session.poseAccepted = true;
            }
        } catch (RuntimeException ignored) {
            // 视觉失败不改变原来的施法结果。
        }
    }

    private static void stopOwned(ServerPlayer player, Session session) {
        if (player == null || session == null) {
            return;
        }
        ActionRuntime.Receipt current = ActionRuntime.inspectReceipt(player);
        if (current == null || !current.accepted() || current.sequence() != session.poseSequence
                || current.actionId() == null || !current.actionId().equals(session.poseAction)) {
            return;
        }
        if (!DaojueActionIds.RISE.equals(current.actionId()) && !DaojueActionIds.HOLD.equals(current.actionId())) {
            return;
        }
        ActionRuntime.stop(player);
    }

    private static boolean trackReady(net.minecraft.resources.ResourceLocation actionId) {
        if (!SkeletalActionCatalog.registered(actionId)) {
            return false;
        }
        if (!FMLEnvironment.dist.isClient()) {
            return true;
        }
        return SkeletalPoseLibrary.bound(actionId);
    }
 
    private static final class Session {
        private static long NEXT = 1L;

        private final long sessionId;
        private final UUID playerId;
        private final MinecraftServer server;
        private final int slot;
        private final int selectedSlot;
        private final CastSource source;
        private final int epoch;
        private final ResourceKey<Level> dimension;
        private final int readyTick;
        private volatile boolean holding;
        private volatile long poseSequence;
        private volatile net.minecraft.resources.ResourceLocation poseAction;
        private volatile boolean poseAccepted;

        private Session(ServerPlayer player, int slot, CastSource source, int epoch) {
            this.sessionId = NEXT++;
            this.playerId = player.getUUID();
            this.server = player.getServer();
            this.slot = slot;
            this.selectedSlot = player.getInventory().selected;
            this.source = source;
            this.epoch = epoch;
            this.dimension = player.level().dimension();
            this.readyTick = player.getServer().getTickCount() + HOLD_READY_TICKS;
        }

        private int serverTick(ServerPlayer player) {
            return player.getServer() == null ? 0 : player.getServer().getTickCount();
        }
    }

    @Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID)
    public static final class Events {
        private Events() {
        }

        @SubscribeEvent
        public static void onServerTick(TickEvent.ServerTickEvent event) {
            if (event.phase != TickEvent.Phase.END || SESSIONS.isEmpty()) {
                return;
            }
            for (Session session : java.util.List.copyOf(SESSIONS.values())) {
                ServerPlayer player = session.server == null ? null : session.server.getPlayerList().getPlayer(session.playerId);
                if (player == null) {
                    SESSIONS.remove(session.playerId, session);
                    continue;
                }
                if (!same(player, session)) {
                    retire(session.playerId, true, session);
                }
            }
        }
    }
}
