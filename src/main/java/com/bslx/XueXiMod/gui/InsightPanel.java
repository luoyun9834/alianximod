package com.bslx.XueXiMod.gui;

import com.bslx.XueXiMod.network.InsightActionPacket;
import com.bslx.XueXiMod.network.ModNetwork;
import com.bslx.XueXiMod.network.ShuSyncPacket;
import com.bslx.XueXiMod.player.PlayerShuData;
import com.bslx.XueXiMod.worldinteraction.WorldInsights;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;

/** 叠在现有容器界面上的被动页，避免替换界面时关掉服务端容器。 */
public final class InsightPanel {
    public static int rowTextWidth() {
        return InsightLayout.ROW_BUTTON_X - 12;
    }

    public static int headerTextLimit(int screenWidth) {
        int left = InsightLayout.left(screenWidth);
        int insidePanel = InsightLayout.PANEL_WIDTH - 16;
        int insideScreen = screenWidth - left - 8;
        return Math.max(0, Math.min(insidePanel, insideScreen));
    }

    public static int controlLabelLimit(int controlWidth) {
        return Math.max(0, controlWidth - 4);
    }

    private record Palette(int border, int background, int title, int points, int detail,
                           int activeName, int name, int button, int hover, int label, int disabledLabel) {}

    private static final Palette DEFAULT = new Palette(
            0xF0101010, 0xFF171530, 0xFFF0DCFF, 0xFFE4D8F4, 0xFFD0C090,
            0xFFFFF6FF, 0xFFEDE0FF, 0xFF2B2418, 0xFF3A4866, 0xFFF0DCFF, 0xFF828094);
    private static final Palette IMPRINT = new Palette(
            0xF0A88752, 0xFF10282B, 0xFFFFDA83, 0xFF96EFCA, 0xFFB4C6B2,
            0xFFFFF5DB, 0xFFF9EACB, 0xFF204541, 0xFF346960, 0xFFF9EACB, 0xFF8BAAA0);

    private final Palette palette;
    private boolean open;

    public InsightPanel() {
        this(DEFAULT);
    }

    private InsightPanel(Palette palette) {
        this.palette = palette;
    }

    static InsightPanel forImprintDesk() {
        return new InsightPanel(IMPRINT);
    }

    public void open() {
        this.open = true;
    }

    public void close() {
        this.open = false;
    }

    public boolean isOpen() {
        return this.open;
    }

    public boolean covers(double mouseX, double mouseY, int screenWidth, int screenHeight) {
        return this.open && InsightLayout.contains(mouseX, mouseY,
                InsightLayout.left(screenWidth), InsightLayout.top(screenHeight),
                InsightLayout.PANEL_WIDTH, InsightLayout.PANEL_HEIGHT);
    }

