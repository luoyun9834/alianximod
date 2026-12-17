package com.bslx.XueXiMod.gui;
import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.item.ShuEmbryoItem;
import com.bslx.XueXiMod.network.ShuSyncPacket;
import com.bslx.XueXiMod.player.LearningGraph;
import com.bslx.XueXiMod.player.PlayerShuData;
import com.bslx.XueXiMod.shu.ElementReaction;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueAccess;
import com.bslx.XueXiMod.shu.TechniqueManager;
import com.bslx.XueXiMod.shu.TechniqueType;
import com.bslx.XueXiMod.shu.balance.BalanceDisplay;
import com.bslx.XueXiMod.shu.technique.ChainStructureEpoch;
import com.bslx.XueXiMod.shu.technique.release.ChainRole;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;


final class ImprintTreeView {
    private static final ResourceLocation NODE_SHEET = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/gui/imprint_desk/jade/tree_nodes_sheet.png");
    private static final ResourceLocation TOOLTIP_FRAME = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/gui/imprint_desk/jade/tooltip_frame_9slice.png");
    static final double MINIMUM_ZOOM = ImprintTreeGeometry.MINIMUM_ZOOM;
    static final ShuAttribute[] ELEMENT_ORDER = {
            ShuAttribute.WOOD, ShuAttribute.FIRE, ShuAttribute.WATER,
            ShuAttribute.EARTH, ShuAttribute.METAL, ShuAttribute.NONE
    };


    private static final int[] LINE_COLORS = {
            0xFF71BF78, 0xFFED8157, 0xFF58B7D6, 0xFFC49470, 0xFFECCA64, 0xFF9DB7C9, 0xFF53C7AA
    };
    private static final int LOCKED_LINE = 0xDC3B5452;
    private static final int NAME_LEARNED = 0xFFF9EACB;
    private static final int NAME_STUDYABLE = 0xFF96EFCA;
    private static final int NAME_LOCKED = 0xFF8BAAA0;
    private static final int NAME_SELECTED = 0xFFFFDA83;

    private final ImprintDeskScreen screen;
    private final List<TreeNode> nodes = new ArrayList<>();
    private final List<ImprintTreeGeometry.Route> routes = new ArrayList<>();
    private final Set<String> hiddenEdges = new java.util.HashSet<>();
    private final Map<String, Integer> indexById = new HashMap<>();
    private long structureEpoch = Long.MIN_VALUE;
    private int fontStamp = Integer.MIN_VALUE;
    private int learningStamp = Integer.MIN_VALUE;
    private Set<String> learnedIds = Set.of();
    private Set<String> permitIds = Set.of();
    private Set<String> comprehendedInsights = Set.of();
    private Set<String> activeInsights = Set.of();
    private int swordLevel = Integer.MIN_VALUE;
    private int magicLevel = Integer.MIN_VALUE;
    private boolean structureReady;
    private String tooltipSignature = "";
    private final List<String> tooltipLines = new ArrayList<>();
    private final List<Integer> tooltipColors = new ArrayList<>();

    ImprintTreeView(ImprintDeskScreen owner) {
        this.screen = owner;
    }


    String techniqueId(int index) {
        return nodes.get(index).technique.getId();
    }

    Technique technique(String techniqueId) {
        Integer index = indexById.get(techniqueId);
        return index == null ? null : nodes.get(index).technique;
    }

    void ensureStructure(Font font) {
        long epoch = ChainStructureEpoch.current();
        int stamp = font.lineHeight * 100000 + font.width("刻印台术式名称宽度");
        if (structureReady && epoch == structureEpoch && stamp == fontStamp) {
            return;
        }
        rebuildStructure(font);
        structureEpoch = epoch;
        fontStamp = stamp;
        structureReady = true;
        learningStamp = Integer.MIN_VALUE;
    }

