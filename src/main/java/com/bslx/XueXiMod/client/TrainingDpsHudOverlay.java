package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.training.TrainingDummyDpsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/** 热栏右侧留白处的 DPS。F1 隐藏，不覆盖左上角法力条。 */
public final class TrainingDpsHudOverlay {
    private TrainingDpsHudOverlay() {
    }

    public static void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options.hideGui) {
            return;
        }
        Component line = TrainingDummyDpsClient.current();
        if (line == null) {
            return;
        }
        int width = gui.getFont().width(line);
        int x = Math.max(4, screenWidth / 2 + 100);
        if (x + width > screenWidth - 4) {
            x = Math.max(4, screenWidth - width - 4);
        }
        int y = screenHeight - 35;
        graphics.drawString(gui.getFont(), line, x, y, 0xFFFFFF, true);
    }
}
