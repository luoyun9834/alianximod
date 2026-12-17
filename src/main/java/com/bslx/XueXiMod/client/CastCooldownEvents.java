package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.XueXiMod;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ContainerScreenEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RegisterItemDecorationsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashSet;
import java.util.Set;

/** 客户端装饰和离屏清缓存。不拦截点击、攻击或原版物品使用。 */
public final class CastCooldownEvents {
    private static final int WHITE_MASK = 0x66FFFFFF;
    private static final Set<Integer> PAINTED = new HashSet<>();
    private static GuiGraphics paintedGraphics;

    private CastCooldownEvents() {
    }

    @Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Registrar {
        private Registrar() {
        }

        @SubscribeEvent
        public static void registerDecorations(RegisterItemDecorationsEvent event) {
            ForgeRegistries.ITEMS.getValues().forEach(item -> event.register(item, CastCooldownEvents::decorate));
        }
    }

    @Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
    public static final class Runtime {
        private Runtime() {
        }

        @SubscribeEvent
        public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
            CastCooldownClient.clear();
        }

        @SubscribeEvent
        public static void clientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) {
                return;
            }
            net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
            CastCooldownClient.advanceConnectionTick(minecraft != null && minecraft.isPaused());
        }

        @SubscribeEvent
        public static void renderTick(TickEvent.RenderTickEvent event) {
            if (event.phase != TickEvent.Phase.START) {
                return;
            }
            net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
            CastCooldownClient.showFrameFraction(event.renderTickTime, minecraft != null && minecraft.isPaused());
        }

        @SubscribeEvent
        public static void beforeHotbar(RenderGuiOverlayEvent.Pre event) {
            if (VanillaGuiOverlay.HOTBAR.id().equals(event.getOverlay().id())) {
                beginFrame();
            }
        }
    }

    static boolean decorate(GuiGraphics graphics, net.minecraft.client.gui.Font font, ItemStack stack, int xOffset, int yOffset) {
        net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
        if (minecraft.player == null || minecraft.screen != null) {
            return false;
        }
        if (graphics != paintedGraphics) {
            paintedGraphics = graphics;
            beginFrame();
        }
        if (!CastCooldownDisplay.claimOnce(PAINTED, System.identityHashCode(stack))) {
            return false;
        }
        int hotbarSlot = hotbarSlot(minecraft.player, stack);
        if (hotbarSlot < 0) {
            return false;
        }
        return paintIndicator(graphics, xOffset, yOffset, 16, CastCooldownClient.itemIndicator(minecraft.player, stack, hotbarSlot));
    }

    static void beginFrame() {
        PAINTED.clear();
    }

    static int hotbarSlot(net.minecraft.world.entity.player.Player player, ItemStack stack) {
        if (player == null || stack == null || stack.isEmpty()) {
            return -1;
        }
        for (int hotbarIndex = 0; hotbarIndex < 9; hotbarIndex++) {
            if (player.getInventory().getItem(hotbarIndex) == stack) {
                return hotbarIndex;
            }
        }
        return -1;
    }

    public static boolean paint(GuiGraphics graphics, int originX, int originY, int size, float coverage) {
        int covered = CastCooldownDisplay.coveredPixels(size, coverage);
        if (graphics == null || covered <= 0) {
            return false;
        }
        int top = CastCooldownDisplay.maskTop(originY, size, coverage);
        graphics.fill(originX, top, originX + size, originY + size, WHITE_MASK);
        return true;
    }

    static boolean paintIndicator(GuiGraphics graphics, int originX, int originY, int size,
                                  CastCooldownDisplay.Indicator indicator) {
        boolean painted = paint(graphics, originX, originY, size, indicator.coverage());
        if (!indicator.executing()) {
            return painted;
        }
        graphics.fill(RenderType.guiOverlay(), originX, originY, originX + 6, originY + 3, 0xFF382611);
        graphics.fill(RenderType.guiOverlay(), originX + 1, originY + 1, originX + 5, originY + 2, 0xFFFFD36B);
        return true;
    }

    @Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
    public static final class Assembly {
        private Assembly() {
        }

        @SubscribeEvent
        public static void foreground(ContainerScreenEvent.Render.Foreground event) {
            if (event.getContainerScreen() instanceof com.bslx.XueXiMod.gui.SpellAssemblyScreen screen) {
                screen.paintCooldownMasks(event.getGuiGraphics());
            }
        }
    }
}