    private void rebuildStructure(Font font) {
        nodes.clear();
        routes.clear();
        hiddenEdges.clear();
        indexById.clear();
        List<ImprintTreeGeometry.Spec> specs = new ArrayList<>();
        List<Technique> techniques = new ArrayList<>();
        for (Technique technique : TechniqueManager.playerCatalog()) {
            if (!TechniqueAccess.allowsPlayerUse(technique)) {
                continue;
            }
            LearningGraph.Node graph = LearningGraph.node(technique.getId());
            specs.add(new ImprintTreeGeometry.Spec(technique.getId(), layoutGroup(technique),
                    font.width(technique.getName()), font.lineHeight, graph == null ? List.of() : graph.parentGroups()));
            techniques.add(technique);
        }
        ImprintTreeGeometry.Layout layout = ImprintTreeGeometry.layout(specs);
        for (int index = 0; index < techniques.size(); index++) {
            Technique technique = techniques.get(index);
            TreeNode node = new TreeNode(technique, specs.get(index).group);
            node.pixelX = layout.coordinateX[index];
            node.pixelY = layout.coordinateY[index];
            node.name = technique.getName();
            node.nameWidth = font.width(node.name);
            node.lineHeight = font.lineHeight;
            node.icon = icon(technique);
            nodes.add(node);
            indexById.put(technique.getId(), index);
        }
        routes.addAll(layout.routes);
        hiddenEdges.addAll(layout.hiddenEdges);
    }


    void refreshLearning() {
        Set<String> live = ShuSyncPacket.ClientShuCache.getLearnedIds();
        Set<String> permits = ShuSyncPacket.ClientShuCache.getPermitIds();
        Set<String> comprehended = ShuSyncPacket.ClientShuCache.comprehendedInsights();
        Set<String> active = ShuSyncPacket.ClientShuCache.activeInsights();
        int sword = ShuSyncPacket.ClientShuCache.getSwordLevel();
        int magic = ShuSyncPacket.ClientShuCache.getMagicLevel();
        int stamp = live.hashCode() ^ permits.hashCode() ^ comprehended.hashCode() ^ active.hashCode()
                ^ (sword * 31) ^ (magic * 131);
        if (stamp == learningStamp && swordLevel == sword && magicLevel == magic
                && learnedIds.equals(live) && permitIds.equals(permits)
                && comprehendedInsights.equals(comprehended) && activeInsights.equals(active)) {
            return;
        }
        learnedIds = Set.copyOf(live);
        permitIds = permits;
        comprehendedInsights = Set.copyOf(comprehended);
        activeInsights = Set.copyOf(active);
        swordLevel = sword;
        magicLevel = magic;
        learningStamp = stamp;
        PlayerShuData data = PlayerShuData.view(learnedIds, comprehendedInsights, activeInsights);
        for (TreeNode node : nodes) {
            boolean learned = learnedIds.contains(node.technique.getId());
            boolean unlocked = unlocked(node.technique);
            boolean parents = LearningGraph.parentsSatisfied(data, node.technique.getId());
            boolean graph = LearningGraph.node(node.technique.getId()) != null;
            if (learned) {
                node.state = unlocked ? NodeState.LEARNED : NodeState.LEARNED_LOCKED;
            } else if (graph && parents && unlocked) {
                node.state = NodeState.STUDYABLE;
            } else {
                node.state = NodeState.LOCKED;
            }
        }
    }

    private boolean unlocked(Technique technique) {
        if (permitIds.contains(technique.getId())) {
            return true;
        }
        if (technique.getType() == TechniqueType.UNIVERSAL || technique.getType() == TechniqueType.MOVEMENT) {
            return true;
        }
        int level = technique.getType() == TechniqueType.SWORD ? swordLevel : magicLevel;
        return level >= technique.getUnlockLevel();
    }


    void draw(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        ensureStructure(font);
        refreshLearning();
        graphics.flush();
        drawEdges(graphics, font);
        graphics.flush();
        int hovered = -1;
        for (int index = nodes.size() - 1; index >= 0; index--) {
            if (!nodeVisible(index)) {
                continue;
            }
            if (hits(index, mouseX, mouseY)) {
                hovered = index;
            }
            drawNode(graphics, font, index, hovered == index);
        }
        screen.hoveredNode = hovered;
    }

