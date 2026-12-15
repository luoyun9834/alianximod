package com.bslx.XueXiMod.client.action.cooperative;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.client.action.ActionRenderClock;
import com.bslx.XueXiMod.client.playeranim.PlayerAnimClient;
import com.bslx.XueXiMod.network.CooperativeActionS2CPacket;
import com.bslx.XueXiMod.shu.technique.release.clone.core.CloneEntity;
import com.bslx.XueXiMod.shu.technique.release.clone.core.CloneKind;
import com.bslx.XueXiMod.shu.technique.release.clone.core.CloneLifeState;
import com.bslx.XueXiMod.shu.technique.release.clone.core.PresentationKey;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.CooperativeActionIds;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.CooperativeStructureLimits;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.FamilyKey;
import com.bslx.XueXiMod.shu.technique.release.cooperative.api.WeaponDisplaySnapshot;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 每个演员只保留最新序号。旧停止不能清掉更新的动作，迟到包按服务器开始刻快进。
 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class CooperativeActionViews {
    private static final int CACHE_CAP = CooperativeStructureLimits.ACTIVE_FAMILY_CAP * 2;
    private static final int UNSEEN_GRACE_TICKS = 20;
    /** 同一把钟时，收包世界时间与服务器开始刻只差网络延迟。世界年龄和服务器开机刻会差很远。 */
    private static final long SAME_CLOCK_SKEW_TICKS = 200L;
    private static final Map<UUID, View> VIEWS = new LinkedHashMap<>();

    private CooperativeActionViews() {
    }

    public static void accept(CooperativeActionS2CPacket packet) {
        if (packet == null || !packet.valid()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.level == null || !minecraft.level.dimension().equals(packet.dimension())) {
            return;
        }
        if (packet.kind() == CooperativeActionS2CPacket.STOP) {
            stop(packet);
            return;
        }
        if (packet.kind() != CooperativeActionS2CPacket.START && packet.kind() != CooperativeActionS2CPacket.TRACKING) {
            return;
        }
        Entity actor = minecraft.level.getEntity(packet.entityId());
        if (actor != null && !packet.actorId().equals(actor.getUUID())) {
            return;
        }
        View view = new View(packet, minecraft.level.getGameTime());
        if (expired(view, view.receivedTick) || (actor != null && !pendingSpawn(actor) && !matches(view, actor))) {
            return;
        }
        View current = VIEWS.get(packet.actorId());
        if (current != null && (!current.family.serverSession().equals(packet.serverSession())
                || packet.sequence() <= current.sequence)) {
            return;
        }
        if (current != null && !current.stopped
                && current.actorGeneration == view.actorGeneration
                && CooperativeActionIds.SPIN.equals(current.actionId)
                && CooperativeActionIds.OBLIQUE_SLASH.equals(packet.actionId())
                && !expired(current, view.receivedTick)) {
            return;
        }
        if (actor instanceof Player player && current != null && !current.family.equals(view.family)) {
            interrupt(player);
        }
        VIEWS.put(packet.actorId(), view);
        trim();
        if (actor != null && !pendingSpawn(actor)) {
            attach(view, actor);
        }
    }

    public static boolean holds(LivingEntity living) {
        View view = viewOf(living);
        return view != null && visible(living, view) && CooperativeActionTracks.loaded(view.actionId);
    }

    public static void interrupt(Player owner) {
        View current = viewOf(owner);
        if (current == null) {
            return;
        }
        for (View view : VIEWS.values()) {
            if (current.family.equals(view.family)) {
                view.stopped = true;
            }
        }
    }

    /** 不计主动作层占有。占有标记用它判断这条协同视图是否仍是当前时钟。 */
    public static boolean playing(LivingEntity living, ResourceLocation actionId) {
        View view = viewOf(living);
        return view != null && actionId != null && actionId.equals(view.actionId)
                && CooperativeActionTracks.loaded(actionId);
    }

    public static ResourceLocation actionOf(LivingEntity living) {
        View view = viewOf(living);
        return view == null ? null : view.actionId;
    }

    public static WeaponDisplaySnapshot weapon(LivingEntity living) {
        if (!holds(living)) {
            return null;
        }
        View view = VIEWS.get(living.getUUID());
        return view == null ? null : view.weapon;
    }

    public static CooperativePose pose(LivingEntity living, float partialTick) {
        View view = viewOf(living);
        if (view == null || !visible(living, view)) {
            return null;
        }
        if (living instanceof Player) {
            partialTick = ActionRenderClock.partialOr(partialTick);
        }
        long gameTime = living.level().getGameTime();
        float bodyYaw = Mth.rotLerp(partialTick, living.yBodyRotO, living.yBodyRot);
        if (view.sample == null || view.sampleTick != gameTime
                || view.partialTick != partialTick || view.bodyYaw != bodyYaw) {
            view.sampleTick = gameTime;
            view.partialTick = partialTick;
            view.bodyYaw = bodyYaw;
            view.sample = CooperativeActionTracks.sample(view.actionId, view.mirrored, view.windupTicks,
                    view.recoveryTicks, playedTicks(view, gameTime) + partialTick,
                    Mth.wrapDegrees(view.visualYaw - bodyYaw));
        }
        return view.sample;
    }

    public static void clear() {
        VIEWS.clear();
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide() && event.getLevel() == Minecraft.getInstance().level) {
            clear();
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        VIEWS.clear();
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.level == null) {
            VIEWS.clear();
            return;
        }
        long gameTime = minecraft.level.getGameTime();
        Iterator<View> iterator = VIEWS.values().iterator();
        while (iterator.hasNext()) {
            View view = iterator.next();
            if (!view.family.dimension().equals(minecraft.level.dimension())) {
                iterator.remove();
                continue;
            }
            Entity actor = minecraft.level.getEntity(view.entityId);
            if (expired(view, gameTime)) {
                release(view, actor);
                iterator.remove();
                continue;
            }
            if (actor == null || pendingSpawn(actor)) {
                if (view.seen || gameTime - view.receivedTick > UNSEEN_GRACE_TICKS) {
                    iterator.remove();
                }
                continue;
            }
            if (!matches(view, actor)) {
                iterator.remove();
            } else if (!view.seen) {
                attach(view, actor);
            }
        }
    }

    private static void stop(CooperativeActionS2CPacket packet) {
        View current = VIEWS.get(packet.actorId());
        if (current == null || current.stopped || current.sequence != packet.sequence()) {
            return;
        }
        if (!current.family.equals(familyOf(packet))) {
            return;
        }
        release(current, Minecraft.getInstance().level.getEntity(current.entityId));
    }

    private static FamilyKey familyOf(CooperativeActionS2CPacket packet) {
        return new FamilyKey(packet.serverSession(), packet.dimension(), packet.familyOwnerId(),
                packet.familyCastId(), packet.familyEpoch(), packet.familyOrdinal());
    }

    private static void release(View view, Entity actor) {
        if (view.stopped) {
            return;
        }
        view.stopped = true;
        if (actor instanceof Player player && matches(view, player)) {
            PlayerAnimClient.releaseCooperative(player, view.actionId);
        }
    }

    private static View viewOf(LivingEntity living) {
        if (living == null) {
            return null;
        }
        View view = VIEWS.get(living.getUUID());
        if (view == null || view.stopped || !matches(view, living)) {
            return null;
        }
        Level level = living.level();
        if (level == null || !view.family.dimension().equals(level.dimension())) {
            return null;
        }
        if (expired(view, level.getGameTime())) {
            return null;
        }
        return view;
    }

    private static boolean pendingSpawn(Entity actor) {
        return actor instanceof CloneEntity cloneBody
                && (cloneBody.generation() == 0L || cloneBody.syncedSessionToken() == 0L);
    }

    private static boolean matches(View view, Entity actor) {
        if (actor.getId() != view.entityId || !view.actorId.equals(actor.getUUID()) || !actor.isAlive()) {
            return false;
        }
        if (actor instanceof CloneEntity cloneBody) {
            return cloneBody.kind() == CloneKind.NORMAL && cloneBody.presentationKey() == PresentationKey.LEGACY_HUMANOID
                    && cloneBody.lifeState() == CloneLifeState.ACTIVE && view.actorGeneration > 0L
                    && cloneBody.syncedSessionToken() != 0L && cloneBody.generation() == view.actorGeneration
                    && view.family.ownerId().equals(cloneBody.ownerId());
        }
        return actor instanceof Player && view.actorGeneration == CooperativeStructureLimits.OWNER_BODY_GENERATION
                && view.actorId.equals(view.family.ownerId());
    }

    private static void attach(View view, Entity actor) {
        view.seen = true;
        if (!view.stopped && actor instanceof Player player && CooperativeActionTracks.loaded(view.actionId)) {
            PlayerAnimClient.claimCooperative(player, view.actionId);
        }
    }

    private static boolean visible(LivingEntity living, View view) {
        Player owner = living instanceof Player player ? player : living.level().getPlayerByUUID(view.family.ownerId());
        return owner == null || !PlayerAnimClient.blocksLegacy(owner, view.actionId);
    }

    private static boolean expired(View view, long gameTime) {
        long duration = (long) view.windupTicks + view.recoveryTicks;
        return playedTicks(view, gameTime) >= duration;
    }

    /**
     * 发布侧若写入的是服务器开机刻，而这里的世界年龄是存档时间，两者相减会立刻超过动作时长。
     * 钟差超出延迟窗口时，从本机收包时刻播放，不再把整段曲线判成结束。
     */
    private static long playedTicks(View view, long gameTime) {
        long skew = view.receivedTick - view.serverStartTick;
        long elapsed;
        if (skew <= SAME_CLOCK_SKEW_TICKS && skew >= -SAME_CLOCK_SKEW_TICKS) {
            elapsed = gameTime - view.serverStartTick;
        } else {
            elapsed = gameTime - view.receivedTick;
        }
        if (elapsed < 0L) {
            return 0L;
        }
        return elapsed;
    }

    private static void trim() {
        while (VIEWS.size() > CACHE_CAP) {
            UUID eldest = VIEWS.keySet().iterator().next();
            VIEWS.remove(eldest);
        }
    }

    private static final class View {
        private final FamilyKey family;
        private final UUID actorId;
        private final int entityId;
        private final long actorGeneration;
        private final long sequence;
        private final ResourceLocation actionId;
        private final long serverStartTick;
        private final int windupTicks;
        private final int recoveryTicks;
        private final float visualYaw;
        private final boolean mirrored;
        private final WeaponDisplaySnapshot weapon;
        private final long receivedTick;
        private boolean seen;
        private boolean stopped;
        private CooperativePose sample;
        private long sampleTick;
        private float partialTick;
        private float bodyYaw;

        private View(CooperativeActionS2CPacket packet, long receivedTick) {
            this.family = familyOf(packet);
            this.actorId = packet.actorId();
            this.entityId = packet.entityId();
            this.actorGeneration = packet.actorGeneration();
            this.sequence = packet.sequence();
            this.actionId = packet.actionId();
            this.serverStartTick = packet.serverStartTick();
            this.windupTicks = packet.windupTicks();
            this.recoveryTicks = packet.recoveryTicks();
            this.visualYaw = packet.visualYaw();
            this.mirrored = packet.mirrored();
            this.weapon = packet.weapon();
            this.receivedTick = receivedTick;
        }
    }
}
