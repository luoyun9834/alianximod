package com.bslx.XueXiMod.shu.balance;

import com.bslx.XueXiMod.shu.ModTechniques;
import com.bslx.XueXiMod.shu.technique.release.IndependentCooldown;
import com.bslx.XueXiMod.shu.technique.release.ReleaseTag;
import com.bslx.XueXiMod.shu.technique.release.batch.ListedRelease;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** 核对幽冥旧基线读数和独立冷却默认值。不注册原版，不写配置。 */
public final class GloomBalanceCompatibilityCheck {
    private static int assertions;
    private static int failures;

    private GloomBalanceCompatibilityCheck() {
    }

    public static void main(String[] arguments) throws Exception {
        codeDefault();
        capability();
        synthetic();
        int memoryChecks = assertions;
        if (arguments != null) {
            for (String filePath : arguments) {
                checkStored(Path.of(filePath));
            }
        }
        int fileChecks = assertions - memoryChecks;
        System.out.println("assertions " + assertions + " failures " + failures);
        System.out.println("memory checks " + memoryChecks + " file checks " + fileChecks);
        System.out.println("usage: no arguments run memory samples only; pass balance json paths to compare those files without writing them");
        if (failures != 0) {
            System.exit(1);
        }
    }

    private static void codeDefault() {
        check(ModTechniques.FIRE_NETHER_GLOOM.getBaseCooldown() == 400, "code base cooldown is 400");
        check(ModTechniques.EARTH_BREAK_GROUND.getBaseCooldown() == 5, "earth base cooldown stays 5");
        check(ModTechniques.FIRE_FLAME_TRAIL.getBaseCooldown() == 5, "flame trail cooldown stays 5");
    }

    private static void capability() {
        check(IndependentCooldown.CARRIER_GAP_TICKS == 10, "carrier gap constant is 10");
        check(IndependentCooldown.MINIMUM_GAP_TICKS == 4, "minimum gap constant is 4");
        check(IndependentCooldown.LIFETIME_BUFFER_TICKS == 20, "lifetime buffer constant is 20");
        IndependentCooldown gloom = ListedRelease.gloomDomain(null).independentCooldown();
        check(gloom == IndependentCooldown.gloom(), "gloom release returns the gloom capability");
        check(gloom.carrierGapTicks() == 10, "unsealed carrier gap is 10");
        check(gloom.minimumGapTicks() == 4, "unsealed minimum gap is 4");
        check(gloom.lifetimeBufferTicks() == 20, "unsealed lifetime buffer is 20");
        check(ListedRelease.spark().independentCooldown() == null, "spark has no independent cooldown");
        check(ListedRelease.enchant("fire_seed_sow", ReleaseTag.TRIGGER).independentCooldown() == null,
                "other enchant has no independent cooldown");
    }

    private static void synthetic() {
        BalanceDocuments.Parsed legacy = BalanceDocuments.parse(document(legacyGloom()));
        Map<String, Double> gloom = legacy.techniqueOverrides.get("fire_nether_gloom");
        check(same(gloom.get("cooldownTicks"), 5.0d), "synthetic legacy starts at 5");
        check(BalanceDocuments.reinterpretGloomLegacyBaseline(legacy), "exact legacy segment is reinterpreted");
        check(same(gloom.get("cooldownTicks"), 400.0d), "legacy cooldown reads 400");
        check(same(gloom.get("periodTicks"), 5.0d), "legacy period stays 5");
        check(same(gloom.get("manaCost"), 2.0d), "legacy mana stays 2");
        check(same(gloom.get("seedCount"), 5.0d), "legacy seeds stay 5");
        check(gloom.size() == 9, "legacy key count stays 9");
        check(same(legacy.techniqueOverrides.get("earth_break_ground").get("cooldownTicks"), 5.0d),
                "other technique cooldown 5 stays");
        check(!BalanceDocuments.reinterpretGloomLegacyBaseline(legacy), "second pass leaves 400 unchanged");

        BalanceDocuments.Parsed trimmed = BalanceDocuments.parse(document("""
                {"cooldownTicks": 5}
                """));
        check(!BalanceDocuments.reinterpretGloomLegacyBaseline(trimmed), "trimmed custom 5 is not legacy");
        check(same(trimmed.techniqueOverrides.get("fire_nether_gloom").get("cooldownTicks"), 5.0d),
                "trimmed 5 stays");

        BalanceDocuments.Parsed chosen = BalanceDocuments.parse(document(legacyGloom().replace(
                "\"cooldownTicks\": 5", "\"cooldownTicks\": 6")));
        check(!BalanceDocuments.reinterpretGloomLegacyBaseline(chosen), "non-five cooldown is not legacy");
        check(same(chosen.techniqueOverrides.get("fire_nether_gloom").get("cooldownTicks"), 6.0d),
                "written 6 stays 6");

        BalanceDocuments.Parsed wider = BalanceDocuments.parse(document(legacyGloom().replace(
                "\"boxWidth\": 7.0", "\"boxWidth\": 8.0")));
        check(!BalanceDocuments.reinterpretGloomLegacyBaseline(wider), "changed width keeps custom cooldown");
        check(same(wider.techniqueOverrides.get("fire_nether_gloom").get("cooldownTicks"), 5.0d),
                "width edit keeps cooldown 5");
        check(same(wider.techniqueOverrides.get("fire_nether_gloom").get("periodTicks"), 5.0d),
                "width edit keeps period 5");

        BalanceDocuments.Parsed extra = BalanceDocuments.parse(document(legacyGloom().replace(
                "\"periodTicks\": 5", "\"periodTicks\": 5,\n  \"noteKey\": 1")));
        check(!BalanceDocuments.reinterpretGloomLegacyBaseline(extra), "extra key is not the exact baseline");
        check(same(extra.techniqueOverrides.get("fire_nether_gloom").get("cooldownTicks"), 5.0d),
                "extra key keeps cooldown 5");
        check(same(extra.techniqueOverrides.get("fire_nether_gloom").get("noteKey"), 1.0d),
                "unknown key is retained in memory");

        BalanceDocuments.Parsed reordered = BalanceDocuments.parse(document("""
                {
                  "periodTicks": 5,
                  "seedCount": 5,
                  "contactManaCost": 1,
                  "lifetimeTicks": 200,
                  "boxHeight": 8.0,
                  "boxDepth": 7.0,
                  "boxWidth": 7.0,
                  "manaCost": 2,
                  "cooldownTicks": 5
                }
                """));
        check(BalanceDocuments.reinterpretGloomLegacyBaseline(reordered), "key order does not block the baseline");
        check(same(reordered.techniqueOverrides.get("fire_nether_gloom").get("cooldownTicks"), 400.0d),
                "reordered baseline reads 400");
    }

