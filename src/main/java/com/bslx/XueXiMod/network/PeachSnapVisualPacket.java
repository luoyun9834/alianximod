package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.status.wood.resource.FragmentHandle;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** 折芳已经入账的落英外观。不携带伤害、冷却或新的资源。 */
public final class PeachSnapVisualPacket {
    public static final int LOT_LIMIT = 2;

    private final UUID casterId;
    private final UUID targetId;
    private final String dimensionId;
    private final double landingX;
    private final double landingY;
    private final double landingZ;
    private final double feetX;
    private final double feetY;
    private final double feetZ;
    private final float bodyYaw;
    private final long startGameTime;
    private final List<UUID> fragments;

    public PeachSnapVisualPacket(UUID casterId, UUID targetId, String dimensionId, Vec3 landing, Vec3 feet,
                                 float bodyYaw, long startGameTime, List<UUID> fragments) {
        this.casterId = casterId == null ? new UUID(0L, 0L) : casterId;
        this.targetId = targetId == null ? new UUID(0L, 0L) : targetId;
        this.dimensionId = dimensionId == null ? "" : dimensionId;
        this.landingX = finite(landing == null ? 0.0d : landing.x);
        this.landingY = finite(landing == null ? 0.0d : landing.y);
        this.landingZ = finite(landing == null ? 0.0d : landing.z);
        this.feetX = finite(feet == null ? this.landingX : feet.x);
        this.feetY = finite(feet == null ? this.landingY : feet.y);
        this.feetZ = finite(feet == null ? this.landingZ : feet.z);
        this.bodyYaw = Float.isFinite(bodyYaw) ? bodyYaw : 0.0F;
        this.startGameTime = startGameTime;
        this.fragments = List.copyOf(fragments == null ? List.of() : fragments);
    }

    public static void register(SimpleChannel channel, int messageId) {
        channel.registerMessage(messageId, PeachSnapVisualPacket.class, PeachSnapVisualPacket::encode,
                PeachSnapVisualPacket::decode, PeachSnapVisualPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void send(ServerPlayer caster, LivingEntity target, Vec3 landing, List<FragmentHandle> handles) {
        if (caster == null || !(caster.level() instanceof ServerLevel level) || landing == null
                || handles == null || handles.isEmpty()) {
            return;
        }
        List<UUID> fragments = new ArrayList<>();
        for (FragmentHandle handle : handles) {
            if (handle != null && handle.fragmentId() != null && fragments.size() < LOT_LIMIT) {
                fragments.add(handle.fragmentId());
            }
        }
        if (fragments.isEmpty()) {
            return;
        }
        Vec3 feet = target == null ? landing : target.position();
        float yaw = target == null ? caster.yBodyRot : target.yBodyRot;
        PeachSnapVisualPacket packet = new PeachSnapVisualPacket(caster.getUUID(),
                target == null ? new UUID(0L, 0L) : target.getUUID(),
                level.dimension().location().toString(), landing, feet, yaw, level.getGameTime(), fragments);
        ModNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                landing.x, landing.y, landing.z, 80.0d, level.dimension())), packet);
        if (caster.distanceToSqr(landing) > 80.0d * 80.0d) {
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> caster), packet);
        }
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeUUID(this.casterId);
        buffer.writeUUID(this.targetId);
        buffer.writeUtf(this.dimensionId, 128);
        buffer.writeDouble(this.landingX);
        buffer.writeDouble(this.landingY);
        buffer.writeDouble(this.landingZ);
        buffer.writeDouble(this.feetX);
        buffer.writeDouble(this.feetY);
        buffer.writeDouble(this.feetZ);
        buffer.writeFloat(this.bodyYaw);
        buffer.writeLong(this.startGameTime);
        buffer.writeVarInt(this.fragments.size());
        for (UUID fragment : this.fragments) {
            buffer.writeUUID(fragment);
        }
    }

    public static PeachSnapVisualPacket decode(FriendlyByteBuf buffer) {
        UUID casterId = buffer.readUUID();
        UUID targetId = buffer.readUUID();
        String dimensionId = buffer.readUtf(128);
        Vec3 landing = readVec(buffer);
        Vec3 feet = readVec(buffer);
        float yaw = buffer.readFloat();
        long start = buffer.readLong();
        int count = buffer.readVarInt();
        if (landing == null || feet == null || count < 0 || count > LOT_LIMIT) {
            if (count > 0) {
                for (int index = 0; index < Math.max(count, 0); index++) {
                    buffer.readUUID();
                }
            }
            return new PeachSnapVisualPacket(casterId, targetId, dimensionId, Vec3.ZERO, Vec3.ZERO, 0.0F, 0L, List.of());
        }
        List<UUID> fragments = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            fragments.add(buffer.readUUID());
        }
        return new PeachSnapVisualPacket(casterId, targetId, dimensionId, landing, feet, yaw, start, fragments);
    }

    public static void handle(PeachSnapVisualPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        contextSupplier.get().enqueueWork(() -> PeachSnapVisualBridge.accept(packet));
        contextSupplier.get().setPacketHandled(true);
    }

    public UUID casterId() {
        return this.casterId;
    }

    public UUID targetId() {
        return this.targetId;
    }

    public String dimensionId() {
        return this.dimensionId;
    }

    public Vec3 landing() {
        return new Vec3(this.landingX, this.landingY, this.landingZ);
    }

    public Vec3 feet() {
        return new Vec3(this.feetX, this.feetY, this.feetZ);
    }

    public float bodyYaw() {
        return this.bodyYaw;
    }

    public long startGameTime() {
        return this.startGameTime;
    }

    public List<UUID> fragments() {
        return this.fragments;
    }

    private static Vec3 readVec(FriendlyByteBuf buffer) {
        double x = buffer.readDouble();
        double y = buffer.readDouble();
        double z = buffer.readDouble();
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            return null;
        }
        return new Vec3(x, y, z);
    }

    private static double finite(double value) {
        return Double.isFinite(value) ? value : 0.0d;
    }
}