    private void drawEdges(GuiGraphics graphics, Font font) {
        graphics.flush();
        var buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        Matrix4f pose = graphics.pose().last().pose();
        for (ImprintTreeGeometry.Route route : routes) {
            drawRoute(buffer, pose, font, route, colorOf(route.child));
        }
        graphics.flush();
        // Shared turn stones are texture draws, after the single GUI line batch has flushed.
        Set<Long> stones = new java.util.HashSet<>();
        for (ImprintTreeGeometry.Route route : routes) {
            for (int pointIndex = 1; pointIndex + 1 < route.coordinateX.length; pointIndex++) {
                int pixelX = (int) Math.round(screen.viewHubX + route.coordinateX[pointIndex] * screen.zoom);
                int pixelY = (int) Math.round(screen.viewHubY + route.coordinateY[pointIndex] * screen.zoom);
                long key = ((long) pixelX << 32) ^ (pixelY & 0xffffffffL);
                if (stones.add(key) && !outsideContent(pixelX, pixelY) && !overNodeBounds(pixelX, pixelY))
                    blit(graphics, NODE_SHEET, pixelX - 4, pixelY - 4, 8, 8, 114, 26, 8, 8, 192, 56);
            }
        }
    }


    private boolean overNodeBounds(double pixelX, double pixelY) {
        for (int nodeIndex = 0; nodeIndex < nodes.size(); nodeIndex++) {
            TreeNode node = nodes.get(nodeIndex);
            double halfWidth = Math.max(17, node.nameWidth / 2.0 + 4);
            if (pixelX + 4 >= screenX(nodeIndex) - halfWidth && pixelX - 4 <= screenX(nodeIndex) + halfWidth
                    && pixelY + 4 >= screenY(nodeIndex) - 18 && pixelY - 4 <= screenY(nodeIndex) + 16 + node.lineHeight) return true;
        }
        return false;
    }

    private void drawRoute(VertexConsumer buffer, Matrix4f pose, Font font, ImprintTreeGeometry.Route route, int color) {
        for (int point = 1; point < route.coordinateX.length; point++) {
            if (point == 1 && route.parent == -1) {
                int[] anchor = ImprintTreeGeometry.ANCHORS[route.group];
                append(buffer, pose, font, screen.viewHubX + anchor[0], screen.viewHubY + anchor[1],
                        screen.viewHubX + route.coordinateX[point] * screen.zoom,
                        screen.viewHubY + route.coordinateY[point] * screen.zoom, color, -1, route.child);
                continue;
            }
            append(buffer, pose, font, screen.viewHubX + route.coordinateX[point - 1] * screen.zoom, screen.viewHubY + route.coordinateY[point - 1] * screen.zoom,
                    screen.viewHubX + route.coordinateX[point] * screen.zoom, screen.viewHubY + route.coordinateY[point] * screen.zoom,
                    color, point == 1 ? route.parent : -1, point == route.coordinateX.length - 1 ? route.child : -1);
        }
    }

    private void append(VertexConsumer buffer, Matrix4f pose, Font font,
                       double startX, double startY, double endX, double endY, int color, int parent, int child) {
        double[] visible = clip(startX, startY, endX, endY,
                screen.contentLeft, screen.contentTop, screen.contentRight, screen.contentBottom);
        if (visible == null) {
            return;
        }
        List<double[]> pieces = new ArrayList<>();
        pieces.add(visible);
        pieces = subtract(pieces, screen.altarX + 4, screen.altarY + 4, 176, 184);
        if (parent >= 0) {
            pieces = subtractNode(pieces, font, parent);
        }
        if (child >= 0) {
            pieces = subtractNode(pieces, font, child);
        }
        for (double[] piece : pieces) {
            segment(buffer, pose, piece[0], piece[1] + 1, piece[2], piece[3] + 1, 0xDC030C10);
            segment(buffer, pose, piece[0], piece[1], piece[2], piece[3], color);
        }
    }


