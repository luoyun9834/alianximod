package com.bslx.XueXiMod.network;

/** 客户端在自己的 Dist 上接住落英显示包。这个类不引用客户端类型。 */
public final class VineMarkLitterBridge {
    public interface Sink {
        void accept(VineMarkLitterPacket packet);
    }

    private static Sink sink = packet -> {
    };

    private VineMarkLitterBridge() {
    }

    public static void bind(Sink next) {
        sink = next == null ? packet -> {
        } : next;
    }

    public static void accept(VineMarkLitterPacket packet) {
        sink.accept(packet);
    }
}
