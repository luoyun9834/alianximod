package com.bslx.XueXiMod.gui;

import com.bslx.XueXiMod.network.DaozhangActionPacket;
import com.bslx.XueXiMod.network.ModNetwork;
import com.bslx.XueXiMod.npc.daozhang.DaozhangCourse;
import com.bslx.XueXiMod.npc.daozhang.DaozhangRelation;
import com.bslx.XueXiMod.player.LearningGraph;
import com.bslx.XueXiMod.player.PermanentGrowth;
import com.bslx.XueXiMod.network.ShuSyncPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;

/** 原版界面底图上的拜师和课程选择，不是商人界面。 */
public class DaozhangScreen extends AbstractContainerScreen<DaozhangMenu> {
    private static final int ROWS = 6;
    private int seenRevision = -1;
    private DaozhangCourse.Kind kind = DaozhangCourse.Kind.SWORD;
    private int scroll;
    private boolean growth;
    private String feedback = "";
    private final InsightPanel insights = new InsightPanel();

    public DaozhangScreen(DaozhangMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 248;
        this.imageHeight = 196;
    }

    @Override
    protected void init() {
        super.init();
        this.seenRevision = this.menu.revision();
        this.rebuild();
        this.send(new DaozhangActionPacket(DaozhangActionPacket.Action.REFRESH,
                this.menu.daozhangId(), this.menu.sessionNonce(),
                this.menu.containerId, this.nextSequence(), ""));
    }

    @Override
    protected void containerTick() {
        if (this.menu.revision() != this.seenRevision) {
            this.seenRevision = this.menu.revision();
            this.rebuild();
        }
    }

    private void rebuild() {
        this.clearWidgets();
        int max = Math.max(0, this.filtered().size() - ROWS);
        this.scroll = Math.max(0, Math.min(max, this.scroll));
        int x = this.leftPos;
        int y = this.topPos;
        if (this.menu.relation() == DaozhangRelation.NEUTRAL) {
            this.addRenderableWidget(Button.builder(Component.translatable("gui.xueximod.daozhang.apprentice"),
                    button -> this.send(new DaozhangActionPacket(DaozhangActionPacket.Action.APPRENTICE,
                            this.menu.daozhangId(), this.menu.sessionNonce(),
                            this.menu.containerId, this.nextSequence(), "")))
                    .bounds(x + 74, y + 86, 100, 20).build());
            return;
        }
        if (this.menu.relation() == DaozhangRelation.HOSTILE) {
            return;
        }
        this.addRenderableWidget(Button.builder(Component.translatable("gui.xueximod.daozhang.sword"),
                button -> this.select(DaozhangCourse.Kind.SWORD)).bounds(x + 8, y + 22, 49, 16).build());
        this.addRenderableWidget(Button.builder(Component.translatable("gui.xueximod.daozhang.spell"),
                button -> this.select(DaozhangCourse.Kind.SPELL)).bounds(x + 60, y + 22, 49, 16).build());
        this.addRenderableWidget(Button.builder(Component.literal("修行"), button -> {
            growth = true;
            rebuild();
            send(new DaozhangActionPacket(DaozhangActionPacket.Action.REFRESH, menu.daozhangId(),
                    menu.sessionNonce(), menu.containerId, nextSequence(), ""));
        }).bounds(x + 112, y + 22, 45, 16).build());
        this.addRenderableWidget(Button.builder(Component.translatable("gui.xueximod.insight.open"),
                button -> this.openInsights()).bounds(x + 160, y + 22, 52, 16).build());
        if (growth) {
            growthButton(true, x + 184, y + 45);
            growthButton(false, x + 184, y + 110);
            return;
        }
        this.addRenderableWidget(Button.builder(Component.literal("-"), button -> this.move(-1))
                .bounds(x + 220, y + 22, 12, 16).build());
        this.addRenderableWidget(Button.builder(Component.literal("+"), button -> this.move(1))
                .bounds(x + 234, y + 22, 12, 16).build());
        List<DaozhangCourse> visible = this.visible();
        for (int row = 0; row < Math.min(ROWS, visible.size()); row++) {
            DaozhangCourse course = visible.get(row);
            int rowY = y + 44 + row * 22;
            this.addRenderableWidget(Button.builder(Component.translatable("gui.xueximod.daozhang.study"),
                    button -> this.study(course)).bounds(x + 188, rowY, 52, 16).build())
                    .active = course.canStudy();
        }
    }

