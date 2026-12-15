package com.bslx.XueXiMod.training;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.registries.ForgeRegistries;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

/**
 * 一次假人 hurt 的直接术式份额。只在 Forge 最终伤害返回且同帧写生命成功后记账。
 * 普通生物没有活动帧，这条路径不改变它们的伤害。
 */
public final class TrainingDamage {
    private static final ThreadLocal<List<Claim>> CLAIMS = new ThreadLocal<>();
    private static final ThreadLocal<Frame> ACTIVE = new ThreadLocal<>();
    private static final ThreadLocal<ArrayDeque<Receive>> RECEIVES = new ThreadLocal<>();
    private static final ConcurrentHashMap<UUID, Long> CAST_ORDERS = new ConcurrentHashMap<>();
    private static final AtomicLong NEXT_CAST_ORDER = new AtomicLong(1L);
    private static final int MAXIMUM_CAST_ORDERS = 4096;
    private static final ConcurrentHashMap<UUID, Long> CAST_TOUCHED = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, CastOrigin> CAST_ORIGINS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, Long> ROUND_ORDERS = new ConcurrentHashMap<>();
    private static final long CAST_ORDER_TTL_MILLIS = 30L * 60L * 1000L;

    private TrainingDamage() {
    }

    /** 施术者、释放身份、规范术式、实际属性和进入 hurt 前的直接金额。 */
    public record Part(UUID casterId, UUID castId, String techniqueId, String element, float weight) {
    }

    /** 一次开施冻结的载体和技能。槽位从 0 计，没有载体时名称为空。 */
    public record CastOrigin(UUID castId, String carrierKey, String carrierName, String skillName, int slot) {
    }

    /**
     * 当前释放身份。没有作用域时取一个新值，调用方自己保存。
     * 新链应先进入 {@link #cast(UUID)}，让这里返回根身份。
     */
    public static UUID castId() {
        Claim claim = currentClaim();
        if (claim == null) {
            return UUID.randomUUID();
        }
        return claim.castId;
    }

    /** 当前作用域里的开施根。没有作用域时不新造身份。 */
    public static UUID currentCastId() {
        Claim claim = currentClaim();
        return claim == null ? null : claim.castId;
    }

    /** 开施当时的载体、技能和槽位。延迟命中只读这份快照。 */
    public static void rememberOrigin(UUID castId, ItemStack carrier, String skillName, int slot) {
        if (castId == null) {
            return;
        }
        String carrierKey = "";
        String carrierName = "";
        if (carrier != null && !carrier.isEmpty()) {
            net.minecraft.resources.ResourceLocation itemKey = ForgeRegistries.ITEMS.getKey(carrier.getItem());
            carrierKey = itemKey == null ? "" : itemKey.toString();
            String hoverName = carrier.getHoverName().getString();
            carrierName = hoverName == null ? "" : hoverName;
        }
        CAST_ORIGINS.put(castId, new CastOrigin(castId, clipText(carrierKey), clipText(carrierName),
                clipText(skillName), Math.max(0, slot)));
        CAST_TOUCHED.put(castId, System.currentTimeMillis());
    }

    public static CastOrigin origin(UUID castId) {
        if (castId == null) {
            return null;
        }
        CastOrigin stored = CAST_ORIGINS.get(castId);
        if (stored != null) {
            CAST_TOUCHED.put(castId, System.currentTimeMillis());
        }
        return stored;
    }

    /**
     * 已登记根的开施先后序。只读取，不补登记，也不把晚到的旧根改成新根。
     * 没有登记时返回 0；正数越小越早。
     */
    public static long castOrder(UUID castId) {
        if (castId == null) {
            return 0L;
        }
        Long known = CAST_ORDERS.get(castId);
        if (known != null) {
            CAST_TOUCHED.put(castId, System.currentTimeMillis());
            return known;
        }
        return 0L;
    }

