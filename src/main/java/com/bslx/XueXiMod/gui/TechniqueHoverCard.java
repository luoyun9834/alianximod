package com.bslx.XueXiMod.gui;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

final class TechniqueHoverCard {
    private static final ResourceLocation FRAME = ResourceLocation.fromNamespaceAndPath(
            XueXiMod.MOD_ID, "textures/gui/imprint_desk/tooltip_frame_9slice.png");
    private static final int FRAME_SIZE = 24;
    private static final int CORNER = 8;
    private static final int CARD_WIDTH = 230;
    private static final int MARGIN = 5;
    private static final int GAP = 4;
    private static final int FILL = 0xF60E0B1A;
    private static final int VIEW = 0xFFC6E6FF;
    private static final int TITLE = 0xFFF4F7FF;
    private static final int TYPE = 0xFFD5DCEC;
    private static final int LABEL = 0xFF9AA6BE;
    private static final int VALUE = 0xFFE8EEF8;
    private static final int RULE = 0xFF4E4668;
    private static final int HEADER = 0xFFE4D2FF;
    private static final int MARKER = 0xFFCDB6FF;
    private static final int DESCRIPTION = 0xFFD7DCE8;

    private TechniqueHoverCard() {
    }

    static void render(GuiGraphics graphics, Font font,
                       int screenWidth, int screenHeight,
                       int panelX, int panelY, int panelWidth, int panelHeight,
                       int anchorX, int anchorY, int anchorWidth, int anchorHeight,
                       Technique technique, float damage, int cooldown, int mana) {
        if (graphics == null || font == null || technique == null
                || screenWidth <= 0 || screenHeight <= 0
                || anchorWidth <= 0 || anchorHeight <= 0) {
            return;
        }
        int cardWidth = Math.min(CARD_WIDTH, Math.max(CORNER * 2, screenWidth - MARGIN * 2));
        int contentWidth = Math.max(8, cardWidth - 16);
        String attribute = attrName(technique.getAttribute());
        String damageText = trim(damage);
        String cooldownText = Integer.toString(cooldown);
        String manaText = Integer.toString(mana);
        List<FormattedCharSequence> description = wrap(font, technique.getDescription(), contentWidth);
        boolean columns = columnsFit(font, contentWidth, attribute, damageText, cooldownText, manaText);
        int cardHeight = measure(description.size(), columns);
        int[] origin = place(anchorX, anchorY, anchorWidth, anchorHeight, cardWidth, cardHeight,
                screenWidth, screenHeight, panelX, panelY, panelWidth, panelHeight);
        int x = origin[0];
        int y = origin[1];
        graphics.fill(x + 4, y + 4, x + cardWidth - 4, y + cardHeight - 4, FILL);
        blitNine(graphics, x, y, cardWidth, cardHeight);
        drawContents(graphics, font, x, y, cardWidth, contentWidth, columns, technique,
                attribute, damageText, cooldownText, manaText, description);
        drawViewFrame(graphics, anchorX, anchorY, anchorWidth, anchorHeight);
    }

