package com.bslx.XueXiMod.network;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.client.umbrella.UmbrellaPose;
import com.bslx.XueXiMod.item.ModItems;
import com.bslx.XueXiMod.item.StaffItem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.WeakHashMap;

/** 只同步外观。其他玩家的背包不会下发，短 CD 同 tick 的反馈合并一次。 */
@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID)
public record UmbrellaVisual(int entityId, int style, boolean channeling, boolean pulse) {
    private static final WeakHashMap<ServerPlayer, Appearance> PLAYERS = new WeakHashMap<>();

    public static int styleOf(ItemStack stack) {
        if (!StaffItem.holds(stack)) return 0;
        return stack.is(ModItems.test_staff.get()) ? 2 : 1;
    }

    private static final class Appearance {
        int preferredSlot = -1;
        int preferredStyle;
        int visible;
        int flash;
        boolean channeling;

        int select(ServerPlayer player) {
            if (!player.isAlive() || player.isSpectator()) return 0;
            int main = styleOf(player.getMainHandItem());
            if (main != 0) {
                preferredSlot = player.getInventory().selected;
                preferredStyle = main;
                return main;
            }
            if (styleOf(player.getOffhandItem()) != 0) return 0;
            if (preferredSlot >= 0 && styleOf(player.getInventory().getItem(preferredSlot)) == preferredStyle) {
                return preferredStyle;
            }
            int fallback = -1;
            for (int slot = 0; slot < 9; slot++) {
                int kind = styleOf(player.getInventory().getItem(slot));
                if (kind == 0) continue;
                if (kind == preferredStyle) {
                    preferredSlot = slot;
                    return kind;
                }
                if (fallback < 0) fallback = slot;
            }
            return fallback < 0 ? 0 : styleOf(player.getInventory().getItem(fallback));
        }
    }

    static void released(ServerPlayer player, ItemStack weapon) {
        if (player != null && weapon != null && StaffItem.holds(weapon) && player.getMainHandItem() == weapon) {
            PLAYERS.computeIfAbsent(player, ignored -> new Appearance()).flash = styleOf(weapon);
        }
    }

    @SubscribeEvent
    public static void update(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        Appearance state = PLAYERS.computeIfAbsent(player, ignored -> new Appearance());
        int style = state.select(player);
        boolean main = style != 0 && StaffItem.holds(player.getMainHandItem());
        boolean held = main && (HoldRepeat.held(player.getUUID(), 0) || DaojueChargeSession.holding(player));
        boolean pulse = main && state.flash == style;
        state.flash = 0;
        if (style == state.visible && held == state.channeling && !pulse) return;
        state.visible = style;
        state.channeling = held;
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new UmbrellaVisual(player.getId(), style, held, pulse));
    }

    @SubscribeEvent
    public static void startTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof ServerPlayer target) {
            Appearance state = PLAYERS.get(target);
            if (state != null && state.visible != 0) {
                ModNetwork.sendToPlayer(viewer, new UmbrellaVisual(target.getId(), state.visible, state.channeling, false));
            }
        }
    }

    @SubscribeEvent
    public static void worldChanged(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) PLAYERS.remove(player);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) PLAYERS.remove(player);
    }

    private void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(entityId);
        buffer.writeByte(style | (channeling ? 4 : 0) | (pulse ? 8 : 0));
    }

    private static UmbrellaVisual read(FriendlyByteBuf buffer) {
        int entity = buffer.readVarInt();
        int flags = buffer.readUnsignedByte();
        return new UmbrellaVisual(entity, flags & 3, (flags & 4) != 0, (flags & 8) != 0);
    }

    public static void register(SimpleChannel channel, int index) {
        channel.registerMessage(index, UmbrellaVisual.class, UmbrellaVisual::write, UmbrellaVisual::read,
                (packet, context) -> {
                    context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> UmbrellaPose.receive(packet)));
                    context.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
}
