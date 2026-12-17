package com.bslx.XueXiMod.gui;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.client.CastCooldownClient;
import com.bslx.XueXiMod.client.CastCooldownDisplay;
import com.bslx.XueXiMod.client.CastCooldownEvents;
import com.bslx.XueXiMod.gui.RetiredAssembly;
import com.bslx.XueXiMod.item.SkillStoneItem;
import com.bslx.XueXiMod.network.BoundSkillSyncPacket;
import com.bslx.XueXiMod.network.HeldSwordGate;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.SkillStoneData;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueType;
import com.bslx.XueXiMod.shu.balance.BalanceDisplay;
import com.bslx.XueXiMod.shu.balance.BalanceKeys;
import com.bslx.XueXiMod.skill.Skill;
import com.bslx.XueXiMod.status.wood.peach.PeachMixedChain;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** 512×276 的术法页和剑术页。槽位按菜单索引实时绘制，不使用整页预览图。 */
public class SpellAssemblyScreen extends AbstractContainerScreen<SpellAssemblyMenu> {
    private static final ResourceLocation BORDER = gui("screen_border_9slice.png");
    private static final ResourceLocation DRAWER = gui("inventory_drawer.png");
    private static final ResourceLocation CONFIRM = gui("confirm_button_states.png");
    private static final ResourceLocation HUB = gui("altar_hub.png");

    private static final int BACKGROUND_COLOR = 0xFF07060E;
    private static final int PANEL = 0xFF211C30;
    private static final int EDGE = 0xFF3A3058;
    private static final int WELL = 0xFF161324;
    private static final int WELL_EDGE = 0xFF4E466E;
    private static final int TEXT = 0xFFF4F7FF;
    private static final int MUTED = 0xFFB7A9D4;
    private static final int BLUE = 0xFF9AD7FF;
    private static final int GREEN = 0xFF8FE08A;
    private static final int BAND = 0xFF3C2A5C;
    private static final int PRESERVED = 0xFF4A2430;
    private static final int BUTTON = 0xFF2A2438;
    private static final int BUTTON_ON = 0xFF4A3568;

    private static final int FILTER_X = 330;
    private static final int FILTER_Y = 58;
    private static final int TYPE_W = 30;
    private static final int TYPE_STEP = 32;
    private static final int ATTR_Y = 76;
    private static final int ATTR_W = 16;
    private static final int ATTR_STEP = 18;
    private static final int BUTTON_H = 16;
    private static final int CLOSE_X = 420;
    private static final int CLOSE_Y = 10;
    private static final int CLOSE_W = 76;
    private static final int CLOSE_H = 20;

    private static final String[] TYPE_LABELS = {"全部", "剑术", "术法", "动作", "常用"};
    private static final TechniqueType[] TYPE_VALUES =
            {null, TechniqueType.SWORD, TechniqueType.MAGIC, TechniqueType.MOVEMENT, TechniqueType.UNIVERSAL};
    private static final String[] ATTR_LABELS = {"无", "木", "火", "水", "土", "金"};
    private static final ShuAttribute[] ATTR_VALUES =
            {ShuAttribute.NONE, ShuAttribute.WOOD, ShuAttribute.FIRE, ShuAttribute.WATER, ShuAttribute.EARTH, ShuAttribute.METAL};
    private static final String[] CHAIN_KEYS = {"右键", "C", "V", "R"};
    private static final int[] STARS = buildStars();

    private Button actionButton;
    private int selectedGear;
    private int currentChain;
    private int panelScroll;

    public SpellAssemblyScreen(SpellAssemblyMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = menu.panelWidth();
        this.imageHeight = menu.panelHeight();
        this.titleLabelY = -999;
        this.inventoryLabelY = -999;
    }

