package com.bslx.XueXiMod.training;

import java.util.Locale;

/** 术式与原版伤害共用的属性色和短标记。 */
public final class TrainingElements {
    private TrainingElements() {
    }

    public static String element(String requested) {
        String normalized = requested == null ? "" : requested.toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "fire", "water", "wood", "earth", "metal", "physical" -> normalized;
            default -> "neutral";
        };
    }

    public static int color(String elementKey) {
        return switch (element(elementKey)) {
            case "fire" -> 0xFF4A3A;
            case "water" -> 0x3E8CFF;
            case "wood" -> 0x4CAF50;
            case "earth" -> 0xA15A2A;
            case "metal" -> 0xFFD24A;
            case "physical" -> 0xF4F4F4;
            default -> 0xC8C8C8;
        };
    }

    public static String mark(String elementKey) {
        return switch (element(elementKey)) {
            case "fire" -> "\u706b";
            case "water" -> "\u6c34";
            case "wood" -> "\u6728";
            case "earth" -> "\u571f";
            case "metal" -> "\u91d1";
            case "physical" -> "\u7269";
            default -> "\u65e0";
        };
    }

    /** 原版伤害消息只映射已知类型，未知保持中性。 */
    public static String vanillaElement(String messageId) {
        String normalized = messageId == null ? "" : messageId.toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "player", "mob", "sting", "arrow", "trident", "thorns", "fallingblock", "anvil",
                    "fallingstalactite", "cactus", "sweetberrybush" -> "physical";
            case "inwall", "cramming", "drown", "flyintowall", "dryout" -> "earth";
            case "infire", "onfire", "lava", "hotfloor", "fireball", "unattributed_fireball",
                    "fireworks" -> "fire";
            case "freeze" -> "water";
            default -> "neutral";
        };
    }
}
