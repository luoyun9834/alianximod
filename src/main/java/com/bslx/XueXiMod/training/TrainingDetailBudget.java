package com.bslx.XueXiMod.training;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 明细包的行数、单行和累计字节上限。
 * 帧长度不能超过 Varint21 的 21 位，否则整包无法发送。
 */
public final class TrainingDetailBudget {
    public static final int FRAME_LIMIT = (1 << 21) - 1;
    public static final int FRAMING_MARGIN = 128;
    public static final int MAXIMUM_PAYLOAD = FRAME_LIMIT - FRAMING_MARGIN;
    public static final int MAXIMUM_LINES = 420;
    public static final int MAXIMUM_COMPONENT = 8192;
    private static final int COUNT_PREFIX = 5;

    private TrainingDetailBudget() {
    }

    public static List<Component> bound(List<Component> lines) {
        if (lines == null || lines.isEmpty()) {
            return List.of();
        }
        if (fits(lines)) {
            return List.copyOf(lines);
        }
        return pack(lines);
    }

    public static int encodedSize(Component line) {
        if (line == null) {
            return -1;
        }
        String encoded = Component.Serializer.toJson(line);
        if (encoded == null || encoded.length() > MAXIMUM_COMPONENT) {
            return -1;
        }
        byte[] utf8Bytes = encoded.getBytes(StandardCharsets.UTF_8);
        if (utf8Bytes.length > FriendlyByteBuf.MAX_COMPONENT_STRING_LENGTH) {
            return -1;
        }
        return varIntSize(utf8Bytes.length) + utf8Bytes.length;
    }

    public static int payloadSize(List<Component> lines) {
        int total = COUNT_PREFIX;
        if (lines == null) {
            return total;
        }
        for (Component line : lines) {
            int size = encodedSize(line);
            if (size > 0) {
                total += size;
            }
        }
        return total;
    }

    private static boolean fits(List<Component> lines) {
        if (lines.size() > MAXIMUM_LINES) {
            return false;
        }
        int used = COUNT_PREFIX;
        for (Component line : lines) {
            int size = encodedSize(line);
            if (size < 0) {
                return false;
            }
            used += size;
            if (used > MAXIMUM_PAYLOAD) {
                return false;
            }
        }
        return true;
    }

    private static List<Component> pack(List<Component> lines) {
        Component notice = Component.translatable("message.xueximod.training_dummy.detail_truncated");
        int noticeSize = encodedSize(notice);
        if (noticeSize < 0) {
            notice = Component.literal("...");
            noticeSize = encodedSize(notice);
        }
        List<Component> accepted = new ArrayList<>();
        int used = COUNT_PREFIX;
        boolean truncated = false;
        for (Component line : lines) {
            if (line == null) {
                continue;
            }
            if (accepted.size() >= MAXIMUM_LINES) {
                truncated = true;
                break;
            }
            int size = encodedSize(line);
            if (size < 0) {
                truncated = true;
                continue;
            }
            int reserved = noticeSize > 0 ? noticeSize : 0;
            if (used + size + reserved > MAXIMUM_PAYLOAD) {
                truncated = true;
                break;
            }
            accepted.add(line);
            used += size;
        }
        if (truncated && noticeSize > 0 && used + noticeSize <= MAXIMUM_PAYLOAD
                && accepted.size() < MAXIMUM_LINES) {
            accepted.add(notice);
        }
        return List.copyOf(accepted);
    }

    private static int varIntSize(int value) {
        int size = 1;
        int remaining = value;
        while ((remaining & ~0x7F) != 0) {
            size++;
            remaining >>>= 7;
        }
        return size;
    }
}
