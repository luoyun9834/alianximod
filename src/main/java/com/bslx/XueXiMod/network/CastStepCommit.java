package com.bslx.XueXiMod.network;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** 一次请求的游标终态。立即执行和延迟会话共用，成功、取消都只生效一次。 */
final class CastStepCommit {
    interface CursorWriter {
        boolean commit(int expectedCursor, int selectedCursor, int stepCount);
    }

    private final String signature;
    private final int slot;
    private final int expectedCursor;
    private final int selectedCursor;
    private final int stepCount;
    private final CursorWriter cursorWriter;
    private boolean cursorAllowed;
    private int phase;

    CastStepCommit(ServerPlayer player, ItemStack carrier, int slot, CastStepSelection selection) {
        this(selection.signature(), slot, selection.initialCursor(), selection.selectedCursor(), selection.stepCount(),
                (expectedCursor, selectedCursor, countedSteps) -> ChainProgress.commit(
                        player, carrier, slot, selection.signature(), expectedCursor, selectedCursor, countedSteps));
    }

    CastStepCommit(String signature, int slot, int expectedCursor, int selectedCursor, int stepCount,
                   CursorWriter cursorWriter) {
        this.signature = signature == null ? "" : signature;
        this.slot = slot;
        this.expectedCursor = expectedCursor;
        this.selectedCursor = selectedCursor;
        this.stepCount = stepCount;
        this.cursorWriter = cursorWriter;
    }

    String signature() {
        return signature;
    }

    int slot() {
        return slot;
    }

    /** 这次已经有真实发布，或属于允许推进的自身状态例外。 */
    void allowCursor() {
        if (phase == 0) {
            cursorAllowed = true;
        }
    }

    boolean commitSuccess(ServerPlayer player, ItemStack carrier) {
        if (player == null) {
            return commitSuccess("");
        }
        ItemStack liveHand = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (!ChainProgress.sameCarrier(carrier, liveHand, signature)) {
            return commitSuccess("");
        }
        return commitSuccess(ChainProgress.liveAssembly(player, liveHand, slot, signature));
    }

    boolean commitSuccess(String liveSignature) {
        if (phase != 0) {
            return false;
        }
        if (!cursorAllowed || stepCount <= 0 || liveSignature == null || !liveSignature.equals(signature)) {
            phase = 2;
            return false;
        }
        boolean wrote = cursorWriter != null && cursorWriter.commit(expectedCursor, selectedCursor, stepCount);
        phase = wrote ? 1 : 2;
        return wrote;
    }

    void cancel() {
        if (phase == 0) {
            phase = 2;
        }
    }

    boolean open() {
        return phase == 0;
    }

    boolean committed() {
        return phase == 1;
    }
}