    private List<double[]> subtractNode(List<double[]> pieces, Font font, int index) {
        int pixelX = (int) Math.round(screenX(index));
        int pixelY = (int) Math.round(screenY(index));
        TreeNode node = nodes.get(index);
        int left = Math.min(pixelX - 16, pixelX - node.nameWidth / 2 - 3);
        int right = Math.max(pixelX + 16, pixelX + (node.nameWidth + 1) / 2 + 3);
        int top = pixelY - 18;
        int bottom = pixelY + 14 + font.lineHeight + 3;
        return subtract(pieces, left, top, right - left, bottom - top);
    }

    private List<double[]> subtract(List<double[]> pieces, int left, int top, int width, int height) {
        List<double[]> result = new ArrayList<>();
        for (double[] piece : pieces) {
            trim(piece[0], piece[1], piece[2], piece[3], left, top, left + width, top + height, result);
        }
        return result;
    }

    private void trim(double startX, double startY, double endX, double endY,
                      double left, double top, double right, double bottom, List<double[]> result) {
        double deltaX = endX - startX;
        double deltaY = endY - startY;
        if (deltaX * deltaX + deltaY * deltaY < 1.0) {
            return;
        }
        double enter = 0.0;
        double leave = 1.0;
        double[] starts = {startX, startX, startY, startY};
        double[] limits = {left, right, top, bottom};
        double[] deltas = {deltaX, -deltaX, deltaY, -deltaY};
        double[] rates = {deltaX, deltaX, deltaY, deltaY};
        for (int edge = 0; edge < 4; edge++) {
            if (Math.abs(rates[edge]) < 1.0e-7) {
                if ((edge % 2 == 0 && starts[edge] < limits[edge]) || (edge % 2 == 1 && starts[edge] > limits[edge])) {
                    result.add(new double[]{startX, startY, endX, endY});
                    return;
                }
                continue;
            }
            double hit = (limits[edge] - starts[edge]) / rates[edge];
            if (deltas[edge] > 0.0) {
                enter = Math.max(enter, hit);
            } else {
                leave = Math.min(leave, hit);
            }
        }
        if (enter >= leave) {
            result.add(new double[]{startX, startY, endX, endY});
            return;
        }
        if (enter > 0.01) {
            result.add(new double[]{startX, startY, startX + deltaX * enter, startY + deltaY * enter});
        }
        if (leave < 0.99) {
            result.add(new double[]{startX + deltaX * leave, startY + deltaY * leave, endX, endY});
        }
    }


    private void segment(VertexConsumer buffer, Matrix4f pose,
                            double startX, double startY, double endX, double endY, int color) {
        double deltaX = endX - startX;
        double deltaY = endY - startY;
        double length = Math.hypot(deltaX, deltaY);
        if (length < 0.75) {
            return;
        }
        double normalX = -deltaY / length * 0.55;
        double normalY = deltaX / length * 0.55;
        float alpha = ((color >>> 24) & 255) / 255.0F;
        float red = ((color >> 16) & 255) / 255.0F;
        float green = ((color >> 8) & 255) / 255.0F;
        float blue = (color & 255) / 255.0F;
        buffer.vertex(pose, (float) (startX + normalX), (float) (startY + normalY), 0).color(red, green, blue, alpha).endVertex();
        buffer.vertex(pose, (float) (endX + normalX), (float) (endY + normalY), 0).color(red, green, blue, alpha).endVertex();
        buffer.vertex(pose, (float) (endX - normalX), (float) (endY - normalY), 0).color(red, green, blue, alpha).endVertex();
        buffer.vertex(pose, (float) (startX - normalX), (float) (startY - normalY), 0).color(red, green, blue, alpha).endVertex();
    }

    private int colorOf(int index) {
        NodeState state = nodes.get(index).state;
        if (state == NodeState.LOCKED || state == NodeState.LEARNED_LOCKED) {
            return LOCKED_LINE;
        }
        return LINE_COLORS[nodes.get(index).group];
    }


