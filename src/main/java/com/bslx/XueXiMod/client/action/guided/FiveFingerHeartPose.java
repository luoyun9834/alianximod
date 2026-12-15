package com.bslx.XueXiMod.client.action.guided;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.network.GuidedReleaseVisualBridge;
import com.bslx.XueXiMod.network.GuidedReleaseVisualPacket;
import com.bslx.XueXiMod.shu.technique.release.chain.GuidedReleasePlan;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 五指拳心剑的客户端持势。
 * 身体和悬剑都从这里取样，不另建攻击实体，也不叠通用拳面。
 */
public final class FiveFingerHeartPose {
    public static final ResourceLocation MUSIC_ID = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "music.five_finger_fist_heart_sword");
    private static final int RELEASE_TICKS = 5;
    private static final int STRIKE_TICKS = 5;
    private static final ConcurrentHashMap<UUID, Stance> STANCES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, Loop> LOOPS = new ConcurrentHashMap<>();

    private FiveFingerHeartPose() {
    }

    public static void bind() {
        GuidedReleaseVisualBridge.Sink previous = GuidedReleaseVisualBridge.sink();
        GuidedReleaseVisualBridge.bind(packet -> {
            accept(packet);
            if (previous != null && (packet == null || packet.style() != GuidedReleasePlan.FIST_HEART_STYLE)) {
                previous.accept(packet);
            }
        });
    }

    public static boolean activeFor(Player player) {
        return player != null && STANCES.containsKey(player.getUUID());
    }

    public static Stance stance(Player player) {
        return player == null ? null : STANCES.get(player.getUUID());
    }

    public static ItemStack sword(Player player) {
        if (!(player instanceof AbstractClientPlayer clientPlayer)) {
            return ItemStack.EMPTY;
        }
        ItemStack mainHand = clientPlayer.getMainHandItem();
        if (isSword(mainHand)) {
            return mainHand;
        }
        ItemStack offhand = clientPlayer.getOffhandItem();
        return isSword(offhand) ? offhand : ItemStack.EMPTY;
    }

    public static boolean mainHandMirrored(Player player) {
        return player != null && player.getMainArm() == HumanoidArm.LEFT;
    }

    private static void accept(GuidedReleaseVisualPacket packet) {
        if (packet == null || packet.style() != GuidedReleasePlan.FIST_HEART_STYLE) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || !(minecraft.level.getEntity(packet.entityId()) instanceof Player player)) {
            return;
        }
        UUID playerId = player.getUUID();
        long now = minecraft.level.getGameTime();
        if (packet.kind() == GuidedReleaseVisualPacket.BEGIN) {
            stopLoop(playerId);
            Stance stance = new Stance(packet.token(), Math.max(1, packet.memberCount()), now);
            STANCES.put(playerId, stance);
            startLoop(player, stance);
            return;
        }
        Stance stance = STANCES.get(playerId);
        if (stance == null || stance.token != packet.token()) {
            return;
        }
        if (packet.kind() == GuidedReleaseVisualPacket.ATTACK) {
            int committed = Mth.clamp(packet.committedCount(), 1, stance.memberCount);
            if (committed > stance.committed) {
                stance.committed = committed;
                stance.strikeStarted = now;
                stance.strikeOrdinal = committed;
            }
            return;
        }
        if (packet.kind() == GuidedReleaseVisualPacket.COMPLETE || packet.kind() == GuidedReleaseVisualPacket.CANCEL) {
            if (packet.committedCount() > stance.committed) {
                stance.committed = packet.committedCount();
                stance.strikeStarted = now;
                stance.strikeOrdinal = stance.committed;
            }
            if (packet.kind() == GuidedReleaseVisualPacket.COMPLETE && stance.strikeStarted == now) {
                stance.releaseStarted = now + 1L;
            } else {
                stance.releaseStarted = now;
            }
            stance.releasing = true;
            stopLoop(playerId);
        }
    }

    private static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            STANCES.clear();
            stopAllLoops();
            return;
        }
        long now = minecraft.level.getGameTime();
        for (UUID playerId : java.util.List.copyOf(STANCES.keySet())) {
            Stance stance = STANCES.get(playerId);
            Player player = minecraft.level.getPlayerByUUID(playerId);
            if (stance == null || player == null || !player.isAlive() || player.isRemoved()) {
                STANCES.remove(playerId);
                stopLoop(playerId);
                continue;
            }
            if (stance.releasing && now - stance.releaseStarted >= RELEASE_TICKS) {
                STANCES.remove(playerId, stance);
                stopLoop(playerId);
            }
        }
    }

    private static void startLoop(Player player, Stance stance) {
        if (player == null || stance == null || !player.level().isClientSide()) {
            return;
        }
        SoundEvent sound = ForgeRegistries.SOUND_EVENTS.getValue(MUSIC_ID);
        if (sound == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getSoundManager() == null) {
            return;
        }
        Loop loop = new Loop(sound, player.getUUID(), stance.token);
        LOOPS.put(stance.token, loop);
        minecraft.getSoundManager().play(loop);
    }

    private static void stopLoop(UUID playerId) {
        if (playerId == null) {
            return;
        }
        for (Loop loop : java.util.List.copyOf(LOOPS.values())) {
            if (playerId.equals(loop.playerId)) {
                loop.fade();
            }
        }
    }

    private static void stopAllLoops() {
        for (Loop loop : java.util.List.copyOf(LOOPS.values())) {
            loop.fade();
        }
        LOOPS.clear();
    }

    private static boolean isSword(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof net.minecraft.world.item.SwordItem;
    }

    public static final class Stance {
        private final long token;
        private final int memberCount;
        private final long begun;
        private int committed;
        private int strikeOrdinal;
        private long strikeStarted = Long.MIN_VALUE;
        private boolean releasing;
        private long releaseStarted;

        private Stance(long token, int memberCount, long begun) {
            this.token = token;
            this.memberCount = memberCount;
            this.begun = begun;
        }

        public long token() {
            return token;
        }

        public int committed() {
            return committed;
        }

        public float raise(long now, float partialTick) {
            float age = age(now, begun, partialTick);
            float raised = smooth(Mth.clamp(age / 8.0F, 0.0F, 1.0F));
            if (!releasing) {
                return raised;
            }
            float released = smooth(Mth.clamp(age(now, releaseStarted, partialTick) / RELEASE_TICKS, 0.0F, 1.0F));
            return raised * (1.0F - released);
        }

        /** 当前挥剑进度。0 到 1 是一拍，没有挥剑时是 0。 */
        public float swing(long now, float partialTick) {
            if (strikeOrdinal <= 0) {
                return 0.0F;
            }
            float age = age(now, strikeStarted, partialTick);
            if (age < 0.0F || age > STRIKE_TICKS) {
                return 0.0F;
            }
            return age / STRIKE_TICKS;
        }

        public int beat() {
            return strikeOrdinal;
        }

        /** 前三快、第四重、第五终段。挥剑过半才到出锋。 */
        public float edge(long now, float partialTick) {
            float swing = swing(now, partialTick);
            if (swing < 0.16F || swing > 0.46F) {
                return 0.0F;
            }
            float local = (swing - 0.16F) / 0.30F;
            return (float) Math.sin(local * Math.PI);
        }

        public boolean edgeOpen(long now, float partialTick) {
            return edge(now, partialTick) > 0.35F;
        }

        private static float age(long now, long started, float partialTick) {
            if (started == Long.MIN_VALUE) {
                return -1.0F;
            }
            float partial = Float.isFinite(partialTick) ? Mth.clamp(partialTick, 0.0F, 1.0F) : 0.0F;
            return now - started + partial;
        }

        private static float smooth(float value) {
            return value * value * (3.0F - 2.0F * value);
        }
    }

    private static final class Loop extends AbstractTickableSoundInstance {
        private final UUID playerId;
        private final long token;
        private boolean fading;

        private Loop(SoundEvent sound, UUID playerId, long token) {
            super(sound, SoundSource.PLAYERS, RandomSource.create());
            this.playerId = playerId;
            this.token = token;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.72F;
            this.pitch = 1.0F;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
        }

        private void fade() {
            fading = true;
        }

        @Override
        public void tick() {
            Minecraft minecraft = Minecraft.getInstance();
            Player player = minecraft.level == null ? null : minecraft.level.getPlayerByUUID(playerId);
            Stance stance = player == null ? null : STANCES.get(playerId);
            if (player == null || stance == null || stance.token != token || fading) {
                volume = Math.max(0.0F, volume - 0.12F);
                if (player == null || stance == null || stance.token != token || volume <= 0.01F) {
                    stop();
                    LOOPS.remove(token, this);
                }
            }
        }
    }

    @Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
    public static final class Events {
        private Events() {
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase == TickEvent.Phase.END) {
                tick();
            }
        }

        @SubscribeEvent
        public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
            if (event.getEntity() != null) {
                UUID playerId = event.getEntity().getUUID();
                STANCES.remove(playerId);
                stopLoop(playerId);
            }
        }

        @SubscribeEvent
        public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
            if (event.getEntity() != null) {
                UUID playerId = event.getEntity().getUUID();
                STANCES.remove(playerId);
                stopLoop(playerId);
            }
        }
    }
}
