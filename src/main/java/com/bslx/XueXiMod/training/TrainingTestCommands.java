package com.bslx.XueXiMod.training;

import com.bslx.XueXiMod.item.ModItems;
import com.bslx.XueXiMod.item.StaffItem;
import com.bslx.XueXiMod.item.StaffSkills;
import com.bslx.XueXiMod.network.BoundSkillSyncPacket;
import com.bslx.XueXiMod.network.CastTiming;
import com.bslx.XueXiMod.network.DaojueChargeSession;
import com.bslx.XueXiMod.network.HoldRepeat;
import com.bslx.XueXiMod.network.SkillUsePacket;
import com.bslx.XueXiMod.player.PlayerBoundSkills;
import com.bslx.XueXiMod.player.PlayerShuData;
import com.bslx.XueXiMod.shu.ShuAttribute;
import com.bslx.XueXiMod.shu.Technique;
import com.bslx.XueXiMod.shu.TechniqueAccess;
import com.bslx.XueXiMod.shu.TechniqueIds;
import com.bslx.XueXiMod.shu.TechniqueManager;
import com.bslx.XueXiMod.shu.TechniqueType;
import com.bslx.XueXiMod.shu.technique.release.ChainCompatibility;
import com.bslx.XueXiMod.shu.technique.release.ReleaseDefinition;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.bslx.XueXiMod.shu.technique.release.SwordMulticastGate;
import com.bslx.XueXiMod.shu.technique.release.capture.ActorCaptureCarrierGate;
import com.bslx.XueXiMod.shu.technique.release.capture.ActorCaptureTexts;
import com.bslx.XueXiMod.shu.technique.release.capture.CaptureCarrierCheck;
import com.bslx.XueXiMod.shu.technique.release.capture.CaptureCarrierDecision;
import com.bslx.XueXiMod.skill.Skill;
import com.mojang.logging.LogUtils;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.level.BlockEvent;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 权限 2 的本人试炼命令。只接真实玩家，不接 FakePlayer。
 */
public final class TrainingTestCommands {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final double FORWARD_BLOCKS = 3.0D;
    private static final int CHAIN_LOWER_BOUND = 1;
    private static final int CHAIN_UPPER_BOUND = 32;

