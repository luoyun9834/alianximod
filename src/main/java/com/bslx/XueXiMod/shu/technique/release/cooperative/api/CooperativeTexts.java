package com.bslx.XueXiMod.shu.technique.release.cooperative.api;

/** 整体拒绝和成功单人出招分别显示，不能把协同不可用说成整次攻击失败。 */
public final class CooperativeTexts {
    public static final String UNADAPTED_ATTACK_KEY = "gui.xueximod.cooperative.unadapted_attack";
    public static final String UNADAPTED_ATTACK_SENTENCE = "后续攻击尚未适配该动作/协同";

    private CooperativeTexts() {
    }

    public static String soloKey(CancelReason reason) {
        return "gui.xueximod.cooperative.solo." + switch (reason) {
            case NO_ACTOR -> "missing";
            case ACTOR_BUSY -> "busy";
            case ACTOR_COOLING_DOWN -> "cooldown";
            case ACTOR_TOO_FAR -> "distance";
            case ACTOR_BLOCKED -> "blocked";
            case UNSAFE_STANCE -> "unsafe";
            case REGION_UNLOADED -> "unloaded";
            case STANCE_DRIFT -> "drift";
            case PREPARE_TIMEOUT -> "timeout";
            case COOPERATION_UNAFFORDABLE -> "mana";
            case BUDGET_EXHAUSTED -> "capacity";
            case SYNC_UNSUPPORTED -> "sync_unsupported";
            case PUBLISH_FAILED -> "publish";
            default -> "unavailable";
        };
    }
}