    public void render(GuiGraphics graphics, Font font, int screenWidth, int screenHeight, int mouseX, int mouseY) {
        if (!this.open) {
            return;
        }
        int left = InsightLayout.left(screenWidth);
        int top = InsightLayout.top(screenHeight);
        List<WorldInsights.Offer> offers = offers();
        int right = left + InsightLayout.PANEL_WIDTH;
        int bottom = top + InsightLayout.PANEL_HEIGHT;
        graphics.fill(left, top, right, bottom, palette.border());
        graphics.fill(left + 2, top + 2, right - 2, bottom - 2, palette.background());
        int headerLimit = headerTextLimit(screenWidth);
        drawLeft(graphics, font, WorldInsights.titleText(), left + 8, top + InsightLayout.TITLE_Y, headerLimit, palette.title());
        int used = 0;
        for (WorldInsights.Offer offer : offers) {
            if (offer.active()) {
                used++;
            }
        }
        int points = offers.isEmpty() ? 0 : offers.get(0).points();
        drawLeft(graphics, font, WorldInsights.pointsText(used, points, WorldInsights.POINT_LIMIT),
                left + 8, top + InsightLayout.POINTS_Y, headerLimit, palette.points());
        drawLeft(graphics, font, WorldInsights.hintText(),
                left + 8, top + InsightLayout.HINT_Y, headerLimit, palette.detail());
        int shown = Math.min(offers.size(), InsightLayout.ROW_COUNT);
        WorldInsights.Offer hovered = null;
        int textLimit = rowTextWidth();
        for (int index = 0; index < shown; index++) {
            int rowY = InsightLayout.rowY(top, index);
            WorldInsights.Offer offer = offers.get(index);
            Component name = nameOf(offer);
            Component status = state(offer);
            Component detail = join(WorldInsights.stageText(offer.stage()),
                    WorldInsights.attributeText(offer.attribute()), status);
            int nameColor = offer.active() ? palette.activeName() : palette.name();
            if (font.width(detail) <= textLimit) {
                drawLeft(graphics, font, name, left + 8, rowY, textLimit, nameColor);
                drawLeft(graphics, font, detail, left + 8, rowY + 9, textLimit, palette.detail());
            } else {
                Component heading = join(name, WorldInsights.stageText(offer.stage()),
                        WorldInsights.attributeText(offer.attribute()));
                if (font.width(heading) <= textLimit && font.width(status) <= textLimit) {
                    drawLeft(graphics, font, heading, left + 8, rowY, textLimit, nameColor);
                    drawLeft(graphics, font, status, left + 8, rowY + 9, textLimit, palette.detail());
                } else {
                    drawLeft(graphics, font, name, left + 8, rowY, textLimit, nameColor);
                    drawLeft(graphics, font, detail, left + 8, rowY + 9, textLimit, palette.detail());
                }
            }
            boolean hover = InsightLayout.contains(mouseX, mouseY, left + InsightLayout.ROW_BUTTON_X, rowY - 2,
                    InsightLayout.ROW_BUTTON_WIDTH, InsightLayout.ROW_BUTTON_HEIGHT);
            int color = clickable(offer) ? (hover ? palette.hover() : palette.button()) : palette.background();
            graphics.fill(left + InsightLayout.ROW_BUTTON_X, rowY - 2,
                    left + InsightLayout.ROW_BUTTON_X + InsightLayout.ROW_BUTTON_WIDTH, rowY + 14, color);
            Component label = actionLabel(offer);
            drawCenter(graphics, font, label,
                    left + InsightLayout.ROW_BUTTON_X + InsightLayout.ROW_BUTTON_WIDTH / 2, rowY + 1,
                    controlLabelLimit(InsightLayout.ROW_BUTTON_WIDTH),
                    clickable(offer) ? palette.label() : palette.disabledLabel());
            if (InsightLayout.contains(mouseX, mouseY, left + 6, rowY - 2, 164, InsightLayout.ROW_HEIGHT)) {
                hovered = offer;
            }
        }
        int backX = InsightLayout.backX(left);
        int backY = InsightLayout.backY(top);
        boolean backHover = InsightLayout.contains(mouseX, mouseY, backX, backY,
                InsightLayout.BACK_WIDTH, InsightLayout.BACK_HEIGHT);
        graphics.fill(backX, backY, backX + InsightLayout.BACK_WIDTH, backY + InsightLayout.BACK_HEIGHT,
                backHover ? palette.hover() : palette.button());
        drawCenter(graphics, font, WorldInsights.backText(),
                backX + InsightLayout.BACK_WIDTH / 2, backY + 4,
                controlLabelLimit(InsightLayout.BACK_WIDTH), palette.label());
        if (hovered != null) {
            graphics.renderTooltip(font, Component.translatable("gui.xueximod.insight." + hovered.id() + ".desc"),
                    mouseX, mouseY);
        }
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button, int screenWidth, int screenHeight) {
        if (!this.open || button != 0) {
            return this.open;
        }
        int left = InsightLayout.left(screenWidth);
        int top = InsightLayout.top(screenHeight);
        List<WorldInsights.Offer> offers = offers();
        int shown = Math.min(offers.size(), InsightLayout.ROW_COUNT);
        for (int index = 0; index < shown; index++) {
            int rowY = InsightLayout.rowY(top, index);
            if (InsightLayout.contains(mouseX, mouseY, left + InsightLayout.ROW_BUTTON_X, rowY - 2,
                    InsightLayout.ROW_BUTTON_WIDTH, InsightLayout.ROW_BUTTON_HEIGHT)) {
                this.activate(offers.get(index));
                return true;
            }
        }
        if (InsightLayout.contains(mouseX, mouseY, InsightLayout.backX(left), InsightLayout.backY(top),
                InsightLayout.BACK_WIDTH, InsightLayout.BACK_HEIGHT)) {
            this.close();
        }
        return true;
    }