    private static void drawContents(GuiGraphics graphics, Font font, int x, int y, int cardWidth, int contentWidth,
                                    boolean columns, Technique technique, String attribute, String damageText,
                                    String cooldownText, String manaText, List<FormattedCharSequence> description) {
        int textX = x + 8;
        int textRight = x + cardWidth - 8;
        int cursor = y + 8;
        TechniqueIconDraw.draw(graphics, TechniqueIconTextures.select(technique), textX, cursor, 16);
        int titleY = cursor + 4;
        graphics.drawString(font, technique.getName(), textX + 20, titleY, TITLE, false);
        String type = typeName(technique);
        graphics.drawString(font, type, textRight - font.width(type), titleY, TYPE, false);
        cursor += 22;
        if (columns) {
            int mid = textX + contentWidth / 2;
            drawPair(graphics, font, textX, cursor, "属性", attribute);
            drawPair(graphics, font, mid, cursor, "伤害", damageText);
            cursor += 12;
            drawPair(graphics, font, textX, cursor, "冷却", cooldownText);
            drawPair(graphics, font, mid, cursor, "法力消耗", manaText);
            cursor += 12;
        } else {
            drawPair(graphics, font, textX, cursor, "属性", attribute);
            cursor += 12;
            drawPair(graphics, font, textX, cursor, "伤害", damageText);
            cursor += 12;
            drawPair(graphics, font, textX, cursor, "冷却", cooldownText);
            cursor += 12;
            drawPair(graphics, font, textX, cursor, "法力消耗", manaText);
            cursor += 12;
        }
        cursor += 6;
        graphics.fill(textX, cursor, textRight, cursor + 1, RULE);
        cursor += 6;
        graphics.fill(textX, cursor, textX + 2, cursor + 9, MARKER);
        graphics.drawString(font, "效果描述", textX + 6, cursor, HEADER, false);
        cursor += 14;
        for (FormattedCharSequence line : description) {
            graphics.drawString(font, line, textX, cursor, DESCRIPTION, false);
            cursor += 11;
        }
    }

    private static int measure(int descriptionLines, boolean columns) {
        int cursor = 8 + 22 + (columns ? 2 : 4) * 12 + 6 + 1 + 6 + 14;
        cursor += descriptionLines * 11;
        return cursor + 8;
    }

    private static void drawPair(GuiGraphics graphics, Font font, int x, int y, String label, String value) {
        graphics.drawString(font, label, x, y, LABEL, false);
        graphics.drawString(font, value, x + font.width(label) + 4, y, VALUE, false);
    }

    private static boolean columnsFit(Font font, int contentWidth, String attribute, String damage,
                                     String cooldown, String mana) {
        int first = pairWidth(font, "属性", attribute) + 8 + pairWidth(font, "伤害", damage);
        int second = pairWidth(font, "冷却", cooldown) + 8 + pairWidth(font, "法力消耗", mana);
        return first <= contentWidth && second <= contentWidth;
    }

    private static int pairWidth(Font font, String label, String value) {
        return font.width(label) + 4 + font.width(value);
    }

    private static List<FormattedCharSequence> wrap(Font font, String text, int width) {
        List<FormattedCharSequence> lines = new ArrayList<>();
        if (text == null || text.isEmpty() || width <= 0) {
            return lines;
        }
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        String[] paragraphs = normalized.split("\n", -1);
        for (int index = 0; index < paragraphs.length; index++) {
            String paragraph = paragraphs[index];
            if (paragraph.isEmpty()) {
                if (index < paragraphs.length - 1) {
                    lines.add(FormattedCharSequence.EMPTY);
                }
                continue;
            }
            lines.addAll(font.split(Component.literal(paragraph), width));
        }
        return lines;
    }

    private static int[] place(int anchorX, int anchorY, int anchorWidth, int anchorHeight,
                              int cardWidth, int cardHeight, int screenWidth, int screenHeight,
                              int panelX, int panelY, int panelWidth, int panelHeight) {
        int screenLeft = MARGIN;
        int screenTop = MARGIN;
        int screenRight = screenWidth - MARGIN;
        int screenBottom = screenHeight - MARGIN;
        int panelLeft = panelX + MARGIN;
        int panelTop = panelY + MARGIN;
        int panelRight = panelX + panelWidth - MARGIN;
        int panelBottom = panelY + panelHeight - MARGIN;
        int preferLeft = Math.max(screenLeft, panelLeft);
        int preferTop = Math.max(screenTop, panelTop);
        int preferRight = Math.min(screenRight, panelRight);
        int preferBottom = Math.min(screenBottom, panelBottom);
        int[] insidePanel = null;
        if (preferRight - preferLeft >= cardWidth && preferBottom - preferTop >= cardHeight) {
            insidePanel = find(anchorX, anchorY, anchorWidth, anchorHeight, cardWidth, cardHeight,
                    preferLeft, preferTop, preferRight, preferBottom);
        }
        if (insidePanel != null) {
            return insidePanel;
        }
        int[] insideScreen = find(anchorX, anchorY, anchorWidth, anchorHeight, cardWidth, cardHeight,
                screenLeft, screenTop, screenRight, screenBottom);
        if (insideScreen != null) {
            return insideScreen;
        }
        int x = slide(anchorX + anchorWidth + GAP, cardWidth, screenLeft, screenRight);
        int y = slide(anchorY + (anchorHeight - cardHeight) / 2, cardHeight, screenTop, screenBottom);
        if (overlaps(x, y, cardWidth, cardHeight, anchorX, anchorY, anchorWidth, anchorHeight)) {
            int above = anchorY - GAP - cardHeight;
            int below = anchorY + anchorHeight + GAP;
            y = screenBottom - (anchorY + anchorHeight) >= anchorY - screenTop ? below : above;
            y = slide(y, cardHeight, screenTop, screenBottom);
            x = slide(anchorX + (anchorWidth - cardWidth) / 2, cardWidth, screenLeft, screenRight);
        }
        return new int[] {x, y};
    }