    private static void checkStored(Path path) throws Exception {
        String label = fileLabel(path);
        if (!Files.isRegularFile(path)) {
            check(false, label + " is readable");
            return;
        }
        String before = Files.readString(path, StandardCharsets.UTF_8);
        BalanceDocuments.Parsed parsed = BalanceDocuments.parse(before);
        Map<String, Double> gloom = parsed.techniqueOverrides.get("fire_nether_gloom");
        check(gloom != null && gloom.size() == 9, label + " has 9 gloom keys");
        check(same(gloom.get("cooldownTicks"), 5.0d), label + " disk cooldown is 5");
        check(same(gloom.get("periodTicks"), 5.0d), label + " disk period is 5");
        check(BalanceDocuments.reinterpretGloomLegacyBaseline(parsed), label + " baseline is reinterpreted");
        check(same(gloom.get("cooldownTicks"), 400.0d), label + " reads 400");
        check(same(gloom.get("periodTicks"), 5.0d), label + " period stays 5");
        check(same(gloom.get("manaCost"), 2.0d), label + " mana stays 2");
        Map<String, Double> earth = parsed.techniqueOverrides.get("earth_break_ground");
        check(earth != null && same(earth.get("cooldownTicks"), 5.0d),
                label + " earth cooldown stays 5");
        String after = Files.readString(path, StandardCharsets.UTF_8);
        check(before.equals(after), label + " file bytes unchanged");
    }

    private static String document(String gloomObject) {
        return """
                {
                  "schemaVersion": 1,
                  "global": {"cooldownMultiplier": 1.0},
                  "techniques": {
                    "fire_nether_gloom": %s,
                    "earth_break_ground": {"cooldownTicks": 5, "manaCost": 2}
                  }
                }
                """.formatted(gloomObject);
    }

    private static String legacyGloom() {
        return """
                {
                  "cooldownTicks": 5,
                  "manaCost": 2,
                  "boxWidth": 7.0,
                  "boxDepth": 7.0,
                  "boxHeight": 8.0,
                  "lifetimeTicks": 200,
                  "contactManaCost": 1,
                  "seedCount": 5,
                  "periodTicks": 5
                }
                """;
    }

    private static String fileLabel(Path path) {
        Path fileName = path.getFileName();
        Path parent = path.getParent();
        Path parentName = parent == null ? null : parent.getFileName();
        if (fileName == null) {
            return path.toString();
        }
        if (parentName == null) {
            return fileName.toString();
        }
        return parentName + "/" + fileName;
    }

    private static boolean same(Double actual, double expected) {
        return actual != null && Double.compare(actual, expected) == 0;
    }

    private static void check(boolean passed, String label) {
        assertions++;
        if (!passed) {
            failures++;
            System.out.println("FAIL " + label);
        }
    }
}
