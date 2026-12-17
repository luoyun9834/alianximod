package com.bslx.XueXiMod.worldinteraction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 护脉只做减法。清单失效时拒绝全部候选，不能退回无过滤破坏。
 */
@Mod.EventBusSubscriber(modid = "xueximod", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MineralGuard {
    public static final ResourceLocation WALL = new ResourceLocation("xueximod", "break_wall");
    public static final ResourceLocation PROTECTED = new ResourceLocation("xueximod", "ore_protected");
    private static volatile boolean listsReady;

    private MineralGuard() {
    }

    public static boolean admits(ServerLevel level, ServerPlayer owner, BlockPos pos, BlockState state,
                                 MetalEarthRules.PreserveIntent intent) {
        if (level == null || owner == null || pos == null || state == null) {
            return false;
        }
        MetalEarthRules.PreserveIntent frozen = intent == null ? MetalEarthRules.PreserveIntent.UNKNOWN : intent;
        if (!MetalEarthRules.guardFilters(frozen)) {
            return true;
        }
        boolean permitted = WorldRules.allows(level, WorldRules.Flag.ORE_GUARD) && listsReady && level.isLoaded(pos);
        BlockState current = permitted ? level.getBlockState(pos) : null;
        boolean same = current != null && current.getBlock() == state.getBlock();
        boolean structural = same && !current.isAir() && current.getFluidState().isEmpty()
                && !current.hasBlockEntity() && level.getBlockEntity(pos) == null;
        ResourceLocation id = structural ? ForgeRegistries.BLOCKS.getKey(current.getBlock()) : null;
        boolean known = id != null && ("minecraft".equals(id.getNamespace()) || "xueximod".equals(id.getNamespace()));
        TagKey<Block> wall = TagKey.create(Registries.BLOCK, WALL);
        TagKey<Block> ore = TagKey.create(Registries.BLOCK, PROTECTED);
        MetalEarthRules.Material material = MetalEarthRules.Material.UNKNOWN;
        if (structural && known && current.is(ore)) {
            material = MetalEarthRules.Material.ORE;
        } else if (structural && known && current.is(wall)) {
            material = MetalEarthRules.Material.WALL;
        } else if (current != null && current.hasBlockEntity()) {
            material = MetalEarthRules.Material.BLOCK_ENTITY;
        } else if (current != null && !current.getFluidState().isEmpty()) {
            material = MetalEarthRules.Material.FLUID;
        }
        return MetalEarthRules.guardAdmit(frozen, permitted && structural, material);
    }

    @SubscribeEvent
    public static void onTags(TagsUpdatedEvent event) {
        boolean serverLoad = event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD;
        boolean empty = false;
        if (serverLoad) {
            boolean wallEmpty = ForgeRegistries.BLOCKS.tags()
                    .getTag(TagKey.create(Registries.BLOCK, WALL)).isEmpty();
            boolean protectedEmpty = ForgeRegistries.BLOCKS.tags()
                    .getTag(TagKey.create(Registries.BLOCK, PROTECTED)).isEmpty();
            empty = MetalEarthRules.tagTableEmpty(wallEmpty, protectedEmpty);
        }
        listsReady = MetalEarthRules.acceptServerTags(serverLoad, empty, listsReady);
    }

    public static void setListsReadyForTest(boolean ready) {
        listsReady = ready;
    }


}
