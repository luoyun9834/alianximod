package com.bslx.XueXiMod.network;

/** 客户端接住排澜外观。公共包不引用客户端类型。 */
public final class WaterDisperseVisualBridge {
    public interface Sink {
        void accept(WaterDisperseVisualPacket packet);
    }

    private static Sink sink = packet -> {
    };

    private WaterDisperseVisualBridge() {
    }

    public static void bind(Sink next) {
        sink = next == null ? packet -> {
        } : next;
    }

    public static void accept(WaterDisperseVisualPacket packet) {
        sink.accept(packet);
    }
}