    private void activate(WorldInsights.Offer offer) {
        InsightActionPacket.Action action;
        if (offer.canLearn()) {
            action = InsightActionPacket.Action.LEARN;
        } else if (offer.canToggle()) {
            action = InsightActionPacket.Action.ACTIVATE;
        } else if (offer.active()) {
            action = InsightActionPacket.Action.REST;
        } else {
            return;
        }
        ModNetwork.CHANNEL.sendToServer(new InsightActionPacket(offer.id(), action));
    }

    private static Component actionLabel(WorldInsights.Offer offer) {
        if (offer.active()) {
            return WorldInsights.restText();
        }
        if (offer.comprehended()) {
            return WorldInsights.activateText();
        }
        return WorldInsights.learnText();
    }

    private static Component state(WorldInsights.Offer offer) {
        if (offer.active()) {
            return WorldInsights.activeText();
        }
        if (offer.comprehended()) {
            return offer.canToggle() ? WorldInsights.historyText() : WorldInsights.pointLockedText();
        }
        if (!offer.stageOpen()) {
            return WorldInsights.stageLockedText();
        }
        return offer.canLearn() ? WorldInsights.readyText() : WorldInsights.pointLockedText();
    }

    private static boolean clickable(WorldInsights.Offer offer) {
        return offer.canLearn() || offer.canToggle() || offer.active();
    }

    private static List<WorldInsights.Offer> offers() {
        return WorldInsights.offers(PlayerShuData.view(
                ShuSyncPacket.ClientShuCache.getLearnedIds(),
                ShuSyncPacket.ClientShuCache.comprehendedInsights(),
                ShuSyncPacket.ClientShuCache.activeInsights()));
    }

    private static Component nameOf(WorldInsights.Offer offer) {
        WorldInsights.Insight insight = WorldInsights.insight(offer.id());
        if (insight != null) {
            return insight.nameText();
        }
        return Component.literal(offer.name());
    }

    private static Component join(Component... parts) {
        MutableComponent line = Component.empty();
        for (int index = 0; index < parts.length; index++) {
            if (index > 0) {
                line.append(" ");
            }
            line.append(parts[index]);
        }
        return line;
    }

    private static void drawLeft(GuiGraphics graphics, Font font, Component text, int x, int y, int maxWidth, int color) {
        int width = font.width(text);
        if (maxWidth <= 0) {
            return;
        }
        if (width <= maxWidth) {
            graphics.drawString(font, text, x, y, color, false);
            return;
        }
        float scale = maxWidth / (float) Math.max(width, 1);
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawString(font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    private static void drawCenter(GuiGraphics graphics, Font font, Component text, int centerX, int y, int maxWidth, int color) {
        int width = font.width(text);
        if (maxWidth <= 0) {
            return;
        }
        if (width <= maxWidth) {
            graphics.drawString(font, text, centerX - width / 2, y, color, false);
            return;
        }
        float scale = maxWidth / (float) Math.max(width, 1);
        float drawn = width * scale;
        graphics.pose().pushPose();
        graphics.pose().translate(centerX - drawn / 2.0F, y, 0);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawString(font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

}
