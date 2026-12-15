package com.bslx.XueXiMod.network;

/** 客户端接住引导外观。公共包不引用客户端类型。 */
public final class GuidedReleaseVisualBridge {
    public interface Sink {
        void accept(GuidedReleaseVisualPacket packet);
    }

    private static Sink sink = packet -> {
    };

    private GuidedReleaseVisualBridge() {
    }

    public static void bind(Sink next) {
        sink = next == null ? packet -> {
        } : next;
    }

    public static Sink sink() {
        return sink;
    }

    public static void accept(GuidedReleaseVisualPacket packet) {
        sink.accept(packet);
    }
}