    @Override
    protected void init() {
        super.init();
        this.actionButton = Button.builder(Component.literal("取回"), pressed -> {
            if (this.minecraft != null && this.minecraft.gameMode != null) {
                int buttonId = this.menu.peachMixed() ? PeachMixedChain.SLOTS : this.selectedGear;
                if (this.menu.historicalReady(this.selectedGear)) {
                    buttonId = this.selectedGear;
                }
                this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, buttonId);
            }
        }).bounds(0, 0, 52, 16).build();
        this.actionButton.visible = false;
        addRenderableWidget(this.actionButton);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int left = this.leftPos;
        int top = this.topPos;
        graphics.fill(left, top, left + this.imageWidth, top + this.imageHeight, BACKGROUND_COLOR);
        for (int packed : STARS) {
            graphics.fill(left + (packed >>> 16), top + (packed & 0xFFFF), left + (packed >>> 16) + 1, top + (packed & 0xFFFF) + 1, 0x99C4D4F5);
        }
        drawFrame(graphics, left + 14, top + 36, 296, 228);
        drawFrame(graphics, left + 322, top + 36, 176, 124);
        if (this.menu.swordChains()) {
            Slot row = gearSlot(this.currentChain * Skill.CHAIN_LIMIT);
            int bandY = top + row.y - 4;
            int color = this.menu.chainPreserved(this.currentChain) ? PRESERVED : BAND;
            graphics.fill(left + 16, bandY, left + 300, bandY + 24, color);
        }
        for (int index = 0; index < SpellAssemblyMenu.STORAGE; index++) {
            Slot slot = this.menu.slots.get(index);
            drawWell(graphics, left + slot.x, top + slot.y);
        }
        for (int index = 0; index < this.menu.gearSlotCount(); index++) {
            Slot slot = gearSlot(index);
            drawWell(graphics, left + slot.x, top + slot.y);
        }
        graphics.blit(DRAWER, left + SpellAssemblyMenu.DRAWER_X, top + SpellAssemblyMenu.DRAWER_Y,
                178, 104, 0, 0, 178, 104, 178, 104);
        graphics.blit(HUB, left + 208, top, 96, 30, 46, 0, 96, 30, 184, 192);
        blitNine(graphics, BORDER, left, top, this.imageWidth, this.imageHeight, 24, 24, 8);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        placePanel();
        syncActionButton();
        super.render(graphics, mouseX, mouseY, partialTick);
        drawChrome(graphics, mouseX, mouseY);
        drawGhost(graphics, mouseX, mouseY);
        if (this.selectedGear >= 0 && this.selectedGear < this.menu.gearSlotCount()) {
            Slot selected = gearSlot(this.selectedGear);
            drawCorners(graphics, this.leftPos + selected.x, this.topPos + selected.y, 16, GREEN);
        }
        renderHoverCard(graphics, mouseX, mouseY);
    }

    /** 前景坐标已经平移到面板左上角，只覆盖当前主手链上的独立冷却格。 */
    public void paintCooldownMasks(GuiGraphics graphics) {
        int logicalSlot = this.menu.swordChains() ? this.currentChain : 0;
        CastCooldownDisplay.Assembly cooldowns = CastCooldownClient.assembly(logicalSlot, this.menu.staff(), this.menu.peachMixed());
        for (int assemblySlot : cooldowns.originalSlots()) {
            int gearIndex = cooldowns.gearIndex(assemblySlot);
            if (gearIndex < 0 || gearIndex >= this.menu.gearSlotCount()) {
                continue;
            }
            Slot slot = gearSlot(gearIndex);
            SkillStoneData stone = slot.hasItem() ? SkillStoneItem.getData(slot.getItem()) : null;
            if (stone != null) {
                CastCooldownEvents.paint(graphics, slot.x, slot.y, 16, cooldowns.gearCell(assemblySlot, stone.getTechnique()));
            }
        }
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (this.hoveredSlot != null && SkillStoneItem.getData(this.hoveredSlot.getItem()) != null) {
            return;
        }
        super.renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && inside(mouseX, mouseY, CLOSE_X, CLOSE_Y, CLOSE_W, CLOSE_H)) {
            onClose();
            return true;
        }
        if (button == 0) {
            int typeIndex = buttonAt(mouseX, mouseY, TYPE_LABELS.length, FILTER_Y, TYPE_STEP, TYPE_W);
            if (typeIndex >= 0) {
                if (typeIndex == 0) {
                    this.menu.setFilters(null, null);
                } else {
                    this.menu.setFilters(TYPE_VALUES[typeIndex], this.menu.currentAttribute());
                }
                return true;
            }
            int attributeIndex = buttonAt(mouseX, mouseY, ATTR_LABELS.length, ATTR_Y, ATTR_STEP, ATTR_W);
            if (attributeIndex >= 0) {
                this.menu.setFilters(this.menu.currentType(), ATTR_VALUES[attributeIndex]);
                return true;
            }
        }
        Slot clicked = slotAt((int) mouseX, (int) mouseY);
        int gearIndex = gearIndexOf(clicked);
        if (gearIndex >= 0) {
            this.selectedGear = gearIndex;
            if (this.menu.swordChains()) {
                this.currentChain = gearIndex / Skill.CHAIN_LIMIT;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        int overflow = this.imageHeight - (this.height - 8);
        if (overflow > 0) {
            int step = (int) Math.signum(delta) * 12;
            this.panelScroll = Math.max(0, Math.min(overflow, this.panelScroll - step));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    private void placePanel() {
        int overflowX = this.imageWidth - this.width;
        this.leftPos = overflowX > 0 ? 0 : (this.width - this.imageWidth) / 2;
        int overflowY = this.imageHeight - (this.height - 8);
        if (overflowY <= 0) {
            this.panelScroll = 0;
            this.topPos = (this.height - this.imageHeight) / 2;
            return;
        }
        this.panelScroll = Math.max(0, Math.min(overflowY, this.panelScroll));
        this.topPos = 4 - this.panelScroll;
    }

    private void syncActionButton() {
        if (this.actionButton == null) {
            return;
        }
        boolean retrieve = !this.menu.peachMixed() && this.menu.retrievalReady(this.selectedGear);
        boolean historical = this.menu.historicalReady(this.selectedGear);
        boolean release = this.menu.peachMixed() && !historical;
        retrieve = retrieve || historical;
        this.actionButton.visible = retrieve || release;
        this.actionButton.active = retrieve || release;
        this.actionButton.setMessage(Component.literal(release ? "解除" : "取回"));
        if (retrieve || release) {
            this.actionButton.setX(this.leftPos + 236);
            this.actionButton.setY(this.topPos + 196);
        }
    }

    private void drawChrome(GuiGraphics graphics, int mouseX, int mouseY) {
        int left = this.leftPos;
        int top = this.topPos;
        ItemStack held = this.minecraft != null && this.minecraft.player != null
                ? this.minecraft.player.getMainHandItem() : ItemStack.EMPTY;
        String page = this.menu.swordChains() ? "剑术装配" : this.menu.peachMixed() ? "混合装配" : "术法装配";
        String heading = held.isEmpty() ? page : page + " | " + held.getHoverName().getString();
        graphics.drawString(this.font, this.font.plainSubstrByWidth(heading, 180), left + 18, top + 14, TEXT, false);
        boolean closeHover = inside(mouseX, mouseY, CLOSE_X, CLOSE_Y, CLOSE_W, CLOSE_H);
        graphics.blit(CONFIRM, left + CLOSE_X, top + CLOSE_Y, CLOSE_W, CLOSE_H, 0, closeHover ? 20 : 0, 60, 20, 60, 60);
        graphics.drawString(this.font, "Esc 关闭", left + CLOSE_X + 16, top + CLOSE_Y + 6, TEXT, false);

        drawChainHeader(graphics, left, top);
        drawGearNumbers(graphics, left, top);
        drawFilters(graphics);
        drawStorageHeader(graphics, left, top);
        graphics.drawString(this.font, "背包", left + SpellAssemblyMenu.DRAWER_X + 12, top + SpellAssemblyMenu.DRAWER_Y + 3, TEXT, false);
        drawDetail(graphics, left, top);
        graphics.drawString(this.font, "左键 拿起移位    Shift + 左键 退回收纳", left + 28, top + 250, MUTED, false);
        if (this.actionButton != null && this.actionButton.visible && this.menu.historicalReady(this.selectedGear)) {
            graphics.drawString(this.font, Component.translatable("gui.xueximod.assembly.retrieve_hint"),
                    left + 28, top + 262, 0xFFFFCC88, false);
        }
        if (this.actionButton != null && this.actionButton.visible && !this.menu.peachMixed()
                && this.menu.retrievalReady(this.selectedGear)
                && !this.menu.historicalReady(this.selectedGear)) {
            graphics.drawString(this.font, HeldSwordGate.STAFF_HINT, left + 28, top + 262, 0xFFFFCC88, false);
        }
    }

    private void drawChainHeader(GuiGraphics graphics, int left, int top) {
        if (this.menu.swordChains()) {
            Skill skill = BoundSkillSyncPacket.clientSlot(this.currentChain);
            String name = skill == null || skill.getName() == null || skill.getName().isBlank() ? "未命名" : skill.getName();
            if (this.menu.chainPreserved(this.currentChain)) {
                graphics.drawString(this.font, "当前剑技  " + this.font.plainSubstrByWidth(name, 80), left + 22, top + 44, TEXT, false);
                String preserved = "超过 " + Skill.CHAIN_LIMIT + " 段，原数据保留";
                graphics.drawString(this.font, preserved, left + 300 - this.font.width(preserved), top + 44, 0xFFFFB4B4, false);
            } else {
                graphics.drawString(this.font, "当前剑技  " + this.font.plainSubstrByWidth(name, 150), left + 22, top + 44, TEXT, false);
                drawCount(graphics, filled(this.currentChain * Skill.CHAIN_LIMIT, Skill.CHAIN_LIMIT), Skill.CHAIN_LIMIT, left, top);
            }
            if (retiredVisible(this.currentChain)) {
                graphics.drawString(this.font, Component.translatable(RetiredAssembly.RETRIEVE_FIRST),
                        left + 22, top + 56, 0xFFFFCC88, false);
            }
            for (int chain = 0; chain < CHAIN_KEYS.length; chain++) {
                Slot slot = gearSlot(chain * Skill.CHAIN_LIMIT);
                int color = chain == this.currentChain ? TEXT : MUTED;
                graphics.drawString(this.font, CHAIN_KEYS[chain], left + 22, top + slot.y + 4, color, false);
            }
            return;
        }
        graphics.drawString(this.font, this.menu.peachMixed() ? "当前混合链" : "当前施法链", left + 22, top + 44, TEXT, false);
        if (this.menu.peachMixed() && retiredVisible(-1)) {
            graphics.drawString(this.font, Component.translatable(RetiredAssembly.RETRIEVE_FIRST),
                    left + 22, top + 56, 0xFFFFCC88, false);
        }
        drawCount(graphics, filled(0, this.menu.gearSlotCount()), this.menu.gearSlotCount(), left, top);
        if (this.menu.gearRows() > 1) {
            graphics.drawString(this.font, "阅读顺序", left + 236, top + 66, BLUE, false);
            for (int row = 0; row < this.menu.gearRows() - 1; row++) {
                Slot slot = gearSlot(row * this.menu.gridColumns());
                String continuation = "← 续 " + number((row + 1) * this.menu.gridColumns());
                graphics.drawString(this.font, continuation, left + 236, top + slot.y + 4, BLUE, false);
            }
        }
    }

    private void drawCount(GuiGraphics graphics, int filled, int capacity, int left, int top) {
        String count = filled + " / " + capacity + " 格";
        graphics.drawString(this.font, count, left + 300 - this.font.width(count), top + 44, BLUE, false);
    }

    private boolean retiredVisible(int chain) {
        int start = chain < 0 ? 0 : chain * Skill.CHAIN_LIMIT;
        int end = chain < 0 ? this.menu.gearSlotCount() : Math.min(this.menu.gearSlotCount(), start + Skill.CHAIN_LIMIT);
        for (int index = start; index < end; index++) {
            SkillStoneData data = SkillStoneItem.getData(gearSlot(index).getItem());
            if (data != null && RetiredAssembly.retired(data.getTechnique())) {
                return true;
            }
        }
        return false;
    }

    private void drawGearNumbers(GuiGraphics graphics, int left, int top) {
        int columns = Math.min(this.menu.gridColumns(), this.menu.gearSlotCount());
        for (int column = 0; column < columns; column++) {
            Slot slot = gearSlot(column);
            String label = number(column);
            graphics.drawString(this.font, label, left + slot.x + 8 - this.font.width(label) / 2, top + slot.y - 12, MUTED, false);
        }
    }

    private void drawStorageHeader(GuiGraphics graphics, int left, int top) {
        graphics.drawString(this.font, "术式收纳", left + 330, top + 44, TEXT, false);
        int occupied = 0;
        for (int index = 0; index < SpellAssemblyMenu.STORAGE; index++) {
            if (this.menu.slots.get(index).hasItem()) {
                occupied++;
            }
        }
        String count = occupied + " / " + SpellAssemblyMenu.STORAGE;
        graphics.drawString(this.font, count, left + 490 - this.font.width(count), top + 44, BLUE, false);
    }

    private void drawDetail(GuiGraphics graphics, int left, int top) {
        graphics.fill(left + 22, top + 188, left + 302, top + 240, 0xFF161222);
        graphics.fill(left + 22, top + 188, left + 302, top + 189, EDGE);
        if (this.selectedGear < 0 || this.selectedGear >= this.menu.gearSlotCount()) {
            graphics.drawString(this.font, "未选择术式", left + 30, top + 206, MUTED, false);
            return;
        }
        if (this.menu.swordChains() && this.menu.chainPreserved(this.selectedGear / Skill.CHAIN_LIMIT)) {
            graphics.drawString(this.font, "这条剑技超过 " + Skill.CHAIN_LIMIT + " 段，原数据保留", left + 30, top + 206, 0xFFFFB4B4, false);
            return;
        }
        Slot slot = gearSlot(this.selectedGear);
        SkillStoneData data = SkillStoneItem.getData(slot.getItem());
        Technique technique = data == null ? null : data.getTechnique();
        String title = number(this.selectedGear) + " " + (technique == null ? "空格" : technique.getName());
        if (technique != null) {
            graphics.renderItem(slot.getItem(), left + 30, top + 198);
            graphics.drawString(this.font, this.font.plainSubstrByWidth(title, 150), left + 52, top + 196, TEXT, false);
            if (this.actionButton == null || !this.actionButton.visible) {
                String equipped = "已装配";
                graphics.drawString(this.font, equipped, left + 292 - this.font.width(equipped), top + 196, GREEN, false);
            }
        } else {
            graphics.drawString(this.font, title, left + 30, top + 196, TEXT, false);
        }
        String neighbors = this.font.plainSubstrByWidth(neighborLine(this.selectedGear), 264);
        graphics.drawString(this.font, neighbors, left + 30, top + 216, MUTED, false);
        String refusal = this.menu.capturePlacementRefusal(slot, this.menu.getCarried());
        if (refusal != null) {
            graphics.drawString(this.font, this.font.plainSubstrByWidth(refusal, 264), left + 30, top + 228, 0xFFFF8A8A, false);
        }
    }

    private String neighborLine(int gearIndex) {
        int columns = this.menu.gridColumns();
        int column = gearIndex % columns;
        StringBuilder line = new StringBuilder("共边邻格");
        if (!this.menu.swordChains() && gearIndex >= columns) {
            line.append(" 上 ").append(neighborText(gearIndex - columns));
        }
        if (column > 0) {
            line.append(" 左 ").append(neighborText(gearIndex - 1));
        }
        if (column < columns - 1 && gearIndex + 1 < this.menu.gearSlotCount()) {
            line.append(" 右 ").append(neighborText(gearIndex + 1));
        }
        if (!this.menu.swordChains() && gearIndex + columns < this.menu.gearSlotCount()) {
            line.append(" 下 ").append(neighborText(gearIndex + columns));
        }
        return line.toString();
    }

    private String neighborText(int gearIndex) {
        SkillStoneData data = SkillStoneItem.getData(gearSlot(gearIndex).getItem());
        Technique technique = data == null ? null : data.getTechnique();
        return number(gearIndex) + " " + (technique == null ? "空格" : technique.getName());
    }

    private void drawFilters(GuiGraphics graphics) {
        int selectedType = 0;
        TechniqueType type = this.menu.currentType();
        if (type != null) {
            selectedType = -1;
            for (int index = 1; index < TYPE_VALUES.length; index++) {
                if (TYPE_VALUES[index] == type) {
                    selectedType = index;
                    break;
                }
            }
        }
        int selectedAttribute = -1;
        ShuAttribute attribute = this.menu.currentAttribute();
        if (attribute != null) {
            for (int index = 0; index < ATTR_VALUES.length; index++) {
                if (ATTR_VALUES[index] == attribute) {
                    selectedAttribute = index;
                    break;
                }
            }
        }
        for (int index = 0; index < TYPE_LABELS.length; index++) {
            drawFilter(graphics, FILTER_X + index * TYPE_STEP, FILTER_Y, TYPE_W, TYPE_LABELS[index], index == selectedType);
        }
        for (int index = 0; index < ATTR_LABELS.length; index++) {
            drawFilter(graphics, FILTER_X + index * ATTR_STEP, ATTR_Y, ATTR_W, ATTR_LABELS[index], index == selectedAttribute);
        }
    }

    private void drawFilter(GuiGraphics graphics, int pixelX, int pixelY, int width, String label, boolean selected) {
        int drawX = this.leftPos + pixelX;
        int drawY = this.topPos + pixelY;
        graphics.fill(drawX, drawY, drawX + width, drawY + BUTTON_H, selected ? BUTTON_ON : BUTTON);
        if (selected) {
            graphics.fill(drawX, drawY, drawX + width, drawY + 1, 0xFFE4D2FF);
            graphics.fill(drawX, drawY + BUTTON_H - 1, drawX + width, drawY + BUTTON_H, 0xFFE4D2FF);
            graphics.fill(drawX, drawY, drawX + 1, drawY + BUTTON_H, 0xFFE4D2FF);
            graphics.fill(drawX + width - 1, drawY, drawX + width, drawY + BUTTON_H, 0xFFE4D2FF);
        }
        graphics.drawString(this.font, label, drawX + (width - this.font.width(label)) / 2, drawY + 4, selected ? TEXT : MUTED, false);
    }

    private void drawGhost(GuiGraphics graphics, int mouseX, int mouseY) {
        ItemStack carried = this.menu.getCarried();
        if (SkillStoneItem.getData(carried) == null) {
            return;
        }
        Slot hovered = slotAt(mouseX, mouseY);
        if (hovered == null || hovered.hasItem() || !hovered.mayPlace(carried)) {
            return;
        }
        int gearIndex = gearIndexOf(hovered);
        int storageIndex = this.menu.slots.indexOf(hovered);
        if (gearIndex < 0 && (storageIndex < 0 || storageIndex >= SpellAssemblyMenu.STORAGE)) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 0.45F);
        graphics.renderItem(carried, this.leftPos + hovered.x, this.topPos + hovered.y);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void renderHoverCard(GuiGraphics graphics, int mouseX, int mouseY) {
        Slot hovered = slotAt(mouseX, mouseY);
        if (hovered == null || !hovered.hasItem()) {
            return;
        }
        int menuIndex = this.menu.slots.indexOf(hovered);
        if (menuIndex < 0 || menuIndex >= SpellAssemblyMenu.STORAGE + this.menu.gearSlotCount()) {
            return;
        }
        SkillStoneData data = SkillStoneItem.getData(hovered.getItem());
        if (data == null || data.getTechnique() == null) {
            return;
        }
        Technique technique = data.getTechnique();
        int cooldown = BalanceDisplay.cooldown(technique.getId(), technique.getBaseCooldown());
        float damageMultiplier = 1.0F;
        SpellAssemblyMenu.CapturePreview capture = this.menu.capturePreview(hovered, data, cooldown);
        if (capture != null) {
            damageMultiplier = capture.damageMultiplier();
            cooldown = capture.cooldownTicks();
        }
        float damage = BalanceDisplay.panelDamage(technique.getId(), technique.getBaseDamage() * damageMultiplier);
        int mana = BalanceDisplay.mana(technique.getId(), BalanceKeys.MANA_COST, technique.manaCost());
        TechniqueHoverCard.render(graphics, this.font, this.width, this.height,
                this.leftPos, this.topPos, this.imageWidth, this.imageHeight,
                this.leftPos + hovered.x, this.topPos + hovered.y, 16, 16,
                technique, damage, cooldown, mana);
    }

    private int filled(int first, int count) {
        int filled = 0;
        for (int index = 0; index < count; index++) {
            if (gearSlot(first + index).hasItem()) {
                filled++;
            }
        }
        return filled;
    }

    private Slot gearSlot(int gearIndex) {
        return this.menu.slots.get(SpellAssemblyMenu.STORAGE + gearIndex);
    }

    private int gearIndexOf(Slot slot) {
        if (slot == null) {
            return -1;
        }
        int menuIndex = this.menu.slots.indexOf(slot);
        int gearIndex = menuIndex - SpellAssemblyMenu.STORAGE;
        if (gearIndex < 0 || gearIndex >= this.menu.gearSlotCount()) {
            return -1;
        }
        return gearIndex;
    }

    private Slot slotAt(int mouseX, int mouseY) {
        for (Slot slot : this.menu.slots) {
            if (slot.isActive() && this.isHovering(slot.x, slot.y, 16, 16, mouseX, mouseY)) {
                return slot;
            }
        }
        return null;
    }

    private int buttonAt(double mouseX, double mouseY, int count, int rowY, int step, int width) {
        for (int index = 0; index < count; index++) {
            if (inside(mouseX, mouseY, FILTER_X + index * step, rowY, width, BUTTON_H)) {
                return index;
            }
        }
        return -1;
    }

    private boolean inside(double mouseX, double mouseY, int pixelX, int pixelY, int width, int height) {
        return mouseX >= this.leftPos + pixelX && mouseX < this.leftPos + pixelX + width
                && mouseY >= this.topPos + pixelY && mouseY < this.topPos + pixelY + height;
    }

    private static String number(int gearIndex) {
        int shown = gearIndex + 1;
        return shown < 10 ? "0" + shown : Integer.toString(shown);
    }

    private static void drawFrame(GuiGraphics graphics, int pixelX, int pixelY, int width, int height) {
        graphics.fill(pixelX, pixelY, pixelX + width, pixelY + height, PANEL);
        graphics.fill(pixelX, pixelY, pixelX + width, pixelY + 1, EDGE);
        graphics.fill(pixelX, pixelY + height - 1, pixelX + width, pixelY + height, EDGE);
        graphics.fill(pixelX, pixelY, pixelX + 1, pixelY + height, EDGE);
        graphics.fill(pixelX + width - 1, pixelY, pixelX + width, pixelY + height, EDGE);
    }

    private static void drawWell(GuiGraphics graphics, int pixelX, int pixelY) {
        graphics.fill(pixelX - 1, pixelY - 1, pixelX + 17, pixelY + 17, WELL_EDGE);
        graphics.fill(pixelX, pixelY, pixelX + 16, pixelY + 16, WELL);
    }

    private static void drawCorners(GuiGraphics graphics, int pixelX, int pixelY, int size, int color) {
        int arm = 4;
        graphics.fill(pixelX - 1, pixelY - 1, pixelX - 1 + arm, pixelY, color);
        graphics.fill(pixelX - 1, pixelY, pixelX, pixelY - 1 + arm, color);
        graphics.fill(pixelX + size + 1 - arm, pixelY - 1, pixelX + size + 1, pixelY, color);
        graphics.fill(pixelX + size, pixelY - 1, pixelX + size + 1, pixelY - 1 + arm, color);
        graphics.fill(pixelX - 1, pixelY + size, pixelX - 1 + arm, pixelY + size + 1, color);
        graphics.fill(pixelX - 1, pixelY + size + 1 - arm, pixelX, pixelY + size + 1, color);
        graphics.fill(pixelX + size + 1 - arm, pixelY + size, pixelX + size + 1, pixelY + size + 1, color);
        graphics.fill(pixelX + size, pixelY + size + 1 - arm, pixelX + size + 1, pixelY + size + 1, color);
    }

    private static void blitNine(GuiGraphics graphics, ResourceLocation texture,
                                 int pixelX, int pixelY, int width, int height, int sourceWidth, int sourceHeight, int corner) {
        blit(graphics, texture, pixelX, pixelY, corner, corner, 0, 0, corner, corner, sourceWidth, sourceHeight);
        blit(graphics, texture, pixelX + width - corner, pixelY, corner, corner, sourceWidth - corner, 0, corner, corner, sourceWidth, sourceHeight);
        blit(graphics, texture, pixelX, pixelY + height - corner, corner, corner, 0, sourceHeight - corner, corner, corner, sourceWidth, sourceHeight);
        blit(graphics, texture, pixelX + width - corner, pixelY + height - corner, corner, corner,
                sourceWidth - corner, sourceHeight - corner, corner, corner, sourceWidth, sourceHeight);
        if (width > corner * 2) {
            blit(graphics, texture, pixelX + corner, pixelY, width - corner * 2, corner, corner, 0, sourceWidth - corner * 2, corner, sourceWidth, sourceHeight);
            blit(graphics, texture, pixelX + corner, pixelY + height - corner, width - corner * 2, corner,
                    corner, sourceHeight - corner, sourceWidth - corner * 2, corner, sourceWidth, sourceHeight);
        }
        if (height > corner * 2) {
            blit(graphics, texture, pixelX, pixelY + corner, corner, height - corner * 2, 0, corner, corner, sourceHeight - corner * 2, sourceWidth, sourceHeight);
            blit(graphics, texture, pixelX + width - corner, pixelY + corner, corner, height - corner * 2,
                    sourceWidth - corner, corner, corner, sourceHeight - corner * 2, sourceWidth, sourceHeight);
        }
    }

    private static void blit(GuiGraphics graphics, ResourceLocation texture, int pixelX, int pixelY, int width, int height,
                             int textureU, int textureV, int regionWidth, int regionHeight, int textureWidth, int textureHeight) {
        graphics.blit(texture, pixelX, pixelY, width, height, textureU, textureV, regionWidth, regionHeight, textureWidth, textureHeight);
    }

    private static ResourceLocation gui(String file) {
        return ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "textures/gui/imprint_desk/" + file);
    }

    private static int[] buildStars() {
        java.util.Random random = new java.util.Random(20261208L);
        int[] stars = new int[90];
        for (int index = 0; index < stars.length; index++) {
            stars[index] = (random.nextInt(SpellAssemblyMenu.GUI_W) << 16) | random.nextInt(SpellAssemblyMenu.GUI_H);
        }
        return stars;
    }
}
