package com.bslx.XueXiMod.network;

/** 客户端接住伏棘外观。公共包不引用客户端类型。 */
public final class RoseBriarBloomVisualBridge {
    public interface Sink {
        void accept(RoseBriarBloomVisualPacket packet);
    }

    private static Sink sink = packet -> {
    };

    private RoseBriarBloomVisualBridge() {
    }

    public static void bind(Sink next) {
        sink = next == null ? packet -> {
        } : next;
    }

    public static void accept(RoseBriarBloomVisualPacket packet) {
        sink.accept(packet);
    }
}
