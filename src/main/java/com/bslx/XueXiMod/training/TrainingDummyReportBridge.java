package com.bslx.XueXiMod.training;

import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.UUID;

/** 客户端报告入口。服务端类加载时不引用客户端类型。 */
public final class TrainingDummyReportBridge {
    public interface Sink {
        void accept(int dummyId, UUID casterId, long castOrder, long roundOrder,
                    UUID reportId, long revision, List<Component> lines);
    }

    private static Sink sink = (dummyId, casterId, castOrder, roundOrder, reportId, revision, lines) -> {
    };

    private TrainingDummyReportBridge() {
    }

    public static void bind(Sink next) {
        sink = next == null ? (dummyId, casterId, castOrder, roundOrder, reportId, revision, lines) -> {
        } : next;
    }

    public static void accept(int dummyId, UUID casterId, long castOrder, long roundOrder,
                              UUID reportId, long revision, List<Component> lines) {
        sink.accept(dummyId, casterId, castOrder, roundOrder, reportId, revision, lines == null ? List.of() : lines);
    }
}
