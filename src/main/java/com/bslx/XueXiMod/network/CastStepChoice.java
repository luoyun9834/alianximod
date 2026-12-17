package com.bslx.XueXiMod.network;

import java.util.List;

/** 一次选步的结果。冷却占满或按住停步时没有可执行切片。 */
final class CastStepChoice {
    static final int READY = 0;
    static final int COOLING = 1;
    static final int WAIT_PRESS = 2;

    private final int kind;
    private final CastStepSelection selection;
    private final List<IndependentCooldownRules.HostRef> hosts;

    private CastStepChoice(int kind, CastStepSelection selection, List<IndependentCooldownRules.HostRef> hosts) {
        this.kind = kind;
        this.selection = selection;
        this.hosts = hosts == null ? List.of() : List.copyOf(hosts);
    }

    static CastStepChoice ready(CastStepSelection selection, List<IndependentCooldownRules.HostRef> hosts) {
        return new CastStepChoice(READY, selection, hosts);
    }

    static CastStepChoice cooling() {
        return new CastStepChoice(COOLING, null, List.of());
    }

    static CastStepChoice waitForPress() {
        return new CastStepChoice(WAIT_PRESS, null, List.of());
    }

    int kind() {
        return kind;
    }

    CastStepSelection selection() {
        return selection;
    }

    List<IndependentCooldownRules.HostRef> hosts() {
        return hosts;
    }
}
