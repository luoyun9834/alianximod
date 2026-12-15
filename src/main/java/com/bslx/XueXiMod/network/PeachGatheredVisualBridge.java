package com.bslx.XueXiMod.network;

/** 客户端接住聚瓣外观。公共包不引用客户端类型。 */
public final class PeachGatheredVisualBridge {
    public interface Sink {
        void accept(PeachGatheredVisualPacket packet);
    }

    private static Sink sink = packet -> {
    };

    private PeachGatheredVisualBridge() {
    }

    public static void bind(Sink next) {
        sink = next == null ? packet -> {
        } : next;
    }

    public static void accept(PeachGatheredVisualPacket packet) {
        sink.accept(packet);
    }
}
