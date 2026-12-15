package com.bslx.XueXiMod.status.wood.resource;

import com.bslx.XueXiMod.training.TrainingResourceProvider;
import com.bslx.XueXiMod.training.TrainingResourceRegistry;
import net.minecraft.network.chat.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 直接调用生产账本和资源注册表。 */
final class TrainingProductionBehavior {
    public static void main(String[] args) throws Exception {
        checkCensus();
        checkRegistry();
        Files.writeString(Path.of("build", "training-production-regression.txt"), "training-production-behavior ok\n");
        System.out.println("training-production-behavior ok");
    }

    private static void checkCensus() {
        WoodLedger ledger = WoodLedger.createEmpty();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        publish(ledger, first, FlowerKind.PEACH, 2, "minecraft:overworld", 120.0D, 80.0D, 40.0D);
        publish(ledger, second, FlowerKind.PEACH, 3, "minecraft:overworld", 100.0D, 80.0D, 40.0D);
        publish(ledger, second, FlowerKind.ROSE, 4, "minecraft:overworld", 100.0D, 80.0D, 60.0D);
        publish(ledger, first, FlowerKind.ROSE, 9, "minecraft:the_nether", 100.0D, 80.0D, 40.0D);
        publish(ledger, first, FlowerKind.BAMBOO, 8, "minecraft:overworld", 115.0D, 80.0D, 55.0D);
        publish(ledger, first, FlowerKind.PLUM, 7, "minecraft:overworld", 121.0D, 80.0D, 40.0D);
        consume(ledger, first, 1);

        PetalCensus census = ledger.census("minecraft:overworld", 100.0D, 80.0D, 40.0D, 20.0D);
        if (!census.accepted() || census.totals().get(FlowerKind.PEACH) != 4
                || census.totals().get(FlowerKind.ROSE) != 4 || census.totals().containsKey(FlowerKind.BAMBOO)
                || census.totals().containsKey(FlowerKind.PLUM)) {
            throw new IllegalStateException("production census failed: " + census.totals());
        }
    }

    private static void publish(WoodLedger ledger, UUID owner, FlowerKind flower, int amount,
                                String dimension, double x, double y, double z) {
        ProductionTicket ticket = ledger.beginTicket(owner, ResourceOrigin.NORMAL_BLOOM, 1);
        WoodLedger.LotDraft draft = new WoodLedger.LotDraft(flower, amount, 0, 20L, 20L, dimension, x, y, z, 0);
        CreateResult result = ledger.publishTicket(ticket, 1, dimension, 0L, List.of(draft));
        if (!result.accepted()) {
            throw new IllegalStateException("publish rejected: " + result.reject());
        }
    }

    private static void consume(WoodLedger ledger, UUID owner, int units) {
        GroundQueryResult result = ledger.query(owner, "minecraft:overworld",
                119.0D, 79.0D, 39.0D, 121.0D, 81.0D, 41.0D, 10);
        GroundFragmentView fragment = result.fragments().get(0);
        java.util.Optional<GroundConsumeReceipt> receipt = ledger.consume(owner,
                List.of(new FragmentTake(fragment.fragmentId(), fragment.revision(), units)), ignored -> true);
        if (receipt.isEmpty()) {
            throw new IllegalStateException("partial consume failed");
        }
    }

    private static void checkRegistry() {
        TrainingResourceProvider extra = (clicker, target, level) -> List.of(Component.literal("extra-resource 7"));
        TrainingResourceRegistry.register(extra);
        List<Component> lines = TrainingResourceRegistry.lines(null, null, null);
        if (!contains(lines, "extra-resource 7") || lines.size() < 2) {
            throw new IllegalStateException("registered provider missing: " + lines.size());
        }
        List<Component> withRecord = new ArrayList<>();
        withRecord.add(Component.literal("latest-record"));
        withRecord.addAll(lines);
        List<Component> withoutRecord = new ArrayList<>();
        withoutRecord.add(Component.literal("none"));
        withoutRecord.addAll(lines);
        if (!contains(withRecord, "latest-record") || !contains(withRecord, "extra-resource 7")
                || !contains(withoutRecord, "none") || !contains(withoutRecord, "extra-resource 7")) {
            throw new IllegalStateException("record combinations dropped resources");
        }
    }

    private static boolean contains(List<Component> lines, String text) {
        for (Component line : lines) {
            if (text.equals(line.getString())) {
                return true;
            }
        }
        return false;
    }
}
