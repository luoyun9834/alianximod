package com.bslx.XueXiMod.training;

/** 客户端 DPS 入口。服务端类加载时不引用客户端类型。 */
public final class TrainingDummyDpsBridge {
    public interface Sink {
        void accept(int dummyId, long revision, double perSecond);
    }

    private static Sink sink = (dummyId, revision, perSecond) -> {
    };

    private TrainingDummyDpsBridge() {
    }

    public static void bind(Sink next) {
        sink = next == null ? (dummyId, revision, perSecond) -> {
        } : next;
    }

    public static void accept(int dummyId, long revision, double perSecond) {
        sink.accept(dummyId, revision, perSecond);
    }
}
