package com.bslx.XueXiMod.shu.technique.release;

import com.bslx.XueXiMod.shu.balance.BalanceKeys;

/**
 * 幽冥的独立冷却读数。长冷却仍走标准 {@code cooldownTicks}。
 * 这里只提供出手间隔、间隔下限和寿命缓冲，不改领域寿命，也不做减冷却。
 */
public final class IndependentCooldown {
    public static final int CARRIER_GAP_TICKS = 10;
    public static final int MINIMUM_GAP_TICKS = 4;
    public static final int LIFETIME_BUFFER_TICKS = 20;

    private static final IndependentCooldown GLOOM = new IndependentCooldown("fire_nether_gloom");

    private final String techniqueId;

    private IndependentCooldown(String techniqueId) {
        if (techniqueId == null || techniqueId.isBlank()) {
            throw new IllegalArgumentException("独立冷却需要术式标识");
        }
        this.techniqueId = techniqueId;
    }

    /** 幽冥那一份。注册时只交出实例，不读配置。 */
    public static IndependentCooldown gloom() {
        return GLOOM;
    }

    /** 基础出手间隔。未封存或键未声明时回 10。不乘全局冷却。 */
    public int carrierGapTicks() {
        return read(BalanceKeys.CARRIER_GAP_TICKS, CARRIER_GAP_TICKS);
    }

    /** 出手间隔下限。未封存或键未声明时回 4。 */
    public int minimumGapTicks() {
        return read(BalanceKeys.MINIMUM_GAP_TICKS, MINIMUM_GAP_TICKS);
    }

    /** 加在开域实际寿命外的缓冲刻。未封存或键未声明时回 20。 */
    public int lifetimeBufferTicks() {
        return read(BalanceKeys.LIFETIME_BUFFER_TICKS, LIFETIME_BUFFER_TICKS);
    }

    private int read(String parameterKey, int rawTicks) {
        return com.bslx.XueXiMod.shu.technique.release.batch.SpecialBalance.integer(
                techniqueId, parameterKey, rawTicks);
    }
}