    private void drawNode(GuiGraphics graphics, Font font, int index, boolean hover) {
        TreeNode node = nodes.get(index);
        int pixelX = (int) Math.round(screenX(index));
        int pixelY = (int) Math.round(screenY(index));
        boolean selected = node.technique.getId().equals(screen.selectedTechniqueId);
        boolean locked = node.state == NodeState.LOCKED || node.state == NodeState.LEARNED_LOCKED;
        int sheet = locked ? 7 : node.group;
        blit(graphics, NODE_SHEET, pixelX - 11, pixelY - 11, 22, 22, sheet * 24, 0, 22, 22, 192, 56);
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, node.state == NodeState.LOCKED ? 0.35F : 1.0F);
        TechniqueIconDraw.draw(graphics, node.icon, pixelX - 8, pixelY - 9, 16);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        if (locked) {
            blit(graphics, NODE_SHEET, pixelX + 3, pixelY + 1, 8, 9, 102, 26, 8, 9, 192, 56);
        }
        if (node.state == NodeState.STUDYABLE) {
            blit(graphics, NODE_SHEET, pixelX - 13, pixelY - 13, 26, 26, 28, 26, 26, 26, 192, 56);
            blit(graphics, NODE_SHEET, pixelX + 5, pixelY - 15, 10, 10, 88, 26, 10, 10, 192, 56);
        }
        if (selected) {
            blit(graphics, NODE_SHEET, pixelX - 13, pixelY - 13, 26, 26, 0, 26, 26, 26, 192, 56);
        } else if (hover) {
            blit(graphics, NODE_SHEET, pixelX - 13, pixelY - 13, 26, 26, 56, 26, 26, 26, 192, 56);
        }
        int color = selected ? NAME_SELECTED : node.state == NodeState.STUDYABLE ? NAME_STUDYABLE
                : node.state == NodeState.LOCKED ? NAME_LOCKED : NAME_LEARNED;
        graphics.drawString(font, node.name, pixelX - node.nameWidth / 2, pixelY + 13, color, false);
    }


    void drawTooltip(GuiGraphics graphics, Font font, int index) {
        TreeNode node = nodes.get(index);
        fillTooltip(node);
        int width = 24;
        for (String line : tooltipLines) {
            width = Math.max(width, font.width(line) + 16);
        }
        int height = tooltipLines.size() * 11 + 16;
        int pixelX = (int) Math.round(screenX(index)) + 16;
        int pixelY = (int) Math.round(screenY(index)) - 8;
        if (screen.inventoryOpen() && pixelX + width > screen.drawerX - 6) {
            pixelX = (int) Math.round(screenX(index)) - width - 16;
        }
        pixelX = Math.max(4, Math.min(pixelX, screen.width - width - 4));
        pixelY = Math.max(4, Math.min(pixelY, screen.height - height - 4));
        graphics.fill(pixelX + 4, pixelY + 4, pixelX + width - 4, pixelY + height - 4, 0xF60C2325);
        blitNine(graphics, pixelX, pixelY, width, height);
        for (int line = 0; line < tooltipLines.size(); line++) {
            graphics.drawString(font, tooltipLines.get(line), pixelX + 8, pixelY + 8 + line * 11, tooltipColors.get(line), false);
        }
    }

    private void fillTooltip(TreeNode node) {
        Technique technique = node.technique;
        ItemStack embryo = screen.deskMenu().getEmbryoStack();
        float displayedDamage = BalanceDisplay.panelDamage(technique.getId(), technique.getBaseDamage());
        String signature = technique.getId() + node.state + embryo.getCount() + embryo.getTag()
                + displayedDamage
                + BalanceDisplay.cooldown(technique.getId(), technique.getBaseCooldown())
                + hiddenEdges.hashCode() + learnedIds.hashCode();
        if (signature.equals(tooltipSignature)) {
            return;
        }
        tooltipSignature = signature;
        tooltipLines.clear();
        tooltipColors.clear();
        tip(technique.getName(), 0xFFFFDA83);
        tip(label(node.state) + "  " + attributeName(technique.getAttribute()) + " · "
                + typeName(technique.getType()) + " · " + roleName(technique), 0xFFF9EACB);
        tip(parentsOf(technique), 0xFFC3D6C3);
        if (hiddenParent(technique)) {
            tip(I18n.get("gui.xueximod.imprint.hidden_prerequisite"), 0xFFC3D6C3);
        }
        tip(node.state == NodeState.LEARNED || node.state == NodeState.LEARNED_LOCKED
                ? reactionOf(technique) : costOf(technique),
                node.state == NodeState.STUDYABLE || node.state == NodeState.LOCKED ? 0xFF96EFCA : 0xFFB7F4C8);
        tip("伤害 " + number(displayedDamage)
                + "  冷却 " + BalanceDisplay.cooldown(technique.getId(), technique.getBaseCooldown()) + "t", 0xFFC3D6C3);
    }

    private void tip(String text, int color) {
        tooltipLines.add(text);
        tooltipColors.add(color);
    }


    private String parentsOf(Technique technique) {
        LearningGraph.Node graph = LearningGraph.node(technique.getId());
        if (graph == null || !graph.hasParents()) {
            return "前置：无";
        }
        StringBuilder text = new StringBuilder("前置：");
        for (int group = 0; group < graph.parentGroups().size(); group++) {
            if (group > 0) {
                text.append(" + ");
            }
            boolean met = false;
            List<String> parents = graph.parentGroups().get(group);
            for (int parent = 0; parent < parents.size(); parent++) {
                if (parent > 0) {
                    text.append("/");
                }
                Technique value = TechniqueManager.getById(parents.get(parent));
                text.append(value == null ? parents.get(parent) : value.getName());
                met |= learnedIds.contains(parents.get(parent))
                        || comprehendedInsights.contains(parents.get(parent));
            }
            text.append(met ? "✓" : "×");
        }
        return text.toString();
    }


    private boolean hiddenParent(Technique technique) {
        LearningGraph.Node graph = LearningGraph.node(technique.getId());
        if (graph == null) {
            return false;
        }
        for (List<String> group : graph.parentGroups()) {
            for (String parent : group) {
                if (hiddenEdges.contains(parent + "\u0000" + technique.getId())) {
                    return true;
                }
            }
        }
        return false;
    }

    private String costOf(Technique technique) {
        LearningGraph.Stage stage = LearningGraph.stage(technique.getId());
        ShuAttribute attribute = LearningGraph.embryo(technique);
        ItemStack embryo = screen.deskMenu().getEmbryoStack();
        boolean ready = !embryo.isEmpty() && embryo.getItem() instanceof ShuEmbryoItem
                && ShuEmbryoItem.getAttribute(embryo) == attribute;
        return "参悟：" + attributeName(attribute) + "原胚" + (ready ? "✓" : "×") + " + " + stageName(stage);
    }

    private String reactionOf(Technique technique) {
        ItemStack embryo = screen.deskMenu().getEmbryoStack();
        if (embryo.isEmpty() || !(embryo.getItem() instanceof ShuEmbryoItem)) {
            return "刻印：放入原胚后显示五行相生";
        }
        ElementReaction reaction = ElementReaction.of(ShuEmbryoItem.getAttribute(embryo), technique.getAttribute());
        return reaction.kind() == ElementReaction.Kind.GENERATE ? "五行相生 +10%  " + reaction.describe() : reaction.describe();
    }


    int hit(double mouseX, double mouseY) {
        for (int index = nodes.size() - 1; index >= 0; index--) {
            if (hits(index, mouseX, mouseY)) {
                return index;
            }
        }
        return -1;
    }

    private boolean hits(int index, double mouseX, double mouseY) {
        if (!nodeVisible(index) || outsideContent(mouseX, mouseY)
                || screen.inventoryOpen() && overDrawer(index) || screen.coversControls(mouseX, mouseY)) {
            return false;
        }
        double pixelX = screenX(index);
        double pixelY = screenY(index);
        return mouseX >= pixelX - 12.0 && mouseX <= pixelX + 12.0 && mouseY >= pixelY - 12.0 && mouseY <= pixelY + 12.0;
    }

    private boolean overDrawer(int index) {
        double pixelX = screenX(index);
        double pixelY = screenY(index);
        return pixelX >= screen.drawerX - 14 && pixelX <= screen.drawerX + 192 && pixelY >= screen.drawerY - 6 && pixelY <= screen.drawerY + 122;
    }

    private boolean nodeVisible(int index) {
        TreeNode node = nodes.get(index);
        int pixelX = (int) Math.round(screenX(index));
        int pixelY = (int) Math.round(screenY(index));
        int left = Math.min(pixelX - 18, pixelX - node.nameWidth / 2);
        int right = Math.max(pixelX + 18, pixelX + node.nameWidth / 2);
        return right > screen.contentLeft && left < screen.contentRight
                && pixelY + 14 + node.lineHeight > screen.contentTop && pixelY - 20 < screen.contentBottom;
    }

    private boolean outsideContent(double pixelX, double pixelY) {
        return pixelX < screen.contentLeft || pixelY < screen.contentTop || pixelX >= screen.contentRight || pixelY >= screen.contentBottom;
    }

    private double screenX(int index) {
        return screen.viewHubX + nodes.get(index).pixelX * screen.zoom;
    }

    private double screenY(int index) {
        return screen.viewHubY + nodes.get(index).pixelY * screen.zoom;
    }


    private static double[] clip(double startX, double startY, double endX, double endY,
                                 double left, double top, double right, double bottom) {
        double deltaX = endX - startX;
        double deltaY = endY - startY;
        double start = 0.0;
        double end = 1.0;
        double[] points = {-deltaX, deltaX, -deltaY, deltaY};
        double[] limits = {startX - left, right - startX, startY - top, bottom - startY};
        for (int edge = 0; edge < 4; edge++) {
            if (Math.abs(points[edge]) < 1.0e-8) {
                if (limits[edge] < 0.0) {
                    return null;
                }
            } else {
                double hit = limits[edge] / points[edge];
                if (points[edge] < 0.0) {
                    start = Math.max(start, hit);
                } else {
                    end = Math.min(end, hit);
                }
                if (start > end) {
                    return null;
                }
            }
        }
        return new double[]{startX + deltaX * start, startY + deltaY * start, startX + deltaX * end, startY + deltaY * end};
    }


    private static ResourceLocation icon(Technique technique) {
        return TechniqueIconTextures.select(technique);
    }

    private static String label(NodeState state) {
        return switch (state) {
            case LEARNED, LEARNED_LOCKED -> "已掌握";
            case STUDYABLE -> "可参悟";
            case LOCKED -> "未解锁";
        };
    }

    private static String stageName(LearningGraph.Stage stage) {
        if (stage == LearningGraph.Stage.MYSTIC) return "通玄残简";
        if (stage == LearningGraph.Stage.TRANSCENDENT) return "化境孤本";
        return "凡胎研习简";
    }

    private static String number(float value) {
        return value == (int) value ? Integer.toString((int) value) : String.format("%.1f", value);
    }

    static String typeName(TechniqueType type) {
        return switch (type) {
            case SWORD -> "剑术";
            case MOVEMENT -> "动作";
            case MAGIC -> "术法";
            default -> "通用";
        };
    }

    static String attributeName(ShuAttribute attribute) {
        return switch (attribute) {
            case WOOD -> "木";
            case FIRE -> "火";
            case WATER -> "水";
            case EARTH -> "土";
            case METAL -> "金";
            default -> "无";
        };
    }


    static String roleName(Technique technique) {
        return switch (ruleKind(technique)) {
            case 0 -> "索敌";
            case 1 -> "弹道";
            case 2 -> "规则";
            case 3 -> "动作";
            default -> "攻击";
        };
    }

    static int ruleKind(Technique technique) {
        ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
        if (definition != null && Float.isFinite(definition.chainEnergyScale())
                && Math.abs(definition.chainEnergyScale() - 1.0F) > 0.001F) {
            return 2;
        }
        ChainRole role = definition == null ? null : definition.role();
        if (role == null) {
            return technique.getType() == TechniqueType.MOVEMENT ? 3 : -1;
        }
        return switch (role) {
            case SEEK_SPACE, SEEK_ENTITY, SEEK_SURFACE -> 0;
            case TRAJECTORY_TRACKING, TRAJECTORY_DROP, TRAJECTORY_SCATTER,
                    TRAJECTORY_UPWELL, TRAJECTORY_PARALLEL, TRAJECTORY_MANIPULATION, TRAJECTORY_PIERCING -> 1;
            case RULE_TRIPLE, RULE_DUAL, RULE_STAGGER, RULE_HIT_CONTINUE, RULE_DOMAIN_BIND, RULE_COOPERATIVE,
                    RULE_SEQUENTIAL_AMPLIFY, RULE_GUIDED_RELEASE -> 2;
            case ACTION -> 3;
            default -> -1;
        };
    }

    static int layoutGroup(Technique technique) {
        // Element identity precedes release role: fire actions remain fire, water forms remain water.
        for (int elementIndex = 0; elementIndex < 5; elementIndex++) if (ELEMENT_ORDER[elementIndex] == technique.getAttribute()) return elementIndex;
        // Weapon manipulation, movement and cooperative clones form one nearby martial family.
        if (technique.getType() == TechniqueType.SWORD || technique.getType() == TechniqueType.MOVEMENT
                || technique.getId().equals("clone_body") || technique.getId().equals("rule_cooperative")) return 5;
        int kind = ruleKind(technique);
        return kind >= 0 && kind <= 2 || technique.getId().equals("test_sustained") ? 6 : 5;
    }


    private static void blit(GuiGraphics graphics, ResourceLocation texture,
                             int pixelX, int pixelY, int width, int height,
                             int textureU, int textureV, int regionWidth, int regionHeight, int textureWidth, int textureHeight) {
        graphics.blit(texture, pixelX, pixelY, width, height, textureU, textureV, regionWidth, regionHeight, textureWidth, textureHeight);
    }

    private static void blitNine(GuiGraphics graphics, int pixelX, int pixelY, int width, int height) {
        int corner = 8;
        blit(graphics, TOOLTIP_FRAME, pixelX, pixelY, corner, corner, 0, 0, corner, corner, 24, 24);
        blit(graphics, TOOLTIP_FRAME, pixelX + width - corner, pixelY, corner, corner, 16, 0, corner, corner, 24, 24);
        blit(graphics, TOOLTIP_FRAME, pixelX, pixelY + height - corner, corner, corner, 0, 16, corner, corner, 24, 24);
        blit(graphics, TOOLTIP_FRAME, pixelX + width - corner, pixelY + height - corner, corner, corner, 16, 16, corner, corner, 24, 24);
        if (width > corner * 2) {
            blit(graphics, TOOLTIP_FRAME, pixelX + corner, pixelY, width - corner * 2, corner, 8, 0, 8, corner, 24, 24);
            blit(graphics, TOOLTIP_FRAME, pixelX + corner, pixelY + height - corner, width - corner * 2, corner, 8, 16, 8, corner, 24, 24);
        }
        if (height > corner * 2) {
            blit(graphics, TOOLTIP_FRAME, pixelX, pixelY + corner, corner, height - corner * 2, 0, 8, corner, 8, 24, 24);
            blit(graphics, TOOLTIP_FRAME, pixelX + width - corner, pixelY + corner, corner, height - corner * 2, 16, 8, corner, 8, 24, 24);
        }
    }

    private enum NodeState { LEARNED, LEARNED_LOCKED, STUDYABLE, LOCKED }

    private static final class TreeNode {
        private final Technique technique;
        private final int group;
        private double pixelX;
        private double pixelY;
        private String name = "";
        private int nameWidth;
        private int lineHeight = 9;
        private ResourceLocation icon;
        private NodeState state = NodeState.LOCKED;
        private TreeNode(Technique technique, int group) {
            this.technique = technique;
            this.group = group;
        }
    }

}