    private static int[] find(int anchorX, int anchorY, int anchorWidth, int anchorHeight,
                             int cardWidth, int cardHeight, int minX, int minY, int maxX, int maxY) {
        int spaceRight = maxX - (anchorX + anchorWidth + GAP);
        int spaceLeft = anchorX - GAP - minX;
        int spaceBelow = maxY - (anchorY + anchorHeight + GAP);
        int spaceAbove = anchorY - GAP - minY;
        boolean rightFirst = spaceRight >= spaceLeft;
        boolean belowFirst = spaceBelow >= spaceAbove;
        int[][] order = {
                horizontal(anchorX, anchorY, anchorWidth, anchorHeight, cardWidth, cardHeight, rightFirst, minX, minY, maxX, maxY),
                horizontal(anchorX, anchorY, anchorWidth, anchorHeight, cardWidth, cardHeight, !rightFirst, minX, minY, maxX, maxY),
                vertical(anchorX, anchorY, anchorWidth, anchorHeight, cardWidth, cardHeight, belowFirst, minX, minY, maxX, maxY),
                vertical(anchorX, anchorY, anchorWidth, anchorHeight, cardWidth, cardHeight, !belowFirst, minX, minY, maxX, maxY)
        };
        for (int[] candidate : order) {
            if (candidate != null) {
                return candidate;
            }
        }
        return null;
    }

    private static int[] horizontal(int anchorX, int anchorY, int anchorWidth, int anchorHeight,
                                   int cardWidth, int cardHeight, boolean toRight,
                                   int minX, int minY, int maxX, int maxY) {
        int x = toRight ? anchorX + anchorWidth + GAP : anchorX - GAP - cardWidth;
        int y = slide(anchorY + (anchorHeight - cardHeight) / 2, cardHeight, minY, maxY);
        if (x < minX || x + cardWidth > maxX || y < minY || y + cardHeight > maxY) {
            return null;
        }
        if (overlaps(x, y, cardWidth, cardHeight, anchorX, anchorY, anchorWidth, anchorHeight)) {
            return null;
        }
        return new int[] {x, y};
    }

    private static int[] vertical(int anchorX, int anchorY, int anchorWidth, int anchorHeight,
                                 int cardWidth, int cardHeight, boolean below,
                                 int minX, int minY, int maxX, int maxY) {
        int y = below ? anchorY + anchorHeight + GAP : anchorY - GAP - cardHeight;
        int x = slide(anchorX + (anchorWidth - cardWidth) / 2, cardWidth, minX, maxX);
        if (x < minX || x + cardWidth > maxX || y < minY || y + cardHeight > maxY) {
            return null;
        }
        if (overlaps(x, y, cardWidth, cardHeight, anchorX, anchorY, anchorWidth, anchorHeight)) {
            return null;
        }
        return new int[] {x, y};
    }

