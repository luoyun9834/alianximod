package com.bslx.XueXiMod.worldinteraction;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * 观察档计数。只记录会进入试验的次数和跳过原因，不改变玩法。
 * 文本只含档位、次数和原因，不含坐标。
 */
public final class WorldObservation {
    private final Map<String, Long> counts = new LinkedHashMap<>();

    /** 观察和试行共用的一次结果。adopt 为真时生产才返回实际结果。 */
    public record Effect(boolean candidate, boolean success, boolean adopt, String skip) {
    }

    public static Effect bankEffect(boolean trial, boolean shore, boolean accepted) {
        if (!shore) {
            return new Effect(false, false, false, "noshore");
        }
        if (!accepted) {
            return new Effect(false, false, false, "blocked");
        }
        return new Effect(true, trial, trial, null);
    }

    public static Effect quenchEffect(boolean trial, boolean canCool, boolean cooled) {
        if (!canCool) {
            return new Effect(false, false, false, "uncoolable");
        }
        if (!trial) {
            return new Effect(true, false, false, null);
        }
        if (!cooled) {
            return new Effect(true, false, false, "unconfirmed");
        }
        return new Effect(true, true, true, null);
    }

    public void record(Effect effect, String action) {
        if (effect == null) {
            return;
        }
        if (effect.skip() != null) {
            skip(effect.skip());
        }
        if (effect.candidate()) {
            candidate(1);
        }
        if (effect.candidate() && effect.skip() == null && !effect.adopt()) {
            observe(action);
        }
        if ("bank".equals(action) && effect.success()) {
            bank(true);
        } else if ("bank".equals(action) && "noshore".equals(effect.skip())) {
            bank(false);
        }
        if (effect.success()) {
            if ("quench".equals(action)) {
                quench();
            }
            success();
        }
    }

    public void admission(boolean accepted, String reason) {
        add(accepted ? "admitted" : "refused." + reason, 1L);
    }

    public void bank(boolean selected) {
        add(selected ? "bank.selected" : "bank.plain", 1L);
    }

    public void quench() {
        add("quench.consumed", 1L);
    }

    public void observe(String action) {
        add("observed." + action, 1L);
    }

    public void skip(String reason) {
        add("skipped." + reason, 1L);
    }

    public void attempt() {
        add("attempt", 1L);
    }

    public void candidate(int count) {
        add("candidate", count);
    }

    public void success() {
        add("success", 1L);
    }

    public void reclaim(int count) {
        add("reclaimed", count);
    }

    public long count(String key) {
        return counts.getOrDefault(key, 0L);
    }

    public Map<String, Long> snapshot() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(counts));
    }

    public void reset() {
        counts.clear();
    }

    public static String format(String woodMode, String fireMode, int activeFaces, Map<String, Long> counts) {
        Map<String, Long> safe = counts == null ? Map.of() : counts;
        return """
                世界联动状态
                woodLink %s
                %s
                fireLink %s
                %s
                活跃面 %d
                已回收 %d
                额外尝试 %d
                限额跳过 %d
                同源去重 %d
                有效候选 %d
                试行成功 %d
                原因 %s
                """.formatted(
                label(woodMode),
                gloss(woodMode),
                label(fireMode),
                gloss(fireMode),
                Math.max(0, activeFaces),
                value(safe, "reclaimed"),
                value(safe, "attempt"),
                value(safe, "skipped.budget"),
                value(safe, "skipped.duplicate"),
                value(safe, "candidate"),
                value(safe, "success"),
                reasons(safe));
    }

    private static String label(String mode) {
        return switch (mode == null ? "" : mode) {
            case "OBSERVE" -> "观察";
            case "TRIAL" -> "试行";
            default -> "关闭";
        };
    }

    private static String gloss(String mode) {
        return switch (mode == null ? "" : mode) {
            case "OBSERVE" -> "这一档只计数，不改变本次结果";
            case "TRIAL" -> "这一档确认后才改变本次结果";
            default -> "这一档不取样，也不建立索引";
        };
    }

    private static String reasons(Map<String, Long> counts) {
        TreeMap<String, Long> ordered = new TreeMap<>();
        for (Map.Entry<String, Long> entry : counts.entrySet()) {
            String key = entry.getKey();
            if (key != null && (key.startsWith("skipped.") || key.startsWith("refused."))) {
                ordered.put(key, entry.getValue());
            }
        }
        if (ordered.isEmpty()) {
            return "无";
        }
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, Long> entry : ordered.entrySet()) {
            if (!text.isEmpty()) {
                text.append(' ');
            }
            text.append(reasonName(entry.getKey())).append(' ').append(value(ordered, entry.getKey()));
        }
        return text.toString();
    }

    private static String reasonName(String key) {
        return switch (key) {
            case "skipped.budget" -> "限额";
            case "skipped.duplicate" -> "去重";
            case "skipped.member" -> "成员上限";
            case "skipped.absent" -> "没有目标";
            case "skipped.unconfirmed" -> "没有确认消耗";
            case "skipped.unloaded" -> "未加载";
            case "skipped.missing" -> "来源缺失";
            case "skipped.overlap" -> "重叠";
            case "skipped.permission" -> "无权限";
            case "skipped.unreliable" -> "取样不完整";
            case "skipped.bounded" -> "去重已满";
            case "skipped.noshore" -> "没有岸";
            case "skipped.blocked" -> "布设被挡";
            case "skipped.uncoolable" -> "不能熄灭";
            case "refused.server" -> "全服索引已满";
            case "refused.chunk" -> "区块索引已满";
            case "refused.missing" -> "记录缺失";
            default -> key;
        };
    }

    private static long value(Map<String, Long> counts, String key) {
        Long found = counts.get(key);
        return found == null || found < 0L ? 0L : found;
    }

    private void add(String key, long amount) {
        if (key == null || amount <= 0L) {
            return;
        }
        counts.merge(key, amount, Long::sum);
    }
}
