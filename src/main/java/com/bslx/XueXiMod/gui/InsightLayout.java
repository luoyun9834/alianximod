package com.bslx.XueXiMod.gui;

/** 领悟页的固定布局。绘制和点击使用同一套数值，不读玩家数据。 */
public final class InsightLayout {
    public static final int PANEL_WIDTH = 248;
    public static final int PANEL_HEIGHT = 252;
    public static final int MARGIN = 4;
    public static final int HEADER_HEIGHT = 46;
    public static final int FOOTER_HEIGHT = 26;
    public static final int TITLE_Y = 14;
    public static final int POINTS_Y = 26;
    public static final int HINT_Y = 38;
    public static final int ROW_COUNT = 8;
    public static final int ROW_HEIGHT = 22;
    public static final int ROW_BUTTON_X = 176;
    public static final int ROW_BUTTON_WIDTH = 60;
    public static final int ROW_BUTTON_HEIGHT = 16;
    public static final int BACK_WIDTH = 60;
    public static final int BACK_HEIGHT = 16;

    private InsightLayout() {
    }

    public static int left(int screenWidth) {
        return Math.max(MARGIN, (Math.max(0, screenWidth) - PANEL_WIDTH) / 2);
    }

    public static int top(int screenHeight) {
        int height = Math.max(0, screenHeight);
        if (height >= PANEL_HEIGHT + MARGIN * 2) {
            return (height - PANEL_HEIGHT) / 2;
        }
        return Math.min(MARGIN, height - PANEL_HEIGHT);
    }

    public static int rowY(int top, int index) {
        return top + HEADER_HEIGHT + index * ROW_HEIGHT;
    }

    public static int backX(int left) {
        return left + PANEL_WIDTH - BACK_WIDTH - 12;
    }

    public static int backY(int top) {
        return top + PANEL_HEIGHT - FOOTER_HEIGHT + 4;
    }

    public static boolean contains(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }
}
