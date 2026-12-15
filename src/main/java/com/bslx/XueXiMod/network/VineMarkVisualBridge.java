package com.bslx.XueXiMod.network;

/** 客户端在自己的 Dist 上接住缠枝显示包。这个类不引用客户端类型。 */
public final class VineMarkVisualBridge {
    public interface Sink {
        void accept(VineMarkVisualPacket packet);
    }

    private static Sink sink = packet -> {
    };

    private VineMarkVisualBridge() {
    }

    public static void bind(Sink next) {
        sink = next == null ? packet -> {
        } : next;
    }

    public static void accept(VineMarkVisualPacket packet) {
        sink.accept(packet);
    }
}