    private TrainingTestCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(branch());
    }

    public static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> branch() {
        com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> chain =
                entryArgument(1, false);
        com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> current = chain;
        for (int count = 2; count <= CHAIN_UPPER_BOUND; count++) {
            com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> next =
                    entryArgument(count, false);
            current.then(next);
            current = next;
        }
        com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> swordChain =
                entryArgument(1, true);
        com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> swordCurrent = swordChain;
        for (int count = 2; count <= CHAIN_UPPER_BOUND; count++) {
            com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> next =
                    entryArgument(count, true);
            swordCurrent.then(next);
            swordCurrent = next;
        }
        return Commands.literal("test")
                .executes(TrainingTestCommands::prepare)
                .then(Commands.literal("clear").executes(TrainingTestCommands::clearTargets))
                .then(Commands.literal("place")
                        .executes(TrainingTestCommands::placeForward)
                        .then(Commands.argument("target", BlockPosArgument.blockPos())
                                .executes(TrainingTestCommands::placeSpecified)))
                .then(Commands.literal("staff").then(chain))
                .then(Commands.literal("sword").then(swordChain))
                .then(Commands.literal("cast")
                        .executes(TrainingTestCommands::cast)
                        .then(Commands.literal("free").executes(TrainingTestCommands::castFree)))
                .then(Commands.literal("knockback")
                        .then(Commands.literal("on").executes(context -> setKnockback(context, true)))
                        .then(Commands.literal("off").executes(context -> setKnockback(context, false))))
                .then(Commands.literal("reset").executes(TrainingTestCommands::resetKnockback));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String>
    entryArgument(int count, boolean swordCarrier) {
        String argumentName = count == 1 ? "entry" : "entry" + count;
        return Commands.argument(argumentName, StringArgumentType.word())
                .suggests((context, builder) -> {
                    suggestEntries(builder);
                    return builder.buildFuture();
                })
                .executes(context -> swordCarrier ? replaceSword(context, count) : replaceStaff(context, count));
    }

    private static void suggestEntries(com.mojang.brigadier.suggestion.SuggestionsBuilder builder) {
        for (Technique technique : TechniqueManager.playerCatalog()) {
            builder.suggest(technique.getId());
            for (ShuAttribute embryo : ShuAttribute.values()) {
                if (embryo != ShuAttribute.NONE) {
                    builder.suggest(technique.getId() + "=" + embryo.getId());
                }
            }
        }
    }

    private static int prepare(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = realPlayer(context.getSource());
        if (player == null) {
            LOGGER.info("裸 /shu test 已收到，发出者不是存活的真实玩家");
            fail(context.getSource(), "试炼命令只接存活的真实玩家");
            return 0;
        }
        LOGGER.info("裸 /shu test 已收到，玩家 {}，yaw {}", player.getUUID(), player.getYRot());
        TrainingAimLock.Lock previous = TrainingAimLock.stored(player);
        if (previous != null && previous.matches(player)) {
            TrainingAimLock.clear(player);
            succeed(context.getSource(), "已解锁准星。试炼傀儡仍保留，UUID "
                    + previous.targetId());
            return 1;
        }
        ServerLevel level = player.serverLevel();
        TrainingDummyEntity aimed = aimedOwnedTarget(level, player);
        if (aimed != null) {
            return bindExisting(context, player, aimed);
        }
        Vec3 horizontal = horizontalFacing(player);
        if (horizontal == null) {
            LOGGER.info("裸 /shu test 水平朝向无效，玩家 {}", player.getUUID());
            fail(context.getSource(), "水平朝向无效，没有改动场地或锁定");
            return 0;
        }
        Vec3 feet = player.position().add(horizontal.scale(FORWARD_BLOCKS));
        BlockPos targetCell = BlockPos.containing(feet.x, player.getY(), feet.z);
        return placeTarget(context, player, targetCell, true);
    }

    private static int clearTargets(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        MinecraftServer server = context.getSource().getServer();
        if (server == null || !server.isSameThread()) {
            fail(context.getSource(), "试炼清场只能在服务端主线程执行");
            return 0;
        }
        int removed;
        try {
            TrainingDummyGeneration.get(server).advance();
            removed = TrainingDummyRegistry.purge(server);
        } catch (RuntimeException failure) {
            LOGGER.warn("试炼清场失败", failure);
            fail(context.getSource(), "试炼清场失败，没有确认完成");
            return 0;
        }
        if (removed < 0) {
            fail(context.getSource(), "试炼清场未完成，仍有傀儡未能移除");
            return 0;
        }
        TrainingDummyRegistry.clearOnlineLocks(server);
        succeed(context.getSource(), "试炼傀儡清理完成，即时移除 " + removed
                + " 只，旧傀儡将在读入时清除");
        return 1;
    }

    private static int placeForward(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = realPlayer(context.getSource());
        if (player == null) {
            fail(context.getSource(), "试炼命令只接存活的真实玩家");
            return 0;
        }
        if (TrainingAimLock.stored(player) != null) {
            fail(context.getSource(), "当前已有试炼锁定，不能新建傀儡");
            return 0;
        }
        Vec3 horizontal = horizontalFacing(player);
        if (horizontal == null) {
            fail(context.getSource(), "水平朝向无效，没有改动场地或锁定");
            return 0;
        }
        Vec3 feet = player.position().add(horizontal.scale(FORWARD_BLOCKS));
        BlockPos targetCell = BlockPos.containing(feet.x, player.getY(), feet.z);
        return placeTarget(context, player, targetCell, false);
    }

    private static int placeSpecified(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = realPlayer(context.getSource());
        if (player == null) {
            fail(context.getSource(), "试炼命令只接存活的真实玩家");
            return 0;
        }
        if (TrainingAimLock.stored(player) != null) {
            fail(context.getSource(), "当前已有试炼锁定，不能新建傀儡");
            return 0;
        }
        BlockPos targetCell;
        try {
            targetCell = BlockPosArgument.getLoadedBlockPos(context, "target");
        } catch (CommandSyntaxException exception) {
            fail(context.getSource(), "目标格不在当前维度、超出世界或尚未加载");
            return 0;
        }
        if (player.serverLevel() != context.getSource().getLevel()) {
            fail(context.getSource(), "目标格不在当前维度或尚未加载");
            return 0;
        }
        return placeTarget(context, player, targetCell, false);
    }

    private static int placeTarget(CommandContext<CommandSourceStack> context, ServerPlayer player,
                                   BlockPos targetCell, boolean allowReuse) {
        ServerLevel level = player.serverLevel();
        if (!level.isInWorldBounds(targetCell) || !level.getWorldBorder().isWithinBounds(targetCell)
                || !level.isLoaded(targetCell)) {
            fail(context.getSource(), "目标格超出世界、边界或尚未加载：" + formatCell(targetCell));
            return 0;
        }
        BlockPos headCell = targetCell.above();
        if (!level.isInWorldBounds(headCell) || !level.getWorldBorder().isWithinBounds(headCell)
                || !level.isLoaded(headCell)) {
            fail(context.getSource(), "傀儡头部空间超出世界、边界或尚未加载：" + formatCell(headCell));
            return 0;
        }
        int minimumBuildHeight = level.getMinBuildHeight();
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, targetCell.getX(), targetCell.getZ());
        if (targetCell.getY() < minimumBuildHeight || targetCell.getY() > surface + 8) {
            fail(context.getSource(), "目标高度不合适：" + formatCell(targetCell));
            return 0;
        }
        Vec3 center = Vec3.atBottomCenterOf(targetCell);
        AABB body = new AABB(center.x - 0.35D, center.y, center.z - 0.35D,
                center.x + 0.35D, center.y + 1.8D, center.z + 0.35D);
        TrainingDummyEntity reusable = null;
        if (allowReuse) {
            reusable = findOwnTarget(level, targetCell, player);
            if (reusable != null && (!ownedBy(player, reusable)
                    || !lineOpen(level, player.getEyePosition(), reusableCenter(reusable), player))) {
                reusable = null;
            }
        }
        if (reusable == null) {
            String occupied = occupationReason(level, targetCell, body, player);
            if (occupied != null) {
                fail(context.getSource(), occupied + "，位置" + formatCell(targetCell));
                return 0;
            }
            if (!level.isEmptyBlock(targetCell) || !level.isEmptyBlock(headCell)) {
                fail(context.getSource(), "目标格或头部被方块挡住：" + formatCell(targetCell));
                return 0;
            }
            if (!level.noCollision(body)) {
                fail(context.getSource(), "目标位置有碰撞挡住：" + formatCell(targetCell));
                return 0;
            }
        }
        BlockPos supportCell = targetCell.below();
        boolean createdSupport = false;
        BlockSnapshot supportSnapshot = null;
        if (!supportReusable(level, supportCell)) {
            String supportReason = supportRefusal(level, player, supportCell);
            if (supportReason != null) {
                fail(context.getSource(), supportReason);
                return 0;
            }
            supportSnapshot = BlockSnapshot.create(level.dimension(), level, supportCell);
            BlockState previousState = level.getBlockState(supportCell);
            if (!level.setBlock(supportCell, Blocks.BEDROCK.defaultBlockState(), Block.UPDATE_ALL)) {
                restore(supportSnapshot);
                fail(context.getSource(), "基岩写入失败，已回滚：" + formatCell(supportCell));
                return 0;
            }
            BlockEvent.EntityPlaceEvent placeEvent = new BlockEvent.EntityPlaceEvent(
                    supportSnapshot, previousState, player);
            if (MinecraftForge.EVENT_BUS.post(placeEvent)
                    || !level.getBlockState(supportCell).is(Blocks.BEDROCK)) {
                restore(supportSnapshot);
                fail(context.getSource(), "基岩放置被取消，已回滚：" + formatCell(supportCell));
                return 0;
            }
            createdSupport = true;
        }
        boolean createdTarget = false;
        TrainingDummyEntity target = reusable;
        if (target == null) {
            float bodyYaw = player.getYRot() + 180.0F;
            target = TrainingDummyEntity.createAt(level, center, bodyYaw, player.getUUID());
            if (target == null) {
                rollbackSupport(createdSupport, supportSnapshot);
                fail(context.getSource(), "试炼傀儡创建失败，已回滚");
                return 0;
            }
            target.setInvulnerable(false);
            target.markPersistentTrainingTarget(true);
            try {
                target = admitTarget(level, targetCell, target);
            } catch (RuntimeException failure) {
                removeAdmitted(target);
                rollbackSupport(createdSupport, supportSnapshot);
                LOGGER.warn("试炼傀儡出生失败，已回滚本次基岩，玩家 {}", player.getUUID(), failure);
                fail(context.getSource(), "试炼傀儡加入世界失败，已回滚");
                return 0;
            }
            if (target == null) {
                rollbackSupport(createdSupport, supportSnapshot);
                fail(context.getSource(), "试炼傀儡加入世界失败，已回滚");
                return 0;
            }
            createdTarget = true;
        }
        try {
            player.lookAt(EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
            if (player.distanceTo(target) > TrainingAimLock.MAXIMUM_DISTANCE) {
                if (createdTarget) {
                    target.discard();
                }
                rollbackSupport(createdSupport, supportSnapshot);
                fail(context.getSource(), "目标超出试炼锁定距离：" + formatCell(targetCell));
                return 0;
            }
            if (!TrainingAimLock.bind(player, target)) {
                if (createdTarget) {
                    target.discard();
                }
                rollbackSupport(createdSupport, supportSnapshot);
                fail(context.getSource(), "准星锁定失败，已回滚新增的傀儡和基岩");
                return 0;
            }
        } catch (RuntimeException failure) {
            if (createdTarget) {
                target.discard();
            }
            rollbackSupport(createdSupport, supportSnapshot);
            LOGGER.warn("试炼锁定失败，已回滚本次新增的傀儡和基岩，玩家 {}", player.getUUID(), failure);
            fail(context.getSource(), "准星锁定失败，已回滚新增的傀儡和基岩");
            return 0;
        }
        String action = createdTarget ? "新建" : "复用";
        succeed(context.getSource(), action + "试炼傀儡，UUID " + target.getUUID()
                + "，支撑" + formatCell(supportCell) + "，准星已锁定");
        return 1;
    }

    private static int replaceStaff(CommandContext<CommandSourceStack> context, int count)
            throws CommandSyntaxException {
        ServerPlayer player = realPlayer(context.getSource());
        if (player == null) {
            fail(context.getSource(), "试炼命令只接存活的真实玩家");
            return 0;
        }
        if (count < CHAIN_LOWER_BOUND || count > CHAIN_UPPER_BOUND) {
            fail(context.getSource(), "测试法器只接受 1 到 32 条");
            return 0;
        }
        List<StaffSkills.Entry> entries = new ArrayList<>();
        for (int index = 1; index <= count; index++) {
            String raw = StringArgumentType.getString(context, index == 1 ? "entry" : "entry" + index);
            StaffSkills.Entry entry = parseEntry(raw);
            if (entry == null) {
                fail(context.getSource(), "无法识别条目：" + raw + "。主手未改");
                return 0;
            }
            entries.add(entry);
        }
        String refusal = assemblyRefusal(player, entries);
        if (refusal != null) {
            fail(context.getSource(), refusal + "主手未改");
            return 0;
        }
        ItemStack preview = new ItemStack(ModItems.test_staff.get());
        StaffSkills.ReplaceResult previewResult = StaffSkills.replaceEntriesExact(preview, entries);
        if (!previewResult.accepted()) {
            fail(context.getSource(), (previewResult.playerText().isBlank()
                    ? "测试法器预检失败" : previewResult.playerText()) + "。主手未改");
            return 0;
        }
        int selected = player.getInventory().selected;
        ItemStack previous = player.getInventory().getItem(selected).copy();
        ItemStack replacement = preview.copy();
        player.getInventory().setItem(selected, ItemStack.EMPTY);
        player.getInventory().setItem(selected, replacement);
        ItemStack written = player.getInventory().getItem(selected);
        if (!ItemStack.isSameItemSameTags(written, replacement)) {
            player.getInventory().setItem(selected, previous);
            fail(context.getSource(), "主手写入失败，原格已保持");
            return 0;
        }
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        player.containerMenu.broadcastChanges();
        succeed(context.getSource(), "已用新的测试法器覆盖主手，共 " + count + " 条");
        if (count == 2 && "magic_arcane_missile".equals(entries.get(0).techniqueId)
                && "universal_lock_target".equals(entries.get(1).techniqueId)) {
            context.getSource().sendSuccess(() -> Component.translatable(
                    "command.xueximod.training.example"), false);
        }
        return count;
    }

    /** 绑定剑术/个人槽 1，并用干净木剑覆盖主手，供后台自动验收直放。 */
    private static int replaceSword(CommandContext<CommandSourceStack> context, int count)
            throws CommandSyntaxException {
        ServerPlayer player = realPlayer(context.getSource());
        if (player == null) {
            fail(context.getSource(), "试炼命令只接存活的真实玩家");
            return 0;
        }
        if (count < CHAIN_LOWER_BOUND || count > CHAIN_UPPER_BOUND) {
            fail(context.getSource(), "测试剑槽只接受 1 到 32 条");
            return 0;
        }
        List<StaffSkills.Entry> entries = new ArrayList<>();
        for (int index = 1; index <= count; index++) {
            String raw = StringArgumentType.getString(context, index == 1 ? "entry" : "entry" + index);
            StaffSkills.Entry entry = parseEntry(raw);
            if (entry == null) {
                fail(context.getSource(), "无法识别条目：" + raw + "。剑槽未改");
                return 0;
            }
            entries.add(entry);
        }
        String refusal = swordAssemblyRefusal(player, entries);
        if (refusal != null) {
            fail(context.getSource(), refusal + "剑槽未改");
            return 0;
        }
        Skill skill = StaffSkills.skillFromEntries(entries);
        if (skill == null || !TechniqueAccess.skillAllowed(skill)) {
            fail(context.getSource(), "整链不能装配。剑槽未改");
            return 0;
        }
        PlayerBoundSkills.set(player, 0, skill);
        BoundSkillSyncPacket.send(player);
        int selected = player.getInventory().selected;
        ItemStack sword = new ItemStack(Items.WOODEN_SWORD);
        player.getInventory().setItem(selected, sword);
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        player.containerMenu.broadcastChanges();
        succeed(context.getSource(), "已绑定剑术槽 1 并用木剑覆盖主手，共 " + count + " 条");
        return count;
    }

    private static int cast(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = realPlayer(context.getSource());
        if (player == null) {
            fail(context.getSource(), "试炼命令只接存活的真实玩家");
            return 0;
        }
        TrainingAimLock.Lock lock = TrainingAimLock.stored(player);
        if (lock == null || !lock.matches(player)) {
            fail(context.getSource(), "没有有效的试炼傀儡锁定");
            return 0;
        }
        if (!canTestCastCarrier(player)) {
            fail(context.getSource(), "主手不是测试法器且剑术槽 1 未绑定");
            return 0;
        }
        if (HoldRepeat.held(player.getUUID(), 0) || DaojueChargeSession.holding(player)) {
            fail(context.getSource(), "按住施法尚未松开，这次没有施法");
            return 0;
        }
        Entity entity = player.server.getLevel(lock.dimension()).getEntity(lock.targetId());
        if (!(entity instanceof TrainingDummyEntity target) || !target.isAlive()) {
            fail(context.getSource(), "锁定的试炼傀儡已失效");
            return 0;
        }
        player.lookAt(EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
        CastTiming timing = SkillUsePacket.offerOnce(player, 0);
        if (timing == null || !timing.accepted()) {
            fail(context.getSource(), timing != null && timing.lacksMana()
                    ? "法力不足，这次没有开始施法"
                    : "施法被现有流程拒绝，没有开始");
            return 0;
        }
        int tick = player.getServer().getTickCount();
        succeed(context.getSource(), "已开始施法，tick " + tick + "，靶 UUID " + target.getUUID());
        return 1;
    }

    /** 无锁靶直放：供御剑、列剑等自施或环境操纵类术式在当前视角下实测。 */
    private static int castFree(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = realPlayer(context.getSource());
        if (player == null) {
            fail(context.getSource(), "试炼命令只接存活的真实玩家");
            return 0;
        }
        if (!canTestCastCarrier(player)) {
            fail(context.getSource(), "主手不是测试法器且剑术槽 1 未绑定");
            return 0;
        }
        if (HoldRepeat.held(player.getUUID(), 0) || DaojueChargeSession.holding(player)) {
            fail(context.getSource(), "按住施法尚未松开，这次没有施法");
            return 0;
        }
        CastTiming timing = SkillUsePacket.offerOnce(player, 0);
        if (timing == null || !timing.accepted()) {
            fail(context.getSource(), timing != null && timing.lacksMana()
                    ? "法力不足，这次没有开始施法"
                    : "施法被现有流程拒绝，没有开始");
            return 0;
        }
        int tick = player.getServer().getTickCount();
        succeed(context.getSource(), "已开始无靶施法，tick " + tick);
        return 1;
    }

    private static boolean canTestCastCarrier(ServerPlayer player) {
        ItemStack mainHand = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (mainHand.getItem() == ModItems.test_staff.get()) {
            return true;
        }
        return !StaffItem.holds(mainHand) && PlayerBoundSkills.get(player, 0) != null;
    }

    private static int setKnockback(CommandContext<CommandSourceStack> context, boolean enabled)
            throws CommandSyntaxException {
        ServerPlayer player = creativeTester(context.getSource());
        if (player == null) {
            return 0;
        }
        TrainingDummyEntity target = ownTestingTarget(player);
        if (target == null) {
            fail(context.getSource(), "没有找到你自己已有的试炼傀儡，没有改动");
            return 0;
        }
        boolean changed = enabled ? target.beginKnockbackTesting() : target.endKnockbackTesting();
        if (!changed || target.knockbackTesting() != enabled) {
            fail(context.getSource(), enabled
                    ? "击退测试没有开启，傀儡仍保持原状"
                    : "击退测试没有关闭，傀儡仍保持原状");
            return 0;
        }
        succeed(context.getSource(), (enabled ? "已开启击退测试，原点 " : "已关闭击退测试并归位，原点 ")
                + formatPosition(target) + "，傀儡 UUID " + target.getUUID());
        return 1;
    }

    private static int resetKnockback(CommandContext<CommandSourceStack> context)
            throws CommandSyntaxException {
        ServerPlayer player = creativeTester(context.getSource());
        if (player == null) {
            return 0;
        }
        TrainingDummyEntity target = ownTestingTarget(player);
        if (target == null) {
            fail(context.getSource(), "没有找到你自己已有的试炼傀儡，没有复位");
            return 0;
        }
        if (!target.hasKnockbackOrigin() || !target.restoreKnockbackOrigin()) {
            fail(context.getSource(), "这个傀儡没有可用的击退原点，没有复位");
            return 0;
        }
        succeed(context.getSource(), "已把同一傀儡复位到 " + formatPosition(target)
                + "，UUID " + target.getUUID());
        return 1;
    }

    private static ServerPlayer realPlayer(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (player instanceof FakePlayer || !player.isAlive() || player.hasDisconnected() || player.isRemoved()) {
            return null;
        }
        return player;
    }

    @Nullable
    private static ServerPlayer creativeTester(CommandSourceStack source) throws CommandSyntaxException {
        if (!source.hasPermission(2)) {
            fail(source, "击退测试需要权限 2");
            return null;
        }
        ServerPlayer player = realPlayer(source);
        if (player == null) {
            fail(source, "击退测试只接存活的真实玩家");
            return null;
        }
        if (!player.isCreative()) {
            fail(source, "击退测试只能由创造模式使用");
            return null;
        }
        return player;
    }

    @Nullable
    private static TrainingDummyEntity ownTestingTarget(ServerPlayer player) {
        TrainingAimLock.Lock lock = TrainingAimLock.stored(player);
        if (lock != null && lock.matches(player) && player.server != null) {
            ServerLevel lockedLevel = player.server.getLevel(lock.dimension());
            Entity locked = lockedLevel == null ? null : lockedLevel.getEntity(lock.targetId());
            if (locked instanceof TrainingDummyEntity target && strictlyOwnedBy(player, target)) {
                return target;
            }
            return null;
        }
        return aimedOwnedTarget(player.serverLevel(), player);
    }

    private static boolean strictlyOwnedBy(ServerPlayer player, TrainingDummyEntity target) {
        return target != null && target.isAlive() && !target.isRemoved()
                && player.getUUID().equals(target.ownerId());
    }

    private static String formatPosition(TrainingDummyEntity target) {
        return String.format(java.util.Locale.ROOT, "%.3f %.3f %.3f",
                target.getX(), target.getY(), target.getZ());
    }

    private static Vec3 horizontalFacing(ServerPlayer player) {
        float yaw = player.getYRot();
        if (!Float.isFinite(yaw)) {
            return null;
        }
        float radians = yaw * ((float) Math.PI / 180.0F);
        double x = -Mth.sin(radians);
        double z = Mth.cos(radians);
        double length = Math.sqrt(x * x + z * z);
        if (!Double.isFinite(x) || !Double.isFinite(z) || !Double.isFinite(length) || length < 1.0E-4D) {
            return null;
        }
        return new Vec3(x / length, 0.0D, z / length);
    }

    private static int bindExisting(CommandContext<CommandSourceStack> context, ServerPlayer player,
                                    TrainingDummyEntity target) {
        try {
            player.lookAt(EntityAnchorArgument.Anchor.EYES, reusableCenter(target));
            if (!TrainingAimLock.bind(player, target)) {
                fail(context.getSource(), "准星锁定失败，现成傀儡未改动");
                return 0;
            }
        } catch (RuntimeException failure) {
            LOGGER.warn("裸 /shu test 复用现成傀儡锁定失败，玩家 {}", player.getUUID(), failure);
            fail(context.getSource(), "准星锁定失败，现成傀儡未改动");
            return 0;
        }
        succeed(context.getSource(), "复用试炼傀儡，UUID " + target.getUUID()
                + "，脚下" + formatCell(target.blockPosition()) + "，准星已锁定");
        return 1;
    }

    @Nullable
    private static TrainingDummyEntity aimedOwnedTarget(ServerLevel level, ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        if (!finite(eye) || !finite(look) || look.lengthSqr() < 1.0E-8D) {
            return null;
        }
        Vec3 reach = eye.add(look.scale(TrainingAimLock.MAXIMUM_DISTANCE));
        HitResult blockHit = level.clip(new net.minecraft.world.level.ClipContext(
                eye, reach, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, player));
        Vec3 limit = blockHit.getType() == HitResult.Type.MISS ? reach : blockHit.getLocation();
        AABB sweep = player.getBoundingBox().expandTowards(look.scale(TrainingAimLock.MAXIMUM_DISTANCE)).inflate(1.0D);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(level, player, eye, limit, sweep,
                candidate -> candidate != player && candidate.isPickable() && candidate.isAlive()
                        && !candidate.isSpectator());
        if (hit == null || !(hit.getEntity() instanceof TrainingDummyEntity target)) {
            return null;
        }
        if (!strictlyOwnedBy(player, target) || player.distanceTo(target) > TrainingAimLock.MAXIMUM_DISTANCE) {
            return null;
        }
        return target;
    }

    private static boolean ownedBy(ServerPlayer player, TrainingDummyEntity target) {
        return target != null && target.isAlive() && !target.isRemoved()
                && (target.ownerId() == null || player.getUUID().equals(target.ownerId()));
    }

    private static boolean lineOpen(ServerLevel level, Vec3 from, Vec3 destination, ServerPlayer player) {
        if (!finite(from) || !finite(destination)) {
            return false;
        }
        return level.clip(new net.minecraft.world.level.ClipContext(
                from, destination, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }

    private static Vec3 reusableCenter(TrainingDummyEntity target) {
        return target.getBoundingBox().getCenter();
    }

    private static boolean finite(Vec3 point) {
        return point != null && Double.isFinite(point.x) && Double.isFinite(point.y) && Double.isFinite(point.z);
    }

    private static TrainingDummyEntity admitTarget(ServerLevel level, BlockPos cell, TrainingDummyEntity target) {
        ForgeEventFactory.onFinalizeSpawn(target, level, level.getCurrentDifficultyAt(cell),
                MobSpawnType.COMMAND, null, null);
        if (target.isSpawnCancelled() || target.isRemoved() || !target.isAlive()) {
            releaseUnjoined(target);
            return null;
        }
        if (!level.addFreshEntity(target)) {
            releaseUnjoined(target);
            return null;
        }
        if (!target.isAddedToWorld() || target.isRemoved() || !target.isAlive()) {
            if (target.isAddedToWorld()) {
                target.discard();
            } else {
                releaseUnjoined(target);
            }
            return null;
        }
        return target;
    }

    private static void releaseUnjoined(TrainingDummyEntity target) {
        if (target != null && !target.isAddedToWorld()) {
            target.setRemoved(Entity.RemovalReason.DISCARDED);
        }
    }

    private static void removeAdmitted(TrainingDummyEntity target) {
        if (target == null) {
            return;
        }
        if (target.isAddedToWorld()) {
            target.discard();
            return;
        }
        releaseUnjoined(target);
    }

    private static TrainingDummyEntity findOwnTarget(ServerLevel level, BlockPos cell, ServerPlayer player) {
        AABB cellBox = new AABB(cell);
        TrainingDummyEntity found = null;
        for (TrainingDummyEntity candidate : level.getEntitiesOfClass(TrainingDummyEntity.class, cellBox.inflate(0.1D))) {
            if (!ownedBy(player, candidate)) {
                continue;
            }
            BlockPos feet = candidate.blockPosition();
            if (!feet.equals(cell)) {
                continue;
            }
            if (found != null) {
                return null;
            }
            found = candidate;
        }
        return found;
    }

    private static String occupationReason(ServerLevel level, BlockPos cell, AABB body, ServerPlayer player) {
        if (level.clip(new net.minecraft.world.level.ClipContext(
                player.getEyePosition(), Vec3.atCenterOf(cell),
                net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, player)).getType()
                != net.minecraft.world.phys.HitResult.Type.MISS) {
            return "到目标格的视线被挡住";
        }
        List<Entity> occupants = level.getEntities((Entity) null, body, entity -> entity.isAlive());
        if (occupants.isEmpty()) {
            return null;
        }
        Entity occupant = occupants.get(0);
        if (occupant instanceof TrainingDummyEntity) {
            return "目标格已有其他试炼傀儡";
        }
        return "目标位置被实体挡住";
    }

    private static boolean supportReusable(ServerLevel level, BlockPos supportCell) {
        return level.isLoaded(supportCell) && level.getBlockState(supportCell).is(Blocks.BEDROCK);
    }

    private static String supportRefusal(ServerLevel level, ServerPlayer player, BlockPos supportCell) {
        if (!level.isInWorldBounds(supportCell) || !level.getWorldBorder().isWithinBounds(supportCell)
                || !level.isLoaded(supportCell)) {
            return "支撑格超出世界、边界或尚未加载：" + formatCell(supportCell);
        }
        GameType gameType = player.gameMode.getGameModeForPlayer();
        if (!player.mayBuild() || player.isSpectator() || gameType.isBlockPlacingRestricted()
                || player.blockActionRestricted(level, supportCell, gameType)
                || !level.mayInteract(player, supportCell)) {
            return "没有在这里放置或替换方块的权限：" + formatCell(supportCell);
        }
        BlockState state = level.getBlockState(supportCell);
        if (state.isAir() || !state.getFluidState().isEmpty() || state.liquid()) {
            return "支撑格不是干燥完整方块：" + formatCell(supportCell);
        }
        if (state.hasBlockEntity() || level.getBlockEntity(supportCell) != null) {
            return "支撑格有方块实体，不能替换：" + formatCell(supportCell);
        }
        Block block = state.getBlock();
        if (block instanceof GameMasterBlock || state.getDestroySpeed(level, supportCell) < 0.0F) {
            return "支撑格不可替换：" + formatCell(supportCell);
        }
        BlockEvent.BreakEvent breakEvent = new BlockEvent.BreakEvent(level, supportCell, state, player);
        breakEvent.setExpToDrop(0);
        if (MinecraftForge.EVENT_BUS.post(breakEvent)) {
            return "支撑格的破坏被取消：" + formatCell(supportCell);
        }
        return null;
    }

    private static void rollbackSupport(boolean created, BlockSnapshot snapshot) {
        if (created) {
            restore(snapshot);
        }
    }

    private static void restore(BlockSnapshot snapshot) {
        if (snapshot != null) {
            snapshot.restore(true, false);
            BlockEntity blockEntity = snapshot.getLevel().getBlockEntity(snapshot.getPos());
            if (blockEntity != null && snapshot.getReplacedBlock().getBlock() != blockEntity.getBlockState().getBlock()) {
                blockEntity.setRemoved();
            }
        }
    }

    private static StaffSkills.Entry parseEntry(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String techniqueText = raw;
        String embryoText = ShuAttribute.NONE.getId();
        int separator = raw.indexOf('=');
        if (separator >= 0) {
            techniqueText = raw.substring(0, separator);
            embryoText = raw.substring(separator + 1);
            if (!StaffSkills.knownEmbryoId(embryoText) || embryoText.isEmpty()) {
                return null;
            }
        }
        String canonical = TechniqueIds.canonicalId(techniqueText);
        Technique technique = TechniqueManager.getById(canonical);
        if (technique == null || !TechniqueAccess.allowsPlayerUse(technique)) {
            return null;
        }
        ShuAttribute embryo = ShuAttribute.fromId(embryoText);
        if (!embryo.getId().equals(embryoText)) {
            return null;
        }
        return new StaffSkills.Entry(technique.getId(), embryo);
    }

    private static String assemblyRefusal(ServerPlayer player, List<StaffSkills.Entry> entries) {
        if (entries.size() > CHAIN_UPPER_BOUND) {
            return "超过测试法器 32 条上限。";
        }
        PlayerShuData learned = PlayerShuData.get(player);
        List<Technique> techniques = new ArrayList<>();
        int assemblyCost = 0;
        for (StaffSkills.Entry entry : entries) {
            Technique technique = TechniqueManager.getById(entry.techniqueId);
            if (technique == null || !TechniqueAccess.allowsPlayerUse(technique)) {
                return "条目不是可装配的注册术式。";
            }
            if (!learned.hasLearned(technique.getId()) || !learned.isUnlocked(technique)) {
                return "还没有学会或解锁：" + technique.getName() + "。";
            }
            techniques.add(technique);
            assemblyCost += technique.assemblyCost();
        }
        String mixed = com.bslx.XueXiMod.network.ChainAdmission.refusal(techniques);
        if (mixed != null) {
            return "无法装配：" + mixed + "。";
        }
        if (SwordMulticastGate.restrictsSwordChain(techniques)) {
            return "这条链超过剑术多重上限。";
        }
        int magicLevel = Math.max(1, learned.getMagicLevel());
        int capacity = 10 + (magicLevel - 1) * 5;
        boolean swordChain = false;
        for (Technique technique : techniques) {
            if (technique.getType() == TechniqueType.SWORD) {
                swordChain = true;
                break;
            }
        }
        if (swordChain) {
            int swordLevel = Math.max(1, learned.getSwordLevel());
            capacity = 10 + (swordLevel - 1) * 5;
        }
        if (assemblyCost > capacity) {
            return "超出当前装配容量 " + capacity + "。";
        }
        Skill skill = StaffSkills.skillFromEntries(entries);
        if (skill == null || !TechniqueAccess.skillAllowed(skill)) {
            return "整链不能装配。";
        }
        CaptureCarrierCheck checked = ActorCaptureCarrierGate.inspect(skill, true, true);
        if (checked.decision() == CaptureCarrierDecision.REFUSED) {
            return (checked.playerText().isBlank() ? ActorCaptureTexts.STRUCTURE : checked.playerText()) + "。";
        }
        if (checked.decision() == CaptureCarrierDecision.NOT_APPLICABLE) {
            for (Technique technique : techniques) {
                if (technique.getType() == TechniqueType.SWORD) {
                    ReleaseDefinition definition = ReleaseRegistry.get(technique.getId());
                    ChainCompatibility compatibility = definition == null
                            ? ChainCompatibility.ORDINARY : definition.chainCompatibility();
                    if (compatibility == ChainCompatibility.ORDINARY) {
                        return "剑术不能装入测试法器。";
                    }
                }
            }
        }
        return null;
    }

    private static String swordAssemblyRefusal(ServerPlayer player, List<StaffSkills.Entry> entries) {
        if (entries.size() > CHAIN_UPPER_BOUND) {
            return "超过测试剑槽 32 条上限。";
        }
        PlayerShuData learned = PlayerShuData.get(player);
        List<Technique> techniques = new ArrayList<>();
        int assemblyCost = 0;
        for (StaffSkills.Entry entry : entries) {
            Technique technique = TechniqueManager.getById(entry.techniqueId);
            if (technique == null || !TechniqueAccess.allowsPlayerUse(technique)) {
                return "条目不是可装配的注册术式。";
            }
            if (!learned.hasLearned(technique.getId()) || !learned.isUnlocked(technique)) {
                return "还没有学会或解锁：" + technique.getName() + "。";
            }
            techniques.add(technique);
            assemblyCost += technique.assemblyCost();
        }
        String mixed = com.bslx.XueXiMod.network.ChainAdmission.refusal(techniques);
        if (mixed != null) {
            return "无法装配：" + mixed + "。";
        }
        if (SwordMulticastGate.restrictsSwordChain(techniques)) {
            return "这条链超过剑术多重上限。";
        }
        int swordLevel = Math.max(1, learned.getSwordLevel());
        int capacity = 10 + (swordLevel - 1) * 5;
        if (assemblyCost > capacity) {
            return "超出当前剑术装配容量 " + capacity + "。";
        }
        Skill skill = StaffSkills.skillFromEntries(entries);
        if (skill == null || !TechniqueAccess.skillAllowed(skill)) {
            return "整链不能装配。";
        }
        CaptureCarrierCheck checked = ActorCaptureCarrierGate.inspect(skill, false, false);
        if (checked.decision() == CaptureCarrierDecision.REFUSED) {
            return (checked.playerText().isBlank() ? ActorCaptureTexts.STRUCTURE : checked.playerText()) + "。";
        }
        return null;
    }

    private static String formatCell(BlockPos cell) {
        return cell.getX() + " " + cell.getY() + " " + cell.getZ();
    }

    private static void succeed(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }

    private static void fail(CommandSourceStack source, String text) {
        source.sendFailure(Component.literal(text));
    }
}
