package com.bslx.XueXiMod.training;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import com.bslx.XueXiMod.mixin.AbstractArrowPickupAccess;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayDeque;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 箭、弩和三叉戟只冻结本次发射方法交出的武器，或弹体自己保存的物品。 */
@Mod.EventBusSubscriber(modid = com.bslx.XueXiMod.XueXiMod.MOD_ID)
public final class TrainingWeaponMemory {
    private static final int MAXIMUM_SHOTS = 256;
    private static final ConcurrentHashMap<UUID, TrainingStrikeLog.Weapon> SHOTS = new ConcurrentHashMap<>();
    private static final ArrayDeque<UUID> ORDER = new ArrayDeque<>();

    private TrainingWeaponMemory() {
    }

    public static TrainingStrikeLog.Weapon fromHand(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return TrainingStrikeLog.Weapon.NONE;
        }
        ResourceLocation itemKey = ForgeRegistries.ITEMS.getKey(stack.getItem());
        String shownName = stack.getHoverName().getString();
        return new TrainingStrikeLog.Weapon(itemKey == null ? "" : itemKey.toString(),
                shownName == null ? "" : shownName, "", "");
    }

    /**
     * 已知发射武器优先。没有发射武器时，只有弹体自己保存的武器能记成武器。
     * 其余只保留弹体类型，不把另一只手写成已知武器。
     */
    public static TrainingStrikeLog.Weapon resolveShot(TrainingStrikeLog.Weapon firingWeapon,
                                                       TrainingStrikeLog.Weapon savedWeapon,
                                                       String projectileKey, String projectileName) {
        if (firingWeapon != null && firingWeapon.knownWeapon()) {
            return new TrainingStrikeLog.Weapon(firingWeapon.itemKey(), firingWeapon.itemName());
        }
        if (savedWeapon != null && savedWeapon.knownWeapon()) {
            return new TrainingStrikeLog.Weapon(savedWeapon.itemKey(), savedWeapon.itemName());
        }
        String storedKey = projectileKey == null ? "" : projectileKey;
        String storedName = projectileName == null ? "" : projectileName;
        if (storedKey.isBlank() && storedName.isBlank()) {
            return TrainingStrikeLog.Weapon.NONE;
        }
        return new TrainingStrikeLog.Weapon("", "", storedKey, storedName);
    }

    public static void rememberShot(UUID projectileId, TrainingStrikeLog.Weapon weapon) {
        if (projectileId == null) {
            return;
        }
        if (weapon == null || (!weapon.knownWeapon() && !weapon.identifiesProjectile())) {
            return;
        }
        SHOTS.put(projectileId, weapon);
        synchronized (ORDER) {
            ORDER.addLast(projectileId);
            while (ORDER.size() > MAXIMUM_SHOTS) {
                UUID oldest = ORDER.pollFirst();
                if (oldest != null) {
                    SHOTS.remove(oldest);
                }
            }
        }
    }

    public static TrainingStrikeLog.Weapon recallShot(UUID projectileId) {
        if (projectileId == null) {
            return TrainingStrikeLog.Weapon.NONE;
        }
        TrainingStrikeLog.Weapon weapon = SHOTS.get(projectileId);
        return weapon == null ? TrainingStrikeLog.Weapon.NONE : weapon;
    }

    /** 没有冻结到发射武器时，只报告弹体自己的物品名或实体类型。 */
    public static TrainingStrikeLog.Weapon unknownProjectile(net.minecraft.world.entity.Entity projectile) {
        if (projectile == null) {
            return TrainingStrikeLog.Weapon.NONE;
        }
        ResourceLocation projectileType = ForgeRegistries.ENTITY_TYPES.getKey(projectile.getType());
        String projectileKey = projectileType == null ? "" : projectileType.toString();
        String projectileName = projectileKey;
        if (projectile instanceof AbstractArrow arrow && !(projectile instanceof ThrownTrident)) {
            TrainingStrikeLog.Weapon ammunition = fromHand(((AbstractArrowPickupAccess) arrow).xuexiPickupItem());
            if (ammunition.knownWeapon()) {
                projectileName = ammunition.itemName();
            }
        } else if (projectile instanceof ThrownTrident trident) {
            TrainingStrikeLog.Weapon savedWeapon = fromHand(((AbstractArrowPickupAccess) trident).xuexiPickupItem());
            if (savedWeapon.knownWeapon()) {
                return savedWeapon;
            }
        }
        return resolveShot(TrainingStrikeLog.Weapon.NONE, TrainingStrikeLog.Weapon.NONE, projectileKey, projectileName);
    }

    @SubscribeEvent
    public static void clearLaunchScope(TickEvent.ServerTickEvent tickEvent) {
        if (tickEvent.phase == TickEvent.Phase.END) {
            TrainingShotScope.clear();
        }
    }

    @SubscribeEvent
    public static void rememberLaunched(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        Entity launched = event.getEntity();
        ItemStack firingStack = TrainingShotScope.currentStack();
        boolean vanillaShot = launched instanceof AbstractArrow || launched instanceof FireworkRocketEntity;
        if (!vanillaShot && (firingStack == null || firingStack.isEmpty())) {
            return;
        }
        if (!(launched instanceof net.minecraft.world.entity.projectile.Projectile projectile)) {
            return;
        }
        if (!(projectile.getOwner() instanceof ServerPlayer)) {
            return;
        }
        TrainingStrikeLog.Weapon savedWeapon = launched instanceof ThrownTrident trident
                ? fromHand(((AbstractArrowPickupAccess) trident).xuexiPickupItem())
                : TrainingStrikeLog.Weapon.NONE;
        ResourceLocation projectileType = ForgeRegistries.ENTITY_TYPES.getKey(launched.getType());
        String projectileKey = projectileType == null ? "" : projectileType.toString();
        String projectileName = projectileKey;
        if (launched instanceof AbstractArrow arrow && !(launched instanceof ThrownTrident)) {
            TrainingStrikeLog.Weapon ammunition = fromHand(((AbstractArrowPickupAccess) arrow).xuexiPickupItem());
            if (ammunition.knownWeapon()) {
                projectileName = ammunition.itemName();
            }
        }
        rememberShot(launched.getUUID(), resolveShot(fromHand(firingStack), savedWeapon, projectileKey, projectileName));
    }
}