    /**
     * 真正开施时登记一次先后序，并压入这次释放。
     * 空身份被忽略。已有根保持原序号；延时再次进入也不重排。
     */
    public static Scope cast(UUID castId) {
        if (castId == null) {
            return Scope.NONE;
        }
        List<Claim> claims = claims();
        Claim claim = new Claim(castId);
        claims.add(claim);
        return new Scope(claim);
    }

    /** 持续接触或场地轮次的稳定身份。同一宿主、根和序号总得到同一值。 */
    public static UUID round(UUID rootCastId, UUID hostId, long roundIndex) {
        if (rootCastId == null || hostId == null) {
            return UUID.randomUUID();
        }
        String text = rootCastId + "/" + hostId + "/" + roundIndex;
        UUID roundId = UUID.nameUUIDFromBytes(text.getBytes(StandardCharsets.UTF_8));
        noteRound(roundId, roundIndex);
        inheritRound(rootCastId, roundId);
        return roundId;
    }

    /**
     * 同一开施序下的周期次序。普通释放和没有登记的身份返回 0。
     * 只读取已有轮次，不补登记，也不把过期轮次改成新施放。
     */
    public static long roundOrder(UUID reportId) {
        if (reportId == null) {
            return 0L;
        }
        Long known = ROUND_ORDERS.get(reportId);
        if (known == null) {
            return 0L;
        }
        CAST_TOUCHED.put(reportId, System.currentTimeMillis());
        return Math.max(0L, known);
    }

    /**
     * 真正开施时登记一次先后序。同一根重复登记保持原序号，不因晚到的调用变新。
     * 返回 0 表示没有身份；正数越小越早。
     */
    public static long beginCast(UUID castId) {
        if (castId == null) {
            return 0L;
        }
        long now = System.currentTimeMillis();
        Long assigned = CAST_ORDERS.computeIfAbsent(castId, ignored -> NEXT_CAST_ORDER.getAndIncrement());
        CAST_TOUCHED.put(castId, now);
        trimOrders(now);
        return assigned == null ? 0L : assigned;
    }

    /** 周期轮次沿用根的既有序号。根没有登记时不给轮次另开新序号。 */
    public static long inheritRound(UUID rootCastId, UUID roundCastId) {
        if (rootCastId == null || roundCastId == null || rootCastId.equals(roundCastId)) {
            return castOrder(roundCastId);
        }
        Long rootOrder = CAST_ORDERS.get(rootCastId);
        if (rootOrder == null) {
            return 0L;
        }
        long now = System.currentTimeMillis();
        CAST_TOUCHED.put(rootCastId, now);
        CAST_ORDERS.putIfAbsent(roundCastId, rootOrder);
        CAST_TOUCHED.put(roundCastId, now);
        trimOrders(now);
        return CAST_ORDERS.getOrDefault(roundCastId, rootOrder);
    }

    private static void noteRound(UUID reportId, long roundIndex) {
        if (reportId == null || roundIndex <= 0L) {
            return;
        }
        long now = System.currentTimeMillis();
        ROUND_ORDERS.putIfAbsent(reportId, roundIndex);
        CAST_TOUCHED.put(reportId, now);
        trimOrders(now);
    }

    /** 同一结算里的多份来源按开施先后序排列。没有序号的旧份留在后面并保持原相对位置。 */
    public static List<Part> ordered(List<Part> parts) {
        if (parts == null || parts.size() < 2) {
            return parts == null ? List.of() : parts;
        }
        List<Part> ordered = new ArrayList<>(parts);
        ordered.sort(Comparator
                .comparingLong((Part part) -> {
                    long sequence = castOrder(part == null ? null : part.castId());
                    return sequence <= 0L ? Long.MAX_VALUE : sequence;
                })
                .thenComparingInt(parts::indexOf));
        return ordered;
    }

    /** 当前释放只有一个直接份额。权重是加成前的直接金额。 */
    public static boolean hurt(LivingEntity target, DamageSource source, float amount, Part part) {
        return hurt(target, source, amount, part == null ? List.of() : List.of(part));
    }

