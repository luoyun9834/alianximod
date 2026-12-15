package com.bslx.XueXiMod.training;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 右键明细使用的有界伤害历史。
 * 一次成功伤害一条；同条内同名术式合并、异名分行。
 */
public final class TrainingStrikeLog {
    public static final int KEEP_TICKS = 1200;
    public static final int MAXIMUM_STRIKES = 128;
    public static final UUID ENVIRONMENT = new UUID(0L, 0L);

    private final List<Strike> strikes = new ArrayList<>();

    public void addTechnique(long tick, List<Share> shares) {
        if (shares == null || shares.isEmpty()) {
            return;
        }
        Map<String, Row> rows = new LinkedHashMap<>();
        UUID owner = null;
        Origin origin = Origin.NONE;
        for (Share share : shares) {
            if (share == null || !positive(share.amount())) {
                continue;
            }
            if (owner == null) {
                owner = share.owner() == null ? ENVIRONMENT : share.owner();
            }
            if (origin == Origin.NONE && share.origin() != null && share.origin() != Origin.NONE) {
                origin = share.origin();
            }
            String techniqueName = blank(share.techniqueName()) ? "technique" : share.techniqueName();
            Row row = rows.computeIfAbsent(techniqueName, Row::new);
            row.add(TrainingElements.element(share.elementKey()), share.amount());
        }
        if (owner == null || rows.isEmpty()) {
            return;
        }
        this.strikes.add(new Strike(tick, owner, List.copyOf(rows.values()), origin, Weapon.NONE));
        this.trim(tick);
    }

    public void addVanilla(UUID owner, long tick, String messageId, float amount, Weapon weapon) {
        if (!positive(amount)) {
            return;
        }
        String messageKey = blank(messageId) ? "generic" : messageId;
        Row row = new Row(messageKey);
        row.add(TrainingElements.vanillaElement(messageKey), amount);
        UUID stored = owner == null ? ENVIRONMENT : owner;
        Weapon storedWeapon = weapon == null ? Weapon.NONE : weapon;
        this.strikes.add(new Strike(tick, stored, List.of(row), Origin.NONE, storedWeapon));
        this.trim(tick);
    }

    public void prune(long now) {
        this.strikes.removeIf(strike -> expired(now, strike.tick));
    }

    public Panel panel(UUID viewer, long now) {
        this.prune(now);
        List<Strike> visible = new ArrayList<>();
        for (Strike strike : this.strikes) {
            if (!expired(now, strike.tick)) {
                visible.add(strike);
            }
        }
        List<Group> groups = new ArrayList<>();
        groups.add(group("self", viewer == null ? null : viewer, visible, now));
        groups.add(group("environment", ENVIRONMENT, visible, now));
        groups.add(group("other", viewer, visible, now));
        groups.removeIf(group -> group.entries().isEmpty());
        double grandTotal = 0.0D;
        for (Group group : groups) {
            grandTotal += group.subtotal();
        }
        return new Panel(List.copyOf(groups), grandTotal, groups.isEmpty());
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        ListTag saved = new ListTag();
        int kept = Math.min(this.strikes.size(), MAXIMUM_STRIKES);
        int begin = this.strikes.size() - kept;
        for (int index = Math.max(0, begin); index < this.strikes.size(); index++) {
            saved.add(this.strikes.get(index).save());
        }
        tag.put("Strikes", saved);
        return tag;
    }

    public void read(CompoundTag tag) {
        this.strikes.clear();
        if (tag == null || !tag.contains("Strikes", Tag.TAG_LIST)) {
            return;
        }
        ListTag saved = tag.getList("Strikes", Tag.TAG_COMPOUND);
        int begin = Math.max(0, saved.size() - MAXIMUM_STRIKES);
        for (int index = begin; index < saved.size(); index++) {
            Strike strike = Strike.read(saved.getCompound(index));
            if (strike != null) {
                this.strikes.add(strike);
            }
        }
    }

    private void trim(long now) {
        this.prune(now);
        while (this.strikes.size() > MAXIMUM_STRIKES) {
            this.strikes.remove(0);
        }
    }

    private static Group group(String kind, UUID selected, List<Strike> visible, long now) {
        List<Entry> entries = new ArrayList<>();
        double running = 0.0D;
        for (Strike strike : visible) {
            boolean selectedGroup = switch (kind) {
                case "self" -> selected != null && selected.equals(strike.owner);
                case "environment" -> ENVIRONMENT.equals(strike.owner);
                default -> !ENVIRONMENT.equals(strike.owner)
                        && (selected == null || !selected.equals(strike.owner));
            };
            if (!selectedGroup) {
                continue;
            }
            double strikeTotal = strike.total();
            running += strikeTotal;
            entries.add(new Entry(strike.tick, now - strike.tick, strike.rows, strikeTotal, running,
                    strike.origin, strike.weapon));
        }
        return new Group(kind, List.copyOf(entries), running);
    }

    private static boolean expired(long now, long tick) {
        return now >= tick && now - tick > KEEP_TICKS;
    }

    private static boolean positive(float amount) {
        return Float.isFinite(amount) && amount > 0.0F;
    }

    private static boolean blank(String text) {
        return text == null || text.isBlank();
    }

    public record Share(UUID owner, String techniqueName, String elementKey, float amount, Origin origin) {
    }

    public record Origin(String carrierKey, String carrierName, String skillName, int slot) {
        public static final Origin NONE = new Origin("", "", "", -1);

        public Origin {
            carrierKey = carrierKey == null ? "" : carrierKey;
            carrierName = carrierName == null ? "" : carrierName;
            skillName = skillName == null ? "" : skillName;
            slot = slot < 0 ? -1 : slot;
        }
    }

