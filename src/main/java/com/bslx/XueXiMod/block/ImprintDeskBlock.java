package com.bslx.XueXiMod.block;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;

/**
 * 技法刻印桌
 * 原胚 + 已学术 → 术式
 */
public class ImprintDeskBlock extends Block implements EntityBlock {
    // v3 模型坐标。合并细小饰件，保留案下、侧枨上下及承盘中央的空隙。
    private static final VoxelShape DESK = Shapes.or(
            box(0, 10.5, 1, 16, 12.5, 15),
            // 翘头及内坡
            box(0, 12.5, 1, 1.125, 15.375, 15),
            box(14.875, 12.5, 1, 16, 15.375, 15),
            box(1.125, 12.5, 1, 1.875, 13.25, 15),
            box(14.125, 12.5, 1, 14.875, 13.25, 15),
            // 牙板、玉坠与侧枨
            box(1.5, 8.5, 2.25, 14.5, 10.5, 3.5),
            box(1.5, 8.5, 12.5, 14.5, 10.5, 13.75),
            box(1.75, 8.75, 3.5, 3.25, 10.5, 12.5),
            box(12.75, 8.75, 3.5, 14.25, 10.5, 12.5),
            box(7.125, 6.125, 2.25, 8.875, 8.5, 3.25),
            box(7.125, 6.125, 12.75, 8.875, 8.5, 13.75),
            box(2.375, 2.125, 5, 3.625, 3.125, 11),
            box(12.375, 2.125, 5, 13.625, 3.125, 11),
            // 四角榫肩、腿柱与马蹄足
            box(1.5, 7.375, 2.5, 4.5, 8.75, 5.375),
            box(11.5, 7.375, 2.5, 14.5, 8.75, 5.375),
            box(1.5, 7.375, 10.625, 4.5, 8.75, 13.5),
            box(11.5, 7.375, 10.625, 14.5, 8.75, 13.5),
            box(1.875, 1.25, 2.875, 4, 7.375, 5),
            box(12, 1.25, 2.875, 14.125, 7.375, 5),
            box(1.875, 1.25, 11, 4, 7.375, 13.125),
            box(12, 1.25, 11, 14.125, 7.375, 13.125),
            box(1.375, 0, 2.375, 4.25, 1.25, 5.125),
            box(11.75, 0, 2.375, 14.625, 1.25, 5.125),
            box(1.375, 0, 10.875, 4.25, 1.25, 13.625),
            box(11.75, 0, 10.875, 14.625, 1.25, 13.625),
            // 玉简、盘心和盘沿
            box(2.125, 12.5, 5, 4.375, 13.625, 11),
            box(11.625, 12.5, 5, 13.875, 13.625, 11),
            box(6.375, 12.5, 6.375, 9.625, 13, 9.625),
            box(5.5625, 12.5, 4.75, 10.4375, 13.5, 6.375),
            box(5.5625, 12.5, 9.625, 10.4375, 13.5, 11.25),
            box(4.75, 12.5, 6.375, 6.375, 13.375, 9.625),
            box(9.625, 12.5, 6.375, 11.25, 13.375, 9.625));

    public ImprintDeskBlock(Properties properties) {
        super(properties);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos blockPosition, CollisionContext context) {
        return DESK;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos blockPosition, CollisionContext context) {
        return DESK;
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos blockPosition) {
        return Shapes.empty();
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos blockPosition, BlockState state) {
        return new ImprintDeskBlockEntity(blockPosition, state);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos blockPosition,
                                  Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide()) {
            if (level.getBlockEntity(blockPosition) instanceof ImprintDeskBlockEntity) {
                ServerPlayer serverPlayer = (ServerPlayer) player;
                com.bslx.XueXiMod.network.ModNetwork.sendToPlayer(
                        serverPlayer,
                        new com.bslx.XueXiMod.network.ShuSyncPacket(
                                com.bslx.XueXiMod.player.PlayerShuData.get(serverPlayer)));
                NetworkHooks.openScreen(serverPlayer, new MenuProvider() {
                    @Override
                    public Component getDisplayName() {
                        return Component.translatable("block.xueximod.imprint_desk");
                    }

                    @Override
                    public @Nullable AbstractContainerMenu createMenu(
                            int containerId, net.minecraft.world.entity.player.Inventory playerInventory, Player player) {
                        return new com.bslx.XueXiMod.gui.ImprintDeskMenu(
                                containerId, playerInventory, blockPosition);
                    }
                }, blockPosition);
            }
        }
        return InteractionResult.SUCCESS;
    }
}