    /** 当前线程上这一下的直接份额。没有归属时金额为 0。 */
    public static DirectShare currentDirectShare(UUID casterId, float sentAmount) {
        return com.bslx.XueXiMod.shu.technique.release.TechniqueHits.directShare(casterId, sentAmount);
    }

    /**
     * 创建或施放处读取的本体份。有归属时按当前缩放比例截到实际金额，缺上下文时保持原纯直伤。
     * 合法的 0 原样返回，不回填总额。
     */
    public static float directAmount(float actualAmount) {
        if (!Float.isFinite(actualAmount) || actualAmount < 0.0F) {
            return 0.0F;
        }
        com.bslx.XueXiMod.shu.technique.release.TechniqueHits.HitAttribution attribution =
                com.bslx.XueXiMod.shu.technique.release.TechniqueHits.attribution();
        if (attribution == null || !Float.isFinite(attribution.directAmount()) || attribution.directAmount() < 0.0F) {
            return actualAmount;
        }
        return Math.min(attribution.directAmount(), actualAmount);
    }

    /** 供共享账本保存的直接金额、术式和实际属性。 */
    public record DirectShare(float amount, String techniqueId, String element) {
        public static final DirectShare NONE = new DirectShare(0.0F, "", "physical");
    }

    /**
     * 一次 hurt 里的直接份额。分母是完整 amount，拒击、嵌套和免疫零都不记。
     * 没有份额时原样调用，不打开训练帧。
     */
    public static boolean hurt(LivingEntity target, DamageSource source, float amount, List<Part> parts) {
        if (target == null || source == null) {
            return false;
        }
        List<Part> directParts = usableParts(parts);
        if (directParts.isEmpty()) {
            return target.hurt(source, amount);
        }
        Frame frame = new Frame(target, source, amount, directParts);
        Frame previous = ACTIVE.get();
        ACTIVE.set(frame);
        try {
            return target.hurt(source, amount);
        } finally {
            if (previous == null) {
                ACTIVE.remove();
            } else {
                ACTIVE.set(previous);
            }
        }
    }

    /** 当前释放的单份便利入口。没有作用域、施术者或术式时退回普通 hurt。 */
    public static boolean hurt(LivingEntity target, DamageSource source, float amount,
                               UUID casterId, String techniqueId, String element) {
        Claim claim = currentClaim();
        if (claim == null || casterId == null || techniqueId == null || techniqueId.isBlank()) {
            return target != null && target.hurt(source, amount);
        }
        return hurt(target, source, amount,
                new Part(casterId, claim.castId, techniqueId, element, amount));
    }

    /** 领域供给或潮印等直接份额。权重是合并前各自的实际入参金额。 */
    public static boolean hurtSplit(LivingEntity target, DamageSource source, float amount,
                                    UUID casterId, String techniqueId, String element,
                                    float directWeight, float extraWeight) {
        Claim claim = currentClaim();
        if (claim == null || casterId == null || techniqueId == null || techniqueId.isBlank()
                || !Float.isFinite(directWeight) || directWeight <= 0.0F) {
            return target != null && target.hurt(source, amount);
        }
        return hurt(target, source, amount,
                new Part(casterId, claim.castId, techniqueId, element, directWeight));
    }

    /**
     * 假人 hurt 的唯一入口。服务端同一目标、来源和调用帧只领一次，随后仍能提交。
     * 嵌套调用压栈并在返回时弹出；没有原调用时不打开帧。
     */
    public static boolean receive(TrainingDummyEntity dummy, DamageSource source, float amount,
                                  BooleanSupplier original) {
        if (dummy == null || original == null) {
            return false;
        }
        if (dummy.level().isClientSide() || source == null) {
            return original.getAsBoolean();
        }
        ArrayDeque<Receive> receives = receives();
        Receive current = receives.peekLast();
        if (current != null && current.dummy == dummy && current.source == source) {
            return original.getAsBoolean();
        }
        float healthBefore = dummy.getHealth();
        Receive receive = new Receive(dummy, source, healthBefore);
        receives.addLast(receive);
        try {
            boolean accepted = original.getAsBoolean();
            account(dummy, receive, accepted);
            if (receive.healthWritten) {
                dummy.setHealth(healthBefore);
            }
            return accepted;
        } finally {
            Receive removed = receives.pollLast();
            if (removed != receive && removed != null) {
                receives.addLast(removed);
            }
            if (receives.isEmpty()) {
                RECEIVES.remove();
            }
        }
    }

