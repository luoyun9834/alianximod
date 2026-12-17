package com.bslx.XueXiMod.client.umbrella;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.client.furnace.FurnaceBodyVisual;
import com.bslx.XueXiMod.item.ModItems;
import com.bslx.XueXiMod.item.StaffItem;
import com.bslx.XueXiMod.network.UmbrellaVisual;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, value = Dist.CLIENT)
public final class UmbrellaLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private UmbrellaLayer(PlayerRenderer renderer) {
        super(renderer);
    }

    @Mod.EventBusSubscriber(modid = XueXiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Registration {
        @SubscribeEvent
        public static void properties(FMLClientSetupEvent event) {
            event.enqueueWork(() -> {
                ResourceLocation predicate = ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "umbrella_open");
                for (var item : java.util.List.of(ModItems.basic_staff.get(), ModItems.test_staff.get())) {
                    ItemProperties.register(item, predicate, (stack, level, entity, seed) ->
                            entity instanceof AbstractClientPlayer player && player.getMainHandItem() == stack ? 1F : 0F);
                }
            });
        }

        @SubscribeEvent
        public static void layers(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                Object renderer = event.getSkin(skin);
                if (renderer instanceof PlayerRenderer player) player.addLayer(new UmbrellaLayer(player));
            }
        }
    }

    public static boolean replaces(LivingEntity entity, ItemStack stack, HumanoidArm arm) {
        return entity instanceof AbstractClientPlayer player && player.getMainArm() == arm
                && StaffItem.holds(stack) && UmbrellaPose.of(player) != null
                && UmbrellaModel.get(UmbrellaVisual.styleOf(stack)) != null;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                       float stride, float speed, float partial, float age, float yaw, float pitch) {
        if (!player.isAlive() || player.isSpectator() || player.isInvisible() || player.isSleeping()) return;
        UmbrellaPose state = UmbrellaPose.of(player);
        if (state == null) return;
        UmbrellaModel model = UmbrellaModel.get(state.style());
        if (model == null || FurnaceBodyVisual.hidesBody(player)) return;
        float open = state.open(partial);
        float handed = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        float sway = Mth.sin(stride * .68F) * speed;
        float reach = Mth.clamp((open * 9 - 2) / 5, 0, 1);
        float tilt = 23 + (player.isSprinting() ? 9 : 0) + 2 * sway;
        pose.pushPose();
        try {
            getParentModel().body.translateAndRotate(pose);
            // 玩家模型以肩部上方为原点，Blockbench 工程以脚底为原点，右方为正 X。
            pose.mulPose(Axis.ZP.rotationDegrees(180));
            pose.scale(1F / 16, 1F / 16, 1F / 16);
            float armor = player.getInventory().getArmor(2).isEmpty() ? 0 : 1.2F;
            var grip = state.grip(partial);
            pose.translate(handed * grip.x, grip.y, grip.z + armor * (1 - reach));
            pose.mulPose(Axis.ZP.rotationDegrees(handed * Mth.lerp(reach, -215, -10)));
            pose.mulPose(Axis.XP.rotationDegrees(tilt * reach));
            model.draw(pose, buffers, light, open, state.turn(partial),
                    12 * sway + 3 * Mth.sin(age * .19F), state.glow(partial));
        } finally {
            pose.popPose();
        }
    }

    /** 独立近景构图，避免头盔内壁和原版物品重装备造成的抽动。 */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void firstPerson(RenderHandEvent event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !StaffItem.holds(event.getItemStack())) return;
        Minecraft minecraft = Minecraft.getInstance();
        AbstractClientPlayer player = minecraft.player;
        if (player == null || player.isSpectator() || !StaffItem.holds(player.getMainHandItem())) return;
        UmbrellaPose state = UmbrellaPose.of(player);
        UmbrellaModel model = UmbrellaModel.get(UmbrellaVisual.styleOf(player.getMainHandItem()));
        if (state == null || model == null) return;
        if (!(minecraft.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) return;
        event.setCanceled(true);
        float partial = event.getPartialTick();
        float handed = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        float cast = state.cast(partial);
        float open = state.open(partial);
        float bob = .14F * Mth.sin((player.tickCount + partial) * .16F);
        float lower = 8 * (1 - open);
        float height = -5 + bob - lower;
        PoseStack pose = event.getPoseStack();
        if (!player.isInvisible()) {
            arm(event, renderer, player, handed, 8.2F, height, -14, 60);
            if (cast > .01F && player.getOffhandItem().isEmpty()) {
                arm(event, renderer, player, -handed, 6 + (1 - cast) * 3,
                        -3.7F - 10 * (1 - cast), -15.7F + state.glow(partial) * .48F, 69);
            }
        }
        pose.pushPose();
        try {
            pose.scale(1F / 16, 1F / 16, 1F / 16);
            pose.translate(handed * 8.2F, height, -14);
            pose.mulPose(Axis.ZP.rotationDegrees(-handed * 17));
            pose.mulPose(Axis.XP.rotationDegrees(15 + (player.isSprinting() ? 5 : 0)));
            model.draw(pose, event.getMultiBufferSource(), event.getPackedLight(), open,
                    state.turn(partial), bob * 32, state.glow(partial));
        } finally {
            pose.popPose();
        }
    }

    private static void arm(RenderHandEvent event, PlayerRenderer renderer, AbstractClientPlayer player,
                            float side, float offset, float height, float depth, float pitch) {
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        try {
            pose.translate(side * offset / 16, height / 16, depth / 16);
            pose.mulPose(Axis.YP.rotationDegrees(side * 16));
            pose.mulPose(Axis.XP.rotationDegrees(180 - pitch));
            pose.mulPose(Axis.ZP.rotationDegrees(180));
            pose.translate(side * 6 / 16, -.75F, 0);
            if (side > 0) renderer.renderRightHand(pose, event.getMultiBufferSource(), event.getPackedLight(), player);
            else renderer.renderLeftHand(pose, event.getMultiBufferSource(), event.getPackedLight(), player);
        } finally {
            pose.popPose();
        }
    }
}
