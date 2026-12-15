package com.bslx.XueXiMod.network;

/** 折芳落英的客户端入口。服务端只投递已入账的事实。 */
public final class PeachSnapVisualBridge {
    public interface Sink {
        void accept(PeachSnapVisualPacket packet);
    }

    private static Sink sink = packet -> {
    };

    private PeachSnapVisualBridge() {
    }

    public static void bind(Sink next) {
        sink = next == null ? packet -> {
        } : next;
    }

    public static void accept(PeachSnapVisualPacket packet) {
        sink.accept(packet);
    }
}