    /** Forge {@code onLivingDamage} 的真实返回值。只记录当前已领取帧。 */
    public static float noteFinal(LivingEntity living, DamageSource source, float finalAmount) {
        Receive receive = matchedReceive(living, source);
        if (receive == null) {
            return finalAmount;
        }
        receive.finalAmount = finalAmount;
        return finalAmount;
    }

    /** 对应同帧的 setHealth 已经返回，才允许这次最终值入账。 */
    public static void noteHealthWritten(LivingEntity living, DamageSource source) {
        Receive receive = matchedReceive(living, source);
        if (receive == null || receive.healthWritten) {
            return;
        }
        receive.healthWritten = true;
    }

    /**
     * 原版死亡检查前，活动假人帧的生命至少留 1。普通生物和没有帧时保持原下限。
     */
    public static float healthFloor(LivingEntity living, float requestedHealth) {
        ArrayDeque<Receive> receives = RECEIVES.get();
        Receive receive = receives == null ? null : receives.peekLast();
        if (receive == null || receive.dummy != living) {
            return 0.0F;
        }
        return 1.0F;
    }

    /** 显式属性优先。auto 只在伤害类型与注册属性一致时使用注册属性。 */
    public static String element(String requested, String techniqueId, boolean damageAgrees) {
        String normalized = normalize(requested);
        if (!"auto".equals(normalized)) {
            return normalized;
        }
        if (!damageAgrees) {
            return "physical";
        }
        com.bslx.XueXiMod.shu.Technique technique = techniqueId == null
                ? null : com.bslx.XueXiMod.shu.TechniqueManager.getById(techniqueId);
        com.bslx.XueXiMod.shu.ShuAttribute attribute = technique == null ? null : technique.getAttribute();
        if (attribute == null || attribute == com.bslx.XueXiMod.shu.ShuAttribute.NONE) {
            return "physical";
        }
        return switch (attribute) {
            case FIRE -> "fire";
            case WATER -> "water";
            case WOOD -> "wood";
            case EARTH -> "earth";
            case METAL -> "metal";
            case NONE -> "physical";
        };
    }

    private static void commit(TrainingDummyEntity dummy, Receive receive, float committed) {
        Frame frame = ACTIVE.get();
        if (!(dummy.level() instanceof ServerLevel) || frame == null || frame.target != dummy
                || !sameHurt(frame.source, receive.source) || frame.parts.isEmpty()
                || !Float.isFinite(frame.inputAmount) || frame.inputAmount <= 0.0F
                || !Float.isFinite(committed) || committed <= 0.0F) {
            return;
        }
        float directWeight = 0.0F;
        for (Part part : frame.parts) {
            directWeight += part.weight();
        }
        if (!Float.isFinite(directWeight) || directWeight <= 0.0F) {
            return;
        }
        float shown = directShown(committed, frame.inputAmount, directWeight);
        if (!Float.isFinite(shown) || shown <= 0.0F) {
            return;
        }
        IdentityHashMap<Part, Float> shares = new IdentityHashMap<>();
        float assigned = 0.0F;
        Part largest = null;
        for (Part part : frame.parts) {
            float share = shown * (part.weight() / directWeight);
            shares.put(part, share);
            assigned += share;
            if (largest == null || part.weight() > largest.weight()) {
                largest = part;
            }
        }
        float remainder = shown - assigned;
        if (largest != null && Float.isFinite(remainder) && remainder != 0.0F) {
            shares.put(largest, shares.get(largest) + remainder);
        }
        List<TrainingStrikeLog.Share> history = new ArrayList<>();
        for (Part part : frame.parts) {
            float share = shares.getOrDefault(part, 0.0F);
            if (share > 0.0F) {
                dummy.acceptDirectHit(part, share);
                history.add(new TrainingStrikeLog.Share(part.casterId(), techniqueLabel(part.techniqueId()),
                        part.element(), share, loggedOrigin(part.castId())));
            }
        }
        if (!history.isEmpty()) {
            dummy.recordTechniqueStrike(history);
        }
    }

