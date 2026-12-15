package com.bslx.XueXiMod.shu.balance;

import com.bslx.XueXiMod.status.wood.peach.PeachCastBalance;

/**
 * 已声明的键才读取快照。没有伤害键时保留调用方原来的金额，避免给剑来一类术式补出倍率。
 */
public final class BalanceDisplay {
    private BalanceDisplay() {
    }

    /**
     * 面板上的结构底伤。剑来和万剑归宗没有伤害键，数字保持结构底伤，不是武器物品伤害。
     * 其余术式才把同一笔结构底伤送进已声明的伤害倍率。
     */
    public static float shownStructuralDamage(String techniqueId, float structuralAmount) {
        if ("sword_come".equals(techniqueId) || "sword_return_all".equals(techniqueId)
                || "parasite_seed".equals(techniqueId)) {
            return structuralAmount;
        }
        return panelDamage(techniqueId, structuralAmount);
    }

    /** 条件宿主的结构伤害为 0。折芳面板显示独立木伤，链上金额仍由原入口计算。 */
    public static float panelDamage(String techniqueId, float structuralAmount) {
        return damage(techniqueId, PeachCastBalance.SNAP.equals(techniqueId)
                ? PeachCastBalance.DEFAULT_SNAP_DAMAGE : structuralAmount);
    }

    public static float damage(String techniqueId, float rawAmount) {
        if (rawAmount == 0f || techniqueId == null || techniqueId.isEmpty()) {
            return rawAmount;
        }
        if (!BalanceService.isDeclared(techniqueId, BalanceKeys.DAMAGE_MULTIPLIER)) {
            return rawAmount;
        }
        return BalanceService.damageContribution(techniqueId, rawAmount).amount();
    }

    public static int cooldown(String techniqueId, int rawTicks) {
        if (rawTicks < 0) {
            return 0;
        }
        if (techniqueId == null || techniqueId.isEmpty()
                || !BalanceService.isDeclared(techniqueId, BalanceKeys.COOLDOWN_TICKS)) {
            return rawTicks;
        }
        return BalanceService.cooldownTicks(techniqueId, rawTicks);
    }

    /**
     * 原始值小于 0 时不读取。原始值是 0 仍会读取，这样覆盖值 0 可以生效。
     * 报价若必须保持 0、不能改读冻结默认值，调用方要在进来之前返回。
     */
    public static int mana(String techniqueId, String parameterKey, int rawAmount) {
        if (rawAmount < 0) {
            return 0;
        }
        if (techniqueId == null || techniqueId.isEmpty() || !BalanceService.isDeclared(techniqueId, parameterKey)) {
            return rawAmount;
        }
        return BalanceService.manaCost(techniqueId, parameterKey, rawAmount);
    }
}