    public record Weapon(String itemKey, String itemName, String projectileKey, String projectileName) {
        public static final Weapon NONE = new Weapon("", "", "", "");

        public Weapon {
            itemKey = itemKey == null ? "" : itemKey;
            itemName = itemName == null ? "" : itemName;
            projectileKey = projectileKey == null ? "" : projectileKey;
            projectileName = projectileName == null ? "" : projectileName;
        }

        public Weapon(String itemKey, String itemName) {
            this(itemKey, itemName, "", "");
        }

        public boolean knownWeapon() {
            return !itemName.isBlank();
        }

        public boolean identifiesProjectile() {
            return !projectileName.isBlank() || !projectileKey.isBlank();
        }

        public String labelKey() {
            if (knownWeapon()) {
                return "message.xueximod.training_dummy.hit_weapon";
            }
            if (identifiesProjectile()) {
                return "message.xueximod.training_dummy.hit_weapon_unknown";
            }
            return "";
        }

        public String labelArgument() {
            if (knownWeapon()) {
                return itemName;
            }
            return projectileName.isBlank() ? projectileKey : projectileName;
        }
    }

    public record Panel(List<Group> groups, double grandTotal, boolean empty) {
    }

    public record Group(String kind, List<Entry> entries, double subtotal) {
    }

    public record Entry(long tick, long ageTicks, List<Row> rows, double strikeTotal, double runningTotal,
                        Origin origin, Weapon weapon) {
    }

    public static final class Row {
        private final String name;
        private final Map<String, Double> amounts = new LinkedHashMap<>();

        private Row(String name) {
            this.name = name;
        }

        private void add(String elementKey, double amount) {
            this.amounts.merge(elementKey, amount, Double::sum);
        }

        public String name() {
            return this.name;
        }

        public List<String> elements() {
            return List.copyOf(this.amounts.keySet());
        }

        public double amount(String elementKey) {
            return this.amounts.getOrDefault(elementKey, 0.0D);
        }

        public double total() {
            double sum = 0.0D;
            for (double amount : this.amounts.values()) {
                sum += amount;
            }
            return sum;
        }

        private CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Name", this.name);
            ListTag amounts = new ListTag();
            for (Map.Entry<String, Double> entry : this.amounts.entrySet()) {
                CompoundTag amount = new CompoundTag();
                amount.putString("Element", entry.getKey());
                amount.putDouble("Amount", entry.getValue());
                amounts.add(amount);
            }
            tag.put("Amounts", amounts);
            return tag;
        }

        private static Row read(CompoundTag tag) {
            String name = tag.getString("Name");
            if (name.isBlank()) {
                return null;
            }
            Row row = new Row(name);
            ListTag amounts = tag.getList("Amounts", Tag.TAG_COMPOUND);
            for (int index = 0; index < amounts.size(); index++) {
                CompoundTag amount = amounts.getCompound(index);
                double value = amount.getDouble("Amount");
                if (Double.isFinite(value) && value > 0.0D) {
                    row.add(TrainingElements.element(amount.getString("Element")), value);
                }
            }
            return row.amounts.isEmpty() ? null : row;
        }
    }

    private static final class Strike {
        private final long tick;
        private final UUID owner;
        private final List<Row> rows;
        private final Origin origin;
        private final Weapon weapon;

        private Strike(long tick, UUID owner, List<Row> rows, Origin origin, Weapon weapon) {
            this.tick = tick;
            this.owner = owner;
            this.rows = rows;
            this.origin = origin == null ? Origin.NONE : origin;
            this.weapon = weapon == null ? Weapon.NONE : weapon;
        }

        private double total() {
            double sum = 0.0D;
            for (Row row : this.rows) {
                sum += row.total();
            }
            return sum;
        }

        private CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putLong("Tick", this.tick);
            tag.putUUID("Owner", this.owner);
            tag.putString("CarrierKey", this.origin.carrierKey());
            tag.putString("CarrierName", this.origin.carrierName());
            tag.putString("SkillName", this.origin.skillName());
            tag.putInt("Slot", this.origin.slot());
            tag.putString("WeaponKey", this.weapon.itemKey());
            tag.putString("WeaponName", this.weapon.itemName());
            tag.putString("ProjectileKey", this.weapon.projectileKey());
            tag.putString("ProjectileName", this.weapon.projectileName());
            ListTag rows = new ListTag();
            for (Row row : this.rows) {
                rows.add(row.save());
            }
            tag.put("Rows", rows);
            return tag;
        }

        private static Strike read(CompoundTag tag) {
            if (!tag.hasUUID("Owner")) {
                return null;
            }
            ListTag savedRows = tag.getList("Rows", Tag.TAG_COMPOUND);
            List<Row> rows = new ArrayList<>();
            for (int index = 0; index < savedRows.size(); index++) {
                Row row = Row.read(savedRows.getCompound(index));
                if (row != null) {
                    rows.add(row);
                }
            }
            if (rows.isEmpty()) {
                return null;
            }
            Origin origin = new Origin(tag.getString("CarrierKey"), tag.getString("CarrierName"),
                    tag.getString("SkillName"), tag.getInt("Slot"));
            Weapon weapon = new Weapon(tag.getString("WeaponKey"), tag.getString("WeaponName"),
                    tag.getString("ProjectileKey"), tag.getString("ProjectileName"));
            return new Strike(tag.getLong("Tick"), tag.getUUID("Owner"), List.copyOf(rows), origin, weapon);
        }
    }
}
