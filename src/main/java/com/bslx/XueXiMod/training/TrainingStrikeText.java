package com.bslx.XueXiMod.training;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 把伤害历史格式成可滚动明细。数字沿用属性色，来源取命中当时的快照。 */
public final class TrainingStrikeText {
    private TrainingStrikeText() {
    }

    public static List<Component> lines(TrainingStrikeLog.Panel panel) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("message.xueximod.training_dummy.detail_range")
                .withStyle(ChatFormatting.GOLD));
        if (panel == null || panel.empty()) {
            lines.add(Component.translatable("message.xueximod.training_dummy.history_empty")
                    .withStyle(ChatFormatting.GRAY));
            return lines;
        }
        for (TrainingStrikeLog.Group group : panel.groups()) {
            lines.add(Component.translatable(groupKey(group.kind())).withStyle(ChatFormatting.YELLOW));
            for (TrainingStrikeLog.Entry entry : group.entries()) {
                for (TrainingStrikeLog.Row row : entry.rows()) {
                    lines.add(strikeLine(row, entry));
                }
                lines.addAll(sourceLines(entry));
            }
            lines.add(Component.translatable("message.xueximod.training_dummy.subtotal",
                    TrainingDummyEntity.formatAmount(group.subtotal())).withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("message.xueximod.training_dummy.total",
                TrainingDummyEntity.formatAmount(panel.grandTotal())).withStyle(ChatFormatting.WHITE));
        return lines;
    }

    private static Component strikeLine(TrainingStrikeLog.Row row, TrainingStrikeLog.Entry entry) {
        MutableComponent line = vanillaOrLiteral(row.name());
        line.append(Component.literal(" ").withStyle(ChatFormatting.DARK_GRAY));
        boolean firstElement = true;
        for (String elementKey : row.elements()) {
            if (!firstElement) {
                line.append(Component.literal(" ").withStyle(ChatFormatting.DARK_GRAY));
            }
            firstElement = false;
            MutableComponent amount = Component.literal(TrainingDummyEntity.formatAmount(row.amount(elementKey))
                    + TrainingElements.mark(elementKey));
            amount.setStyle(Style.EMPTY.withColor(TextColor.fromRgb(TrainingElements.color(elementKey))));
            line.append(amount);
        }
        line.append(Component.translatable("message.xueximod.training_dummy.hit_amounts",
                TrainingDummyEntity.formatAmount(entry.strikeTotal()),
                TrainingDummyEntity.formatAmount(entry.runningTotal())).withStyle(ChatFormatting.GRAY));
        return line;
    }

    private static List<Component> sourceLines(TrainingStrikeLog.Entry entry) {
        List<Component> lines = new ArrayList<>();
        TrainingStrikeLog.Origin origin = entry.origin();
        if (origin != null && (!origin.carrierName().isBlank() || !origin.skillName().isBlank())) {
            String carrierName = origin.carrierName().isBlank()
                    ? Component.translatable("message.xueximod.training_dummy.unknown_source").getString()
                    : origin.carrierName();
            String skillName = origin.skillName().isBlank()
                    ? Component.translatable("message.xueximod.training_dummy.unknown_source").getString()
                    : origin.skillName();
            String slotText = origin.slot() < 0 ? "-" : Integer.toString(origin.slot() + 1);
            lines.add(Component.translatable("message.xueximod.training_dummy.hit_source",
                    carrierName, skillName, slotText).withStyle(ChatFormatting.DARK_AQUA));
        }
        TrainingStrikeLog.Weapon weapon = entry.weapon();
        if (weapon != null && !weapon.labelKey().isBlank()) {
            lines.add(Component.translatable(weapon.labelKey(), weapon.labelArgument())
                    .withStyle(ChatFormatting.DARK_AQUA));
        }
        return lines;
    }

    private static MutableComponent vanillaOrLiteral(String name) {
        String normalized = name == null ? "" : name.toLowerCase(Locale.ROOT);
        String key = switch (normalized) {
            case "player", "mob", "arrow", "trident", "onfire", "infire", "inwall", "fall", "drown", "lava",
                    "magic", "generic", "sting", "cactus", "hotfloor", "cramming", "flyintowall", "wither",
                    "freeze" -> "message.xueximod.training_dummy.vanilla." + normalized;
            default -> "";
        };
        if (key.isEmpty()) {
            return Component.literal(name == null ? "" : name).withStyle(ChatFormatting.GRAY);
        }
        return Component.translatable(key).withStyle(ChatFormatting.GRAY);
    }

    private static String groupKey(String kind) {
        return switch (kind) {
            case "environment" -> "message.xueximod.training_dummy.environment";
            case "other" -> "message.xueximod.training_dummy.other";
            default -> "message.xueximod.training_dummy.self";
        };
    }
}