    private void growthButton(boolean body, int buttonLeft, int buttonTop) {
        var offer = menu.offer(body);
        addRenderableWidget(Button.builder(Component.literal(body ? "固本" : "拓海"), button -> {
            button.active = false;
            send(new DaozhangActionPacket(body ? DaozhangActionPacket.Action.BODY : DaozhangActionPacket.Action.SEA,
                    menu.daozhangId(), menu.sessionNonce(), menu.containerId, nextSequence(), offer.quote()));
        }).bounds(buttonLeft, buttonTop, 54, 18).build()).active = offer.status() == PermanentGrowth.Status.READY;
    }

    private void select(DaozhangCourse.Kind next) {
        growth = false;
        this.kind = next;
        this.scroll = 0;
        this.rebuild();
    }

    private void openInsights() {
        this.insights.open();
    }

    private void move(int delta) {
        int max = Math.max(0, this.filtered().size() - ROWS);
        this.scroll = Math.max(0, Math.min(max, this.scroll + delta));
        this.rebuild();
    }

    private void study(DaozhangCourse course) {
        this.feedback = course.techniqueId();
        this.send(new DaozhangActionPacket(DaozhangActionPacket.Action.STUDY,
                this.menu.daozhangId(), this.menu.sessionNonce(),
                this.menu.containerId, this.nextSequence(), course.techniqueId()));
    }

    private void send(DaozhangActionPacket packet) {
        ModNetwork.CHANNEL.sendToServer(packet);
    }

    private int nextSequence() {
        return this.menu.claimSequence();
    }

    private List<DaozhangCourse> filtered() {
        List<DaozhangCourse> result = new ArrayList<>();
        for (DaozhangCourse course : this.menu.courses()) {
            if (course.kind() == this.kind) {
                result.add(course);
            }
        }
        return result;
    }

