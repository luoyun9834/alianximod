package com.bslx.XueXiMod.network;

/** 客户端接住棘鞭外观。公共包不引用客户端类型。 */
public final class RoseThornWhipVisualBridge {
    public interface Sink {
        void accept(RoseThornWhipVisualPacket packet);
    }

    private static Sink sink = packet -> {
    };

    private RoseThornWhipVisualBridge() {
    }

    public static void bind(Sink next) {
        sink = next == null ? packet -> {
        } : next;
    }

    public static void accept(RoseThornWhipVisualPacket packet) {
        sink.accept(packet);
    }
}