    /** 最终生效值按本体权重占本次 hurt 入参的比例计入，附加只留在分母。 */
    public static float directShown(float committed, float sentAmount, float directWeight) {
        if (!visibleAmount(committed) || !Float.isFinite(sentAmount) || sentAmount <= 0.0F
                || !visibleAmount(directWeight)) {
            return 0.0F;
        }
        float shown = committed * Math.min(1.0F, directWeight / sentAmount);
        return visibleAmount(shown) ? shown : 0.0F;
    }

    private static String techniqueLabel(String techniqueId) {
        com.bslx.XueXiMod.shu.Technique technique = techniqueId == null || techniqueId.isBlank()
                ? null : com.bslx.XueXiMod.shu.TechniqueManager.getById(techniqueId);
        String shownName = technique == null || technique.getName() == null || technique.getName().isBlank()
                ? techniqueId : technique.getName();
        return clipText(shownName);
    }

    private static TrainingStrikeLog.Origin loggedOrigin(UUID castId) {
        CastOrigin stored = origin(castId);
        if (stored == null) {
            return TrainingStrikeLog.Origin.NONE;
        }
        return new TrainingStrikeLog.Origin(stored.carrierKey(), stored.carrierName(), stored.skillName(), stored.slot());
    }

    private static TrainingStrikeLog.Weapon launchedWeapon(DamageSource source) {
        if (source == null) {
            return TrainingStrikeLog.Weapon.NONE;
        }
        net.minecraft.world.entity.Entity direct = source.getDirectEntity();
        if (direct instanceof net.minecraft.world.entity.projectile.Projectile) {
            TrainingStrikeLog.Weapon remembered = TrainingWeaponMemory.recallShot(direct.getUUID());
            if (remembered.knownWeapon() || remembered.identifiesProjectile()) {
                return remembered;
            }
            return TrainingWeaponMemory.unknownProjectile(direct);
        }
        if (direct instanceof net.minecraft.server.level.ServerPlayer player && source.getEntity() == player) {
            return TrainingWeaponMemory.fromHand(player.getMainHandItem());
        }
        return TrainingStrikeLog.Weapon.NONE;
    }

