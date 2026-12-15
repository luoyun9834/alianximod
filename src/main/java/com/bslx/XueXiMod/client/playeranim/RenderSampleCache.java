package com.bslx.XueXiMod.client.playeranim;

import java.util.function.Supplier;

/** 同一渲染 partial 只求解一次。换了 partial 才重新采样。 */
final class RenderSampleCache<T> {
    private boolean ready;
    private float tick = Float.NaN;
    private T value;
    private int solves;

    T get(float tickDelta, Supplier<T> load) {
        float tick = Float.isFinite(tickDelta) ? tickDelta : 0.0F;
        if (this.ready && Float.compare(this.tick, tick) == 0) {
            return this.value;
        }
        this.solves++;
        this.value = load == null ? null : load.get();
        this.tick = tick;
        this.ready = true;
        return this.value;
    }

    void clear() {
        this.ready = false;
        this.tick = Float.NaN;
        this.value = null;
    }

    int solves() {
        return this.solves;
    }
}
