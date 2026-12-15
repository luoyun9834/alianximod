package com.bslx.XueXiMod.shu.technique.release.cooperative.api;

import org.jetbrains.annotations.Nullable;

/** 尚在归位、已到位，或带有原因的单人回退。失败时占用已经释放。 */
public record PreparationState(boolean ready, @Nullable CancelReason failure) {
    public static final PreparationState PREPARING = new PreparationState(false, null);
    public static final PreparationState READY = new PreparationState(true, null);

    public PreparationState {
        if (ready && failure != null) {
            throw new IllegalArgumentException("归位成功不能同时带有失败原因");
        }
    }
}