    private static String clipText(String value) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        return trimmed.length() <= 96 ? trimmed : trimmed.substring(0, 96);
    }

    /** 没有术式份额、但 Forge 已提交正伤害时，按原版来源单独入账。 */
    private static void noteVanilla(TrainingDummyEntity dummy, Receive receive) {
        if (!(dummy.level() instanceof ServerLevel) || receive.source == null
                || !visibleAmount(receive.finalAmount)) {
            return;
        }
        net.minecraft.world.entity.Entity cause = receive.source.getEntity();
        UUID owner = cause instanceof net.minecraft.server.level.ServerPlayer player ? player.getUUID() : null;
        String message = receive.source.getMsgId();
        String messageKey = message == null || message.isBlank() ? "generic" : message;
        dummy.acceptVanillaHit(owner, messageKey, receive.finalAmount);
        dummy.recordVanillaStrike(owner, messageKey, receive.finalAmount, launchedWeapon(receive.source));
    }

    /**
     * 正伤害先看术式帧。已匹配的帧只走直接份额，不因为没有正数份额改记原版。
     * 没有匹配帧时，只有原版伤害类型能进原版账。
     */
    private static void account(TrainingDummyEntity dummy, Receive receive, boolean accepted) {
        switch (route(accepted, receive.healthWritten, receive.finalAmount,
                frameMatched(dummy, receive), vanillaType(receive.source))) {
            case DIRECT -> commit(dummy, receive, receive.finalAmount);
            case VANILLA -> noteVanilla(dummy, receive);
            case NONE -> {
            }
        }
    }

    public static Route route(boolean accepted, boolean healthWritten, float finalAmount,
                       boolean frameMatched, boolean vanillaType) {
        boolean positive = accepted && healthWritten && Float.isFinite(finalAmount) && finalAmount > 0.0F;
        if (!positive) {
            return Route.NONE;
        }
        if (frameMatched) {
            return Route.DIRECT;
        }
        return vanillaType ? Route.VANILLA : Route.NONE;
    }

    /** 原版伤害类型的命名空间判断。minecraft:on_fire 与 minecraft:in_wall 都走这里。 */
    public static boolean minecraftDamage(ResourceLocation damageTypeId) {
        return damageTypeId != null && "minecraft".equals(damageTypeId.getNamespace());
    }

    /** 与 account 相同的路由。正数且无术式帧的原版类型才会进入 noteVanilla。 */
    public static Route routeDamage(ResourceLocation damageTypeId, boolean accepted, boolean healthWritten,
                                    float finalAmount, boolean frameMatched) {
        return route(accepted, healthWritten, finalAmount, frameMatched, minecraftDamage(damageTypeId));
    }

    static boolean visibleAmount(float amount) {
        return Float.isFinite(amount) && amount > 0.0F;
    }

    private static boolean vanillaType(DamageSource source) {
        if (source == null || source.typeHolder() == null) {
            return false;
        }
        Optional<net.minecraft.resources.ResourceKey<DamageType>> key = source.typeHolder().unwrapKey();
        return key.isPresent() && minecraftDamage(key.get().location());
    }

    public enum Route {
        NONE,
        DIRECT,
        VANILLA
    }

    private static boolean frameMatched(TrainingDummyEntity dummy, Receive receive) {
        Frame frame = ACTIVE.get();
        return frame != null && frame.target == dummy && sameHurt(frame.source, receive.source);
    }

    private static Receive matchedReceive(LivingEntity living, DamageSource source) {
        ArrayDeque<Receive> receives = RECEIVES.get();
        if (receives == null || receives.isEmpty() || living == null || source == null) {
            return null;
        }
        Receive receive = receives.peekLast();
        if (receive.dummy != living || receive.source != source) {
            return null;
        }
        return receive;
    }

    /**
     * Forge 事件会复制伤害来源。同一实体、同一直接实体、同一类型和同一位置才算这次 hurt。
     */
    private static boolean sameHurt(DamageSource frameSource, DamageSource receiveSource) {
        if (frameSource == receiveSource) {
            return true;
        }
        if (frameSource == null || receiveSource == null || frameSource.type() != receiveSource.type()
                || frameSource.getEntity() != receiveSource.getEntity()
                || frameSource.getDirectEntity() != receiveSource.getDirectEntity()) {
            return false;
        }
        net.minecraft.world.phys.Vec3 framePosition = frameSource.sourcePositionRaw();
        net.minecraft.world.phys.Vec3 receivePosition = receiveSource.sourcePositionRaw();
        if (framePosition == receivePosition) {
            return true;
        }
        return framePosition != null && receivePosition != null && framePosition.equals(receivePosition);
    }

    private static ArrayDeque<Receive> receives() {
        ArrayDeque<Receive> receives = RECEIVES.get();
        if (receives == null) {
            receives = new ArrayDeque<>();
            RECEIVES.set(receives);
        }
        return receives;
    }

    private static List<Part> usableParts(List<Part> parts) {
        if (parts == null || parts.isEmpty()) {
            return List.of();
        }
        List<Part> usable = new ArrayList<>();
        for (Part part : parts) {
            if (part == null || part.casterId() == null || part.castId() == null
                    || part.techniqueId() == null || part.techniqueId().isBlank()
                    || !Float.isFinite(part.weight()) || part.weight() <= 0.0F) {
                continue;
            }
            usable.add(part);
        }
        return usable;
    }

    private static String normalize(String requested) {
        if (requested == null || requested.isBlank()) {
            return "auto";
        }
        return switch (requested) {
            case "fire", "water", "wood", "earth", "metal", "physical", "neutral", "auto" -> requested;
            default -> "physical";
        };
    }

    private static Claim currentClaim() {
        List<Claim> claims = CLAIMS.get();
        if (claims == null || claims.isEmpty()) {
            return null;
        }
        return claims.get(claims.size() - 1);
    }

    private static void trimOrders(long now) {
        if (CAST_ORDERS.size() <= MAXIMUM_CAST_ORDERS) {
            return;
        }
        for (Map.Entry<UUID, Long> entry : List.copyOf(CAST_TOUCHED.entrySet())) {
            if (CAST_ORDERS.size() <= MAXIMUM_CAST_ORDERS) {
                return;
            }
            if (now - entry.getValue() < CAST_ORDER_TTL_MILLIS) {
                continue;
            }
            Long sequence = CAST_ORDERS.get(entry.getKey());
            if (sequence != null) {
                CAST_ORDERS.remove(entry.getKey(), sequence);
            }
            ROUND_ORDERS.remove(entry.getKey());
            CAST_TOUCHED.remove(entry.getKey(), entry.getValue());
            CAST_ORIGINS.remove(entry.getKey());
        }
        while (CAST_ORDERS.size() > MAXIMUM_CAST_ORDERS) {
            UUID oldest = null;
            long oldestTouch = Long.MAX_VALUE;
            for (Map.Entry<UUID, Long> entry : CAST_TOUCHED.entrySet()) {
                if (CAST_ORDERS.containsKey(entry.getKey()) && entry.getValue() < oldestTouch) {
                    oldest = entry.getKey();
                    oldestTouch = entry.getValue();
                }
            }
            if (oldest == null) {
                CAST_ORDERS.clear();
                CAST_TOUCHED.clear();
                CAST_ORIGINS.clear();
                break;
            }
            Long sequence = CAST_ORDERS.remove(oldest);
            CAST_TOUCHED.remove(oldest);
            ROUND_ORDERS.remove(oldest);
            CAST_ORIGINS.remove(oldest);
            if (sequence == null && CAST_TOUCHED.isEmpty()) {
                break;
            }
        }
    }

    private static List<Claim> claims() {
        List<Claim> claims = CLAIMS.get();
        if (claims == null) {
            claims = new ArrayList<>();
            CLAIMS.set(claims);
        }
        return claims;
    }

    /** 配对压入和弹出。没有 checked exception。 */
    public static final class Scope implements AutoCloseable {
        private static final Scope NONE = new Scope(null);

        private final Claim claim;
        private boolean closed;

        private Scope(Claim claim) {
            this.claim = claim;
        }

        @Override
        public void close() {
            if (this.closed || this.claim == null) {
                return;
            }
            this.closed = true;
            List<Claim> claims = CLAIMS.get();
            if (claims == null) {
                return;
            }
            claims.remove(this.claim);
            if (claims.isEmpty()) {
                CLAIMS.remove();
            }
        }
    }

    private static final class Claim {
        private final UUID castId;

        private Claim(UUID castId) {
            this.castId = castId;
        }
    }

    private static final class Frame {
        private final LivingEntity target;
        private final DamageSource source;
        private final float inputAmount;
        private final List<Part> parts;

        private Frame(LivingEntity target, DamageSource source, float inputAmount, List<Part> parts) {
            this.target = target;
            this.source = source;
            this.inputAmount = inputAmount;
            this.parts = List.copyOf(parts);
        }
    }

    /** 一次假人 hurt 调用。最终值和生命写入都只属于这一帧。 */
    private static final class Receive {
        private final TrainingDummyEntity dummy;
        private final DamageSource source;
        private final float healthBefore;
        private float finalAmount = Float.NaN;
        private boolean healthWritten;

        private Receive(TrainingDummyEntity dummy, DamageSource source, float healthBefore) {
            this.dummy = dummy;
            this.source = source;
            this.healthBefore = healthBefore;
        }
    }
}
