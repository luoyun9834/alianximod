package com.bslx.XueXiMod.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** 试炼傀儡伤害与资源明细。只读文字，不暂停游戏，也不消耗物品。 */
public final class TrainingDetailScreen extends Screen {
    private final List<Component> lines;
    private double scroll;

    public TrainingDetailScreen(List<Component> lines) {
        super(Component.translatable("message.xueximod.training_dummy.detail_title"));
        this.lines = lines == null ? List.of() : List.copyOf(lines);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 8, 0xFFFFFF);
        int lineHeight = 11;
        int top = 24;
        int visibleRows = Math.max(1, (this.height - 40) / lineHeight);
        int maximumScroll = Math.max(0, this.lines.size() - visibleRows);
        int firstRow = (int) Math.max(0, Math.min(this.scroll, maximumScroll));
        for (int row = 0; row < visibleRows && firstRow + row < this.lines.size(); row++) {
            graphics.drawString(this.font, this.lines.get(firstRow + row), 12, top + row * lineHeight, 0xFFFFFF, false);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        this.scroll = Math.max(0.0D, this.scroll - delta);
        return true;
    }
}
