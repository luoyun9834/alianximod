package com.bslx.XueXiMod.network;

/** 客户端接住浪外观。公共包不引用客户端类型。 */
public final class WaterWaveVisualBridge {
    public interface Sink {
        void accept(WaterWaveVisualPacket packet);
    }

    private static Sink sink = packet -> {
    };

    private WaterWaveVisualBridge() {
    }

    public static void bind(Sink next) {
        sink = next == null ? packet -> {
        } : next;
    }

    public static void accept(WaterWaveVisualPacket packet) {
        sink.accept(packet);
    }
}
