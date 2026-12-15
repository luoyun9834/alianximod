package com.bslx.XueXiMod.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;

/** 列剑 v1 修复的离线路径。它复用接入类里的实际计算，不启动 Forge。 */
public final class SwordArrayRuntimeProof {
    private static final Path PROJECT = Path.of("D:/alianximod");
    private static final String SHEET_HASH = "ec1a85597b857dfdf8c8d0a7dbf463864d37f2b33a52db12aaea5b39d7121fb1";
    private static final int HOVER = 0;
    private static final int FLY = 1;
    private static final int PLANTED = 2;
    private static final int RETURN = 3;
    private static final int HOLD = 5;
    private static int checks;

    private SwordArrayRuntimeProof() {
    }

    public static void main(String[] programArguments) throws Exception {
        proveSheet();
        provePlanted();
        proveFlying();
        proveHover();
        proveLateAndReplay();
        proveGuard();
        System.out.println("SwordArrayRuntimeProof: " + checks + " assertions");
    }

    private static void proveSheet() throws Exception {
        Path sheet = PROJECT.resolve("src/main/resources/assets/xueximod/textures/effect/sword_array_lift_seat_v1.png");
        yes(SHEET_HASH.equals(sha256(sheet)), "confirmed cue sheet");
        yes(SwordArrayMath.RISE_MILLIS == 480, "rise stays 480 ms");
        yes(SwordArrayMath.LIFT_DELAY_MILLIS == 480, "seat follows the rise");
        yes(SwordArrayMath.ROW_CELL_MILLIS[0] == 80, "lift cell stays 80 ms");
        yes(SwordArrayMath.ROW_CELL_MILLIS[1] == 40, "seat cell stays 40 ms");
    }

    private static void provePlanted() {
        Passage passage = new Passage();
        passage.see(PLANTED, 10.0D);
        yes(passage.enter(HOLD, 12.0D), "planted enters once");
        near(passage.height(0.0F), 10.0D, "planted start");
        near(passage.height(0.5F), 11.0D, "planted middle");
        near(passage.height(1.0F), 12.0D, "planted end");
        yes(passage.row(0L) == SwordArrayMath.LIFT_ROW, "planted lift ink");
        yes(passage.row(480L) == SwordArrayMath.SEAT_ROW, "planted seat ink");
        yes(passage.row(680L) < 0, "planted ink ends");
        yes(!passage.enter(HOLD, 12.0D), "held planted sword does not replay");
    }

    private static void proveFlying() {
        Passage passage = new Passage();
        passage.see(FLY, 4.0D);
        yes(passage.enter(HOLD, 6.0D), "flying enters");
        near(passage.height(0.0F), 4.0D, "flying start");
        near(passage.height(1.0F), 6.0D, "flying end");
        yes(passage.row(0L) == SwordArrayMath.LIFT_ROW, "flying lift ink");
    }

    private static void proveHover() {
        Passage passage = new Passage();
        passage.see(HOVER, 8.0D);
        yes(passage.enter(HOLD, 8.0D), "hover enters");
        near(passage.height(0.0F), 8.0D, "hover start");
        near(passage.height(1.0F), 8.0D, "hover end");
        yes(passage.row(0L) == SwordArrayMath.SEAT_ROW, "hover seat ink");
        yes(passage.row(200L) < 0, "hover ink ends");
    }

    private static void proveLateAndReplay() {
        Passage late = new Passage();
        yes(!late.enter(HOLD, 5.0D), "late hold does not play");
        Passage split = new Passage();
        split.see(PLANTED, 10.0D);
        split.sameFrame(PLANTED, 10.0D);
        yes(split.enter(HOLD, 12.0D), "position packet before state still plays");
        near(split.height(0.0F), 10.0D, "split packet starts at the earlier height");
        Passage again = new Passage();
        again.see(PLANTED, 10.0D);
        again.enter(HOLD, 12.0D);
        again.see(FLY, 15.0D);
        yes(again.enter(HOLD, 17.0D), "exit and reentry can play");
        near(again.height(0.0F), 15.0D, "reentry uses the new height");
        Passage returned = new Passage();
        returned.see(RETURN, 1.0D);
        yes(!returned.enter(HOLD, 3.0D), "return is not selectable");
    }

    private static void proveGuard() {
        float[] guard = SwordArrayMath.transformedGuard(0.0F, 180.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F, 0.0F, 0.0F, 0.0F);
        near(guard[0], -0.3546875F, "guard x");
        near(guard[1], -0.6453125F, "guard y");
        near(guard[2], -0.53875F, "guard z");
        float[] fallback = SwordArrayMath.transformedGuard(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F, 0.0F, 0.0F, 0.0F);
        yes(fallback[0] < 0.0F && fallback[2] < 0.0F, "untransformed guard keeps the confirmed side");
    }

    private static final class Passage {
        private SwordArrayMath.Cue cue = new SwordArrayMath.Cue();
        private int priorState = -1;
        private double anchorY;
        private boolean trusted;
        private boolean sameFrame;
        private int sameFrameState = -1;
        private double sameFrameY;

        private void see(int state, double height) {
            cue = new SwordArrayMath.Cue();
            trusted = state == PLANTED || state == HOVER || state == FLY;
            priorState = trusted ? state : -1;
            anchorY = height;
            sameFrame = false;
        }

        private void sameFrame(int state, double fromHeight) {
            sameFrame = true;
            sameFrameState = state;
            sameFrameY = fromHeight;
        }

        private boolean enter(int holdState, double targetHeight) {
            if (holdState != HOLD || !trusted || cue.startedMillis >= 0L) {
                return false;
            }
            int fromState = sameFrame ? sameFrameState : priorState;
            double sourceY = sameFrame ? sameFrameY : anchorY;
            return SwordArrayMath.begin(cue, fromState, sourceY, targetHeight, 0L);
        }

        private double height(float progress) {
            return SwordArrayMath.displayedY(cue, cue.targetY, progress);
        }

        private int row(long age) {
            return SwordArrayMath.inkRow(cue, age);
        }
    }

    private static String sha256(Path path) throws Exception {
        byte[] hashed = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path));
        StringBuilder text = new StringBuilder();
        for (byte value : hashed) {
            text.append(Character.forDigit((value >> 4) & 0xF, 16));
            text.append(Character.forDigit(value & 0xF, 16));
        }
        return text.toString();
    }

    private static void yes(boolean condition, String label) {
        checks++;
        if (!condition) {
            throw new AssertionError(label);
        }
    }

    private static void near(double actual, double expected, String label) {
        checks++;
        if (!Double.isFinite(actual) || Math.abs(actual - expected) > 1.0E-4D) {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }
}
