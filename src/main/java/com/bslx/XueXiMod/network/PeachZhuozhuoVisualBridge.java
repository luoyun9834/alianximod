package com.bslx.XueXiMod.network;

import java.util.function.Consumer;

/** 服务端只登记视觉包，客户端渲染器在启动时接上。 */
public final class PeachZhuozhuoVisualBridge {
    private static Consumer<PeachZhuozhuoVisualPacket> receiver = packet -> {
    };

    private PeachZhuozhuoVisualBridge() {
    }

    public static void bind(Consumer<PeachZhuozhuoVisualPacket> next) {
        receiver = next == null ? packet -> {
        } : next;
    }

    public static void accept(PeachZhuozhuoVisualPacket packet) {
        if (packet != null) {
            receiver.accept(packet);
        }
    }
}
