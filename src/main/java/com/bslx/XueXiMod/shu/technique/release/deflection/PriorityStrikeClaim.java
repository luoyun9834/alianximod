package com.bslx.XueXiMod.shu.technique.release.deflection;

/**
 * 护体之前的优先承接。认下后，这一击不再进入水环偏转、水环卸伤和同类护体。
 * 后续止水·息澜也登记到这里，不在公共结算里按术式编号分叉。
 */
public interface PriorityStrikeClaim {
    /** 数值越小越先询问。同级按登记顺序。 */
    default int priority() {
        return 0;
    }

    /**
     * 只查询这一击现在能否由这个承接者认下。
     * 不收窗、不扣水势、不反击，也不改写伤害。
     */
    default boolean available(IncomingStrikeOffer offer) {
        return false;
    }

    /**
     * 认下这次攻击时返回真。
     * 返回真表示原攻击不再进入护体。近战由受伤事件改写剩余伤害；
     * 提前拦截的弹体由承接者自行结算剩余伤害。
     */
    boolean claim(IncomingStrikeOffer offer);
}
