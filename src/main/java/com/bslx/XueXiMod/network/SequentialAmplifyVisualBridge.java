package com.bslx.XueXiMod.network;

/** 客户端接住递势短光。公共包不引用客户端类型。 */
public final class SequentialAmplifyVisualBridge {
    public interface Sink {
        void accept(SequentialAmplifyVisualPacket packet);
    }

    private static Sink sink = packet -> {
    };

    private SequentialAmplifyVisualBridge() {
    }

    public static void bind(Sink next) {
        sink = next == null ? packet -> {
        } : next;
    }

    public static void accept(SequentialAmplifyVisualPacket packet) {
        sink.accept(packet);
    }
}