    private List<DaozhangCourse> visible() {
        List<DaozhangCourse> filtered = this.filtered();
        int end = Math.min(filtered.size(), this.scroll + ROWS);
        return this.scroll >= end ? List.of() : filtered.subList(this.scroll, end);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(this.leftPos, this.topPos, this.leftPos + this.imageWidth,
                this.topPos + this.imageHeight, 0xF0101010);
        graphics.fill(this.leftPos + 2, this.topPos + 2, this.leftPos + this.imageWidth - 2,
                this.topPos + this.imageHeight - 2, 0xFF2B2418);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, 8, 6, 0xF2E2B8, false);
        Component relation = Component.translatable("gui.xueximod.daozhang.relation." + this.menu.relation().name().toLowerCase());
        graphics.drawString(this.font, relation, 150, 6, 0xFFFFFF, false);
        if (this.menu.relation() == DaozhangRelation.NEUTRAL) {
            graphics.drawWordWrap(this.font, Component.translatable("gui.xueximod.daozhang.neutral"), 12, 48, 224, 0xE8D7AE);
        } else if (this.menu.relation() == DaozhangRelation.HOSTILE) {
            graphics.drawWordWrap(this.font, Component.translatable("gui.xueximod.daozhang.hostile"), 12, 48, 224, 0xE8D7AE);
        } else if (growth) {
            drawGrowth(graphics, true, 48);
            drawGrowth(graphics, false, 113);
            graphics.drawString(font, menu.result().isEmpty() ? "点击修行刷新材料 · 伞存量另计" : menu.result(),
                    10, 180, 0xE8D7AE, false);
            return;
        } else {
            List<DaozhangCourse> visible = this.visible();
            for (int row = 0; row < visible.size(); row++) {
                this.drawCourse(graphics, visible.get(row), 44 + row * 22);
            }
        }
        if (!this.feedback.isBlank()) {
            graphics.drawString(this.font, Component.translatable("gui.xueximod.daozhang.sent", this.feedback),
                    8, this.imageHeight - 12, 0xC8C8C8, false);
        }
    }

    private void drawGrowth(GuiGraphics graphics, boolean body, int rowTop) {
        var offer = menu.offer(body);
        int tier = PermanentGrowth.tier(body, offer.steps());
        String title = body ? "固本 " + offer.steps() + "/10" : "拓海 " + offer.steps() + "/9";
        String current = body ? "当前生命上限 " + minecraft.player.getMaxHealth()
                : "人物法力上限 " + ShuSyncPacket.ClientShuCache.getMagicMax();
        graphics.drawString(font, title + "   " + current, 10, rowTop, 0xF2E2B8, false);
        if (offer.status() == PermanentGrowth.Status.UNKNOWN || tier == 3) {
            graphics.drawString(font, tier == 3 ? "已圆满" : "暂无修行数据", 10, rowTop + 17, 0xBBBBBB, false);
            return;
        }
        String stage = switch (tier) { case 0 -> "凡胎"; case 1 -> "通玄"; default -> "化境"; };
        String material = switch (tier) {
            case 0 -> body ? "金苹果×1" : "青金石块×1";
            case 1 -> body ? "恶魂之泪×1" : "烈焰棒×2";
            default -> body ? "潜影壳×1" : "末影之眼×2 紫颂果×8";
        };
        String state = switch (offer.status()) {
            case LOCKED -> "需学会" + stage + "主动术式";
            case SHORT -> "材料不足";
            case READY -> "可以修行";
            default -> "上限异常";
        };
        graphics.drawString(font, stage + (body ? "  基础生命 +" : "  人物法力 +") + offer.gain(), 10, rowTop + 15, 0xFFFFFF, false);
        graphics.drawString(font, "无属性术原胚×" + (tier + 1) + "  " + material, 10, rowTop + 29, 0xE8D7AE, false);
        graphics.drawString(font, state, 10, rowTop + 43, offer.status() == PermanentGrowth.Status.READY ? 0x95DEAC : 0xFFA58A, false);
    }

    private void drawCourse(GuiGraphics graphics, DaozhangCourse course, int y) {
        graphics.drawString(this.font, course.name(), 8, y, course.canStudy() ? 0xFFFFFF : 0xA0A0A0, false);
        String parents = course.parents().isBlank() ? "-" : course.parents();
        String state = (course.learned() ? "已学" : "未学") + " / " + (course.unlocked() ? "可施放" : "等级未开")
                + " / " + (course.parentsSatisfied() ? "前置已满足" : "前置未满足");
        graphics.drawString(this.font, Component.translatable(stageKey(course.stage()))
                .append(" " + parents + " " + state), 8, y + 9, 0xD0C090, false);
    }

    private static String stageKey(LearningGraph.Stage stage) {
        return switch (stage) {
            case MORTAL -> "gui.xueximod.daozhang.stage.mortal";
            case MYSTIC -> "gui.xueximod.daozhang.stage.mystic";
            case TRANSCENDENT -> "gui.xueximod.daozhang.stage.transcendent";
        };
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        this.insights.render(graphics, this.font, this.width, this.height, mouseX, mouseY);
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (this.insights.isOpen()) {
            return;
        }
        super.renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.insights.mouseClicked(mouseX, mouseY, button, this.width, this.height)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.insights.isOpen()) {
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.insights.isOpen()) {
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.insights.isOpen() && keyCode == 256) {
            this.insights.close();
            return true;
        }
        if (this.insights.isOpen() && this.minecraft != null) {
            for (int slot = 0; slot < this.minecraft.options.keyHotbarSlots.length; slot++) {
                if (this.minecraft.options.keyHotbarSlots[slot].matches(keyCode, scanCode)) {
                    return true;
                }
            }
            if (this.minecraft.options.keySwapOffhand.matches(keyCode, scanCode)
                    || this.minecraft.options.keyDrop.matches(keyCode, scanCode)) {
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