    private static int slide(int value, int size, int min, int max) {
        int limit = max - size;
        if (limit < min) {
            return min;
        }
        return Math.max(min, Math.min(value, limit));
    }

    private static boolean overlaps(int x, int y, int width, int height,
                                   int anchorX, int anchorY, int anchorWidth, int anchorHeight) {
        return x < anchorX + anchorWidth && x + width > anchorX
                && y < anchorY + anchorHeight && y + height > anchorY;
    }

    private static void drawViewFrame(GuiGraphics graphics, int x, int y, int width, int height) {
        int arm = Math.max(2, Math.min(5, Math.min(width, height) / 2));
        graphics.fill(x - 1, y - 1, x - 1 + arm, y, VIEW);
        graphics.fill(x - 1, y, x, y - 1 + arm, VIEW);
        graphics.fill(x + width + 1 - arm, y - 1, x + width + 1, y, VIEW);
        graphics.fill(x + width, y - 1, x + width + 1, y - 1 + arm, VIEW);
        graphics.fill(x - 1, y + height, x - 1 + arm, y + height + 1, VIEW);
        graphics.fill(x - 1, y + height + 1 - arm, x, y + height + 1, VIEW);
        graphics.fill(x + width + 1 - arm, y + height, x + width + 1, y + height + 1, VIEW);
        graphics.fill(x + width, y + height + 1 - arm, x + width + 1, y + height + 1, VIEW);
    }

    private static void blitNine(GuiGraphics graphics, int x, int y, int width, int height) {
        blit(graphics, x, y, CORNER, CORNER, 0, 0);
        blit(graphics, x + width - CORNER, y, CORNER, CORNER, FRAME_SIZE - CORNER, 0);
        blit(graphics, x, y + height - CORNER, CORNER, CORNER, 0, FRAME_SIZE - CORNER);
        blit(graphics, x + width - CORNER, y + height - CORNER, CORNER, CORNER, FRAME_SIZE - CORNER, FRAME_SIZE - CORNER);
        if (width > CORNER * 2) {
            blit(graphics, x + CORNER, y, width - CORNER * 2, CORNER, CORNER, 0, CORNER, CORNER);
            blit(graphics, x + CORNER, y + height - CORNER, width - CORNER * 2, CORNER, CORNER, FRAME_SIZE - CORNER, CORNER, CORNER);
        }
        if (height > CORNER * 2) {
            blit(graphics, x, y + CORNER, CORNER, height - CORNER * 2, 0, CORNER, CORNER, CORNER);
            blit(graphics, x + width - CORNER, y + CORNER, CORNER, height - CORNER * 2, FRAME_SIZE - CORNER, CORNER, CORNER, CORNER);
        }
    }

    private static void blit(GuiGraphics graphics, int x, int y, int width, int height, int u, int v) {
        blit(graphics, x, y, width, height, u, v, width, height);
    }

    private static void blit(GuiGraphics graphics, int x, int y, int width, int height,
                            int u, int v, int regionWidth, int regionHeight) {
        graphics.blit(FRAME, x, y, width, height, u, v, regionWidth, regionHeight, FRAME_SIZE, FRAME_SIZE);
    }

    private static String typeName(Technique technique) {
        ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
        if (definition != null && definition.domain() != null) {
            return technique.isEnchantment() ? "领域附魔" : "领域术式";
        }
        return switch (technique.getType()) {
            case SWORD -> "剑术";
            case MAGIC -> "术法";
            case MOVEMENT -> "动作";
            case UNIVERSAL -> "常用";
        };
    }

    private static String attrName(ShuAttribute attribute) {
        if (attribute == null) {
            return "无";
        }
        return switch (attribute) {
            case NONE -> "无";
            case WOOD -> "木";
            case FIRE -> "火";
            case WATER -> "水";
            case EARTH -> "土";
            case METAL -> "金";
        };
    }

    private static String trim(float value) {
        if (value == (int) value) {
            return Integer.toString((int) value);
        }
        return Float.toString(value);
    }
}
