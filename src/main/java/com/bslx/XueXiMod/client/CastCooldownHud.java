package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.item.SkillCarrier;
import com.bslx.XueXiMod.item.StaffItem;
import com.bslx.XueXiMod.network.CooldownSnapshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 快捷栏右侧的剑技四槽只读提示。物品点击和攻击仍交给原版。 */
public final class CastCooldownHud {
    private static final int SLOT_SIZE = 16;
    private static final int SLOT_STEP = 20;
    private static final String[] KEYS = {"右键", "C", "V", "R"};

    private CastCooldownHud() {
    }

    public static void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
        net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options.hideGui || minecraft.screen != null) {
            return;
        }
        CooldownSnapshot snapshot = CastCooldownClient.current();
        if (snapshot == null) {
            return;
        }
        int selected = minecraft.player.getInventory().selected;
        net.minecraft.world.item.ItemStack held = minecraft.player.getMainHandItem();
        if (StaffItem.holds(held) || !SkillCarrier.acceptsSwordSkill(held)) {
            return;
        }
        int originX = screenWidth / 2 + 99;
        int originY = screenHeight - 22;
        double now = CastCooldownClient.displayTick(snapshot);
        for (int logicalSlot = 0; logicalSlot < 4; logicalSlot++) {
            CooldownSnapshot.Carrier carrier = CastCooldownDisplay.matchSword(snapshot.carriers(), selected, selected, logicalSlot);
            // 灼灼的右键链已画在木剑物品上，其他剑技保留原位置。
            if (carrier == null) {
                continue;
            }
            int slotX = originX;
            int slotY = originY - (3 - logicalSlot) * SLOT_STEP;
            graphics.fill(slotX, slotY, slotX + SLOT_SIZE, slotY + SLOT_SIZE, 0x66000000);
            graphics.drawString(gui.getFont(), KEYS[logicalSlot], slotX + 2, slotY + 4, 0xCCFFFFFF, false);
            CastCooldownEvents.paintIndicator(graphics, slotX, slotY, SLOT_SIZE, CastCooldownDisplay.indicator(carrier, now));
        }
    }

    @Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Registration {
        private Registration() {
        }

        @SubscribeEvent
        public static void register(RegisterGuiOverlaysEvent event) {
            event.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "cast_cooldown", CastCooldownHud::render);
        }
    }
}
