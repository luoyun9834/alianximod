package com.bslx.XueXiMod.training;

import net.minecraft.network.chat.Component;

import java.util.List;

/** 服务端明细包进入客户端界面的隔离入口。 */
public final class TrainingDetailBridge {
    public interface Sink {
        void open(List<Component> lines);
    }

    private static Sink sink = lines -> {
    };

    private TrainingDetailBridge() {
    }

    public static void bind(Sink next) {
        sink = next == null ? lines -> {
        } : next;
    }

    public static void open(List<Component> lines) {
        sink.open(lines == null ? List.of() : lines);
    }
}
