package com.bslx.XueXiMod.client.peach;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import com.bslx.XueXiMod.animation.core.Pose;
import com.bslx.XueXiMod.animation.core.math.OpenMatrix4f;
import com.bslx.XueXiMod.client.action.mesh.MeshRenderView;
import com.bslx.XueXiMod.client.action.mesh.PartVisibility;
import com.bslx.XueXiMod.client.action.mesh.PlayerMeshKind;
import com.bslx.XueXiMod.client.action.mesh.PlayerMeshPart;
import com.bslx.XueXiMod.client.action.mesh.PlayerSkinMesh;
import com.bslx.XueXiMod.client.action.mesh.SkinLease;
import com.bslx.XueXiMod.client.action.mesh.SkinPalette;
import com.bslx.XueXiMod.client.action.mesh.SkinWorkspacePool;
import com.bslx.XueXiMod.client.action.skinned.HandFrameCalibration;
import com.bslx.XueXiMod.client.action.skinned.ImmutableSkinFrame;
import com.bslx.XueXiMod.client.action.skinned.PoseStackCornerSink;
import com.bslx.XueXiMod.client.action.skinned.RenderPlan;
import com.bslx.XueXiMod.client.action.skinned.SkinAssets;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutMatrices;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.NodeData;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.PoseFrame;

import com.bslx.XueXiMod.client.playeranim.PlayerAnimClient;
import com.bslx.XueXiMod.client.playeranim.PlayerAnimFpProjection;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.level.block.Blocks;

/**
 * 灼灼桃花的真手、真剑、护手和挥空回声。
 * 本机第一人称按四式运行轨接管；第三人称抚剑窗仍只用原 3.50 秒姿态。
 */
public final class PeachZhuozhuoStroke {
    private static final float STROKE_SECONDS = 3.5F;
    private static final long SAMPLE_NANOS = 30_000_000L;
    private static final int SAMPLE_LIMIT = 8;
    private static final float FAST_SWING = 0.18F;
    private static final String GUARD = "7eae8ce2-c366-3164-741f-ea5df8543352";
    private static final ThreadLocal<Matrix4f> PROJECTION = new ThreadLocal<>();
    private static final String[] LIVE = {
            "f76604f1-515c-d9fa-09db-260006b48557",
            "f8cfe9d1-37e6-5825-64de-e3f2e1a61ccc",
            "eec7af4e-44cb-0d07-dcaa-e530c3aebacf"
    };

    private static final Map<UUID, Enchantment> ENCHANTMENTS = new ConcurrentHashMap<>();
    private static final Map<UUID, SwingTrail> TRAILS = new ConcurrentHashMap<>();
    private static final ThreadLocal<Mount> MOUNT = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> ARMS_DRAWN = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final ThreadLocal<ItemStack> HELD_MAIN = new ThreadLocal<>();

    private PeachZhuozhuoStroke() {
    }

    /** 客户端整合入口。传 false 只移除该玩家的附魔和拖尾。 */
    public static void setEnchantment(UUID playerId, boolean active, long startedAtTick) {
        if (playerId == null) {
            return;
        }
        if (!active) {
            ENCHANTMENTS.remove(playerId);
            TRAILS.remove(playerId);
            return;
        }
        ENCHANTMENTS.put(playerId, new Enchantment(startedAtTick));
    }

    public static void reset() {
        ENCHANTMENTS.clear();
        TRAILS.clear();
        MOUNT.remove();
        ARMS_DRAWN.set(Boolean.FALSE);
        HELD_MAIN.remove();
        PeachFirstPersonAction.reset();
    }

    public static boolean activeFor(Player player) {
        return player != null && ENCHANTMENTS.containsKey(player.getUUID());
    }

    public static float strokeLength() {
        return STROKE_SECONDS;
    }

    /** 普通第三人称没有其他动作时，也由桃花窗口单独打开分段蒙皮。 */
    public static boolean wantsSkinnedBody(Player player, float partialTick) {
        return strokeWindow(player, partialTick) && !PlayerAnimClient.driving(player)
                && PeachZhuozhuoRig.canPose(player.getMainArm() == HumanoidArm.LEFT);
    }

    public static void poseThirdPerson(PlayerModel<?> model, Player player, float partialTick) {
        if (model == null || player == null || !strokeWindow(player, partialTick)
                || PlayerAnimClient.driving(player)) {
            return;
        }
        if (wantsSkinnedBody(player, partialTick) && skinReady(player)) {
            return;
        }
        boolean leftHand = player.getMainArm() == HumanoidArm.LEFT;
        PoseFrame frame = frame(player, false, leftHand, partialTick);
        if (frame == null) {
            return;
        }
        write(leftHand ? model.leftArm : model.rightArm, rigid(frame.arm()));
        write(leftHand ? model.rightArm : model.leftArm, rigid(frame.offArm()));
        copySleeve(model, leftHand);
    }

    public static void poseSkinned(Player player, Pose pose, float partialTick, boolean firstPerson) {
        if (player == null || pose == null || !strokeWindow(player, partialTick)
                || PlayerAnimClient.driving(player)) {
            return;
        }
        boolean leftHand = player.getMainArm() == HumanoidArm.LEFT;
        PoseFrame frame = frame(player, firstPerson, leftHand, partialTick);
        if (frame != null) {
            if (firstPerson) {
                PeachZhuozhuoRig.poseFirstPerson(pose, leftHand, frame);
            } else {
                PeachZhuozhuoRig.pose(pose, leftHand, frame);
            }
        }
    }

    public static void poseSkinned(Player player, Pose pose, float partialTick) {
        poseSkinned(player, pose, partialTick, false);
    }

    public static void beginHandBatch() {
        ARMS_DRAWN.set(Boolean.FALSE);
    }

    /** 原版手部渲染器本帧选中的主手。引用相等时才是这次持物，不是库存里刚换上的另一把。 */
    public static void rememberHeldMain(ItemStack stack) {
        HELD_MAIN.set(stack);
    }

    public static boolean armsDrawnThisBatch() {
        return Boolean.TRUE.equals(ARMS_DRAWN.get());
    }

    public static boolean drawFirstPerson(ItemInHandRenderer renderer, Player player, float partialTick,
                                          InteractionHand hand, ItemStack stack, PoseStack pose,
                                          MultiBufferSource buffers, int packedLight) {
        if (renderer == null || player == null || hand == null || pose == null) {
            return false;
        }
        PeachFirstPersonAction.View action = PeachFirstPersonAction.view(player, partialTick);
        boolean leftHand = player.getMainArm() == HumanoidArm.LEFT;
        PeachZhuozhuoFpMath.Frame modern = modernFrame(action, leftHand);
        if (hand != InteractionHand.MAIN_HAND) {
            return modern != null && !PlayerAnimClient.driving(player);
        }
        if (modern != null && !PlayerAnimClient.driving(player)) {
            if (armsDrawnThisBatch()) {
                return true;
            }
            if (!ownsMainSword(renderer, player, hand, stack)) {
                return false;
            }
            if (drawTrack(renderer, player, partialTick, leftHand, action.form(), modern, stack, pose, buffers,
                    packedLight)) {
                return true;
            }
        }
        if (action.form() != PeachFirstPersonAction.Form.STROKE
                || !ownsMainSword(renderer, player, hand, stack) || !strokeWindow(player, partialTick)
                || PlayerAnimClient.driving(player)) {
            return false;
        }
        if (armsDrawnThisBatch()) {
            return true;
        }
        PoseFrame frame = frame(player, true, leftHand, partialTick);
        if (frame == null) {
            return false;
        }
        pose.pushPose();
        boolean drawn = false;
        boolean openedHere = false;
        try {
            if (!drawFirstArms(player, leftHand, partialTick, pose, buffers, packedLight)) {
                if (!(player instanceof AbstractClientPlayer clientPlayer)
                        || !PeachZhuozhuoNativeArms.draw(clientPlayer, leftHand, frame, pose, buffers, packedLight)) {
                    return false;
                }
            }
            applyFirstPersonItem(pose, frame.item());
            Mount existing = MOUNT.get();
            ItemDisplayContext shown = display(leftHand, true);
            if (existing == null || existing.stack != stack || existing.context != shown) {
                pushMount(player, stack, shown, leftHand, true, partialTick);
                openedHere = MOUNT.get() != null;
            }
            renderer.renderItem(player, stack, display(leftHand, true), leftHand, pose, buffers, packedLight);
            ARMS_DRAWN.set(Boolean.TRUE);
            drawn = true;
            return drawn;
        } finally {
            if (!drawn && openedHere) {
                endItem();
            }
            pose.popPose();
        }
    }

    /** 旧抚剑真剑画出来才返回 true。新轨道正在驱动时让给原版持物层。 */
    public static boolean drawThirdSword(ItemInHandRenderer renderer, Player player, ItemStack stack, HumanoidArm arm,
                                     PoseStack pose, MultiBufferSource buffers, int packedLight, float partialTick) {
        if (renderer == null || player == null || pose == null || arm != player.getMainArm()
                || !strokeWindow(player, partialTick) || PlayerAnimClient.driving(player)) {
            return false;
        }
        boolean leftHand = arm == HumanoidArm.LEFT;
        PoseFrame frame = frame(player, false, leftHand, partialTick);
        if (frame == null) {
            return false;
        }
        pose.pushPose();
        try {
            SpaceCutMatrices.apply(pose, PeachZhuozhuoRig.rows(frame.item(), false));
            pushMount(player, stack, display(leftHand, false), leftHand, false, partialTick);
            renderer.renderItem(player, stack, display(leftHand, false), leftHand, pose, buffers, packedLight);
            return true;
        } finally {
            endItem();
            pose.popPose();
        }
    }

    public static boolean strokeWindow(Player player, float partialTick) {
        return activeFor(player) && seconds(player, partialTick) < STROKE_SECONDS;
    }

    public static long enchantmentStart(Player player) {
        Enchantment enchantment = player == null ? null : ENCHANTMENTS.get(player.getUUID());
        return enchantment == null ? Long.MIN_VALUE : enchantment.startedAtTick;
    }

    /**
     * 本机第一人称当前应播放的动作。挥空返回 SWING，调用方继续走原版挥剑。
     */
    public static PeachFirstPersonAction.Form firstPersonForm(Player player, float partialTick) {
        return PeachFirstPersonAction.sample(player, partialTick);
    }

    /** 世界花瓣阶段调用。参数是 V·T(−camera)，本方法提交绝对世界样本。 */
    public static void drawWorld(PoseStack view, MultiBufferSource buffers, int packedLight) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || view == null || buffers == null) {
            return;
        }
        long now = System.nanoTime();
        for (SwingTrail trail : TRAILS.values()) {
            trail.draw(view, buffers, packedLight, now);
        }
    }

    /** ItemRenderer 已应用 display、尚未居中时调用。这里只画护手和游瓣，不重画剑。 */
    public static void beforeItemCenter(ItemStack stack, ItemDisplayContext context, PoseStack pose,
                                        MultiBufferSource buffers, int packedLight) {
        Mount mount = MOUNT.get();
        if (mount == null || pose == null || buffers == null || mount.pushed || stack != mount.stack
                || context != mount.context) {
            return;
        }
        mount.pushed = true;
        mount.display = copy(pose.last().pose());
        drawMounted(mount, pose, buffers, packedLight);
    }

    /** 原版物品顶点提交之后，用同一最终 display 矩阵采样真实游瓣。 */
    public static void afterItem(ItemStack stack, ItemDisplayContext context, PoseStack pose) {
        Mount mount = MOUNT.get();
        if (mount == null || pose == null || !mount.pushed || stack != mount.stack || context != mount.context
                || mount.stroking) {
            return;
        }
        noteSwing(mount);
    }

    public static void beginItem(Player player, ItemStack stack, ItemDisplayContext context,
                                 boolean leftHand, float partialTick) {
        if (!eligible(player, stack, context) || !selectedMainHand(player, stack, context)) {
            MOUNT.remove();
            return;
        }
        MOUNT.set(new Mount(player, stack, context, context.firstPerson(), leftHand, partialTick,
                strokeWindow(player, partialTick)));
    }

    public static void endItem() {
        MOUNT.remove();
    }

    private static void pushMount(Player player, ItemStack stack, ItemDisplayContext context, boolean leftHand,
                                  boolean firstPerson, float partialTick) {
        if (!eligible(player, stack, context) || !selectedMainHand(player, stack, context)) {
            MOUNT.remove();
            return;
        }
        MOUNT.set(new Mount(player, stack, context, firstPerson, leftHand, partialTick,
                strokeWindow(player, partialTick)));
    }

    private static PeachZhuozhuoFpMath.Frame modernFrame(PeachFirstPersonAction.View action, boolean leftHand) {
        String clip = PeachFirstPersonAction.clipName(action.form());
        if (clip == null) {
            return null;
        }
        return PeachZhuozhuoFpTrack.sample(clip, leftHand, action.seconds());
    }

    private static boolean drawTrack(ItemInHandRenderer renderer, Player player, float partialTick, boolean leftHand,
                                     PeachFirstPersonAction.Form form, PeachZhuozhuoFpMath.Frame frame,
                                     ItemStack stack, PoseStack pose, MultiBufferSource buffers, int packedLight) {
        if (!(player instanceof AbstractClientPlayer clientPlayer)) {
            return false;
        }
        pose.pushPose();
        boolean drawn = false;
        boolean mounted = false;
        try {
            if (!PeachZhuozhuoFpArms.draw(clientPlayer, leftHand, frame, pose, buffers, packedLight)) {
                return false;
            }
            applyPixelMatrix(pose, frame.item);
            ItemDisplayContext shown = display(leftHand, true);
            MOUNT.set(new Mount(player, stack, shown, true, leftHand, partialTick,
                    form == PeachFirstPersonAction.Form.STROKE, true));
            mounted = true;
            renderer.renderItem(player, stack, shown, leftHand, pose, buffers, packedLight);
            ARMS_DRAWN.set(Boolean.TRUE);
            drawn = true;
            return true;
        } finally {
            if (mounted && !drawn) {
                endItem();
            }
            pose.popPose();
        }
    }

    private static Matrix4f trackArt(Mount mount, PeachZhuozhuoPackage pack) {
        float[] bind = PeachZhuozhuoFpTrack.artBind(mount.leftHand);
        if (bind == null || mount.display == null) {
            return null;
        }
        return new Matrix4f(mount.display).mul(pixelMatrix(bind)).mul(socketArtToItem(pack));
    }

    private static Matrix4f legacyArt(Mount mount, PeachZhuozhuoPackage pack) {
        if (firstPersonCentered(mount)) {
            return PeachZhuozhuoItemSpace.firstPersonArt(mount.display, socketArtToItem(pack));
        }
        return PeachZhuozhuoItemSpace.thirdPersonArt(mount.display, socketArtToItem(pack),
                mount.leftHand && mount.stroking);
    }

    /** 第一人称通道、本机相机玩家和桃花锚定同时成立时，插座直接乘居中 display。 */
    private static boolean firstPersonCentered(Mount mount) {
        Minecraft minecraft = Minecraft.getInstance();
        return dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode.isFirstPersonPass()
                && minecraft != null
                && mount.player == minecraft.player
                && mount.player == minecraft.getCameraEntity()
                && PlayerAnimClient.fpAnchorFor(mount.player);
    }

    private static Matrix4f pixelMatrix(float[] pixels) {
        float block = 1.0F / 16.0F;
        return new Matrix4f(
                pixels[0], pixels[4], pixels[8], 0.0F,
                pixels[1], pixels[5], pixels[9], 0.0F,
                pixels[2], pixels[6], pixels[10], 0.0F,
                pixels[3] * block, pixels[7] * block, pixels[11] * block, 1.0F);
    }

    private static void applyPixelMatrix(PoseStack pose, float[] pixels) {
        Matrix4f placed = pixelMatrix(pixels);
        Matrix3f normal = new Matrix3f();
        placed.normal(normal);
        pose.last().pose().set(placed);
        pose.last().normal().set(normal);
    }

    private static boolean drawFirstArms(Player player, boolean leftHand, float partialTick, PoseStack pose,
                                         MultiBufferSource buffers, int packedLight) {
        if (!(player instanceof AbstractClientPlayer clientPlayer)) {
            return false;
        }
        SkinAssets.recheckRegistry();
        SkinAssets assets = SkinAssets.current();
        PlayerMeshKind kind = "slim".equals(clientPlayer.getModelName()) ? PlayerMeshKind.SLIM : PlayerMeshKind.NORMAL;
        if (assets == null || !assets.usable(kind) || !assets.matches(PeachZhuozhuoRig.armature())) {
            return false;
        }
        PlayerSkinMesh mesh = assets.mesh(kind);
        if (HandFrameCalibration.supportDiagnostic(mesh, kind) != null) {
            return false;
        }
        OpenMatrix4f view = HandFrameCalibration.handFrame(kind, !leftHand, 0.0F);
        if (view == null) {
            return false;
        }
        Pose joints = new Pose();
        poseSkinned(player, joints, partialTick, true);
        SkinPalette palette;
        ImmutableSkinFrame frame;
        try {
            palette = SkinPalette.prepare(PeachZhuozhuoRig.armature(), joints);
            RenderPlan plan = RenderPlan.of(RenderPlan.Mode.SKINNED, player.getUUID(), player.getId(),
                    RenderPlan.Perspective.FIRST_PERSON, leftHand ? RenderPlan.Hand.LEFT : RenderPlan.Hand.RIGHT,
                    kind, assets.resourceGeneration(), "peach-stroke");
            frame = ImmutableSkinFrame.capture(plan, mesh, palette, new OpenMatrix4f(), view,
                    ImmutableSkinFrame.Clock.of("peach-stroke", 0L, seconds(player, partialTick),
                            seconds(player, partialTick) / STROKE_SECONDS, 0));
        } catch (RuntimeException failure) {
            return false;
        }
        PartVisibility visibility = PartVisibility.noneShown()
                .with(leftHand ? PlayerMeshPart.LEFT_ARM : PlayerMeshPart.RIGHT_ARM, true)
                .with(leftHand ? PlayerMeshPart.RIGHT_ARM : PlayerMeshPart.LEFT_ARM, true);
        if (clientPlayer.isModelPartShown(leftHand ? PlayerModelPart.LEFT_SLEEVE : PlayerModelPart.RIGHT_SLEEVE)) {
            visibility = visibility.with(leftHand ? PlayerMeshPart.LEFT_SLEEVE : PlayerMeshPart.RIGHT_SLEEVE, true);
        }
        if (clientPlayer.isModelPartShown(leftHand ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE)) {
            visibility = visibility.with(leftHand ? PlayerMeshPart.RIGHT_SLEEVE : PlayerMeshPart.LEFT_SLEEVE, true);
        }
        SkinLease lease = SkinWorkspacePool.currentThread().open(mesh);
        try {
            MeshRenderView.emit(mesh, palette, lease, visibility, frame.copyMeshPlacement(), packedLight,
                    OverlayTexture.NO_OVERLAY, new PoseStackCornerSink(pose,
                            buffers.getBuffer(RenderType.entityTranslucent(clientPlayer.getSkinTextureLocation())),
                            1.0F, 1.0F, 1.0F, 1.0F));
            return true;
        } finally {
            lease.close();
        }
    }

    private static boolean skinReady(Player player) {
        if (!(player instanceof AbstractClientPlayer clientPlayer)) {
            return false;
        }
        SkinAssets.recheckRegistry();
        SkinAssets assets = SkinAssets.current();
        PlayerMeshKind kind = "slim".equals(clientPlayer.getModelName())
                ? PlayerMeshKind.SLIM : PlayerMeshKind.NORMAL;
        return assets != null && assets.usable(kind) && assets.matches(PeachZhuozhuoRig.armature());
    }

    private static void drawMounted(Mount mount, PoseStack pose, MultiBufferSource buffers, int packedLight) {
        PeachZhuozhuoMesh mesh = PeachZhuozhuoMesh.current();
        PeachZhuozhuoPackage pack = PeachZhuozhuoPackage.current();
        if (mesh == null || pack == null || mount.display == null) {
            return;
        }
        float elapsed = seconds(mount.player, mount.partialTick);
        Matrix4f art = mount.fpTrack ? trackArt(mount, pack) : legacyArt(mount, pack);
        if (art == null) {
            return;
        }
        Matrix4f guard = new Matrix4f(art).mul(pivot(pack, GUARD));
        pose.pushPose();
        try {
            pose.last().pose().set(guard);
            pose.last().normal().set(normalOf(guard));
            mesh.drawNodeLocal(pose, buffers, packedLight, GUARD, mount.stroking
                    ? PeachZhuozhuoNodePose.clip(pack, "enchant_stroke", elapsed) : pack.restPose());
            for (int index = 0; index < LIVE.length; index++) {
                Matrix4f placed = new Matrix4f(art).mul(orbit(pack, index, elapsed));
                pose.pushPose();
                pose.last().pose().set(placed);
                pose.last().normal().set(normalOf(placed));
                mesh.drawNodeLocal(pose, buffers, packedLight, LIVE[index], pack.restPose());
                pose.popPose();
                mount.live[index] = placed;
            }
        } finally {
            pose.popPose();
        }
    }

    private static void noteSwing(Mount mount) {
        Player player = mount.player;
        SwingTrail trail = TRAILS.computeIfAbsent(player.getUUID(), ignored -> new SwingTrail());
        float swing = player.getAttackAnim(mount.partialTick);
        boolean mainSwing = player.swinging && player.swingingArm == InteractionHand.MAIN_HAND;
        boolean driven = PlayerAnimClient.driving(player);
        boolean sampling = driven ? PlayerAnimClient.inPeachSwingSnap(player) : mainSwing && swing >= FAST_SWING;
        if (driven) {
            if (!sampling) {
                trail.stop();
                trail.lastSwing = swing;
                return;
            }
        } else {
            if (!mainSwing || swing < FAST_SWING || swing + 0.001F < trail.lastSwing) {
                trail.stop();
            }
            if (!sampling) {
                trail.lastSwing = swing;
                return;
            }
        }
        Matrix4f[] petals = new Matrix4f[LIVE.length];
        boolean complete = true;
        for (int index = 0; index < LIVE.length; index++) {
            petals[index] = worldOf(mount.live[index]);
            complete &= petals[index] != null;
        }
        if (complete && trail.accept(petals, System.nanoTime())) {
            trail.lastSwing = swing;
        }
    }

    /**
     * 持物栈已经含相对相机的位移和朝向。当帧相机只补回世界，不再乘实体根。
     * 旋转取本帧 {@code RenderSystem} 的逆视图，不使用上一帧世界阶段记下的矩阵。
     */
    private static Matrix4f worldOf(Matrix4f local) {
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        if (local == null || camera == null) {
            return null;
        }
        Matrix4f inverseRotation = new Matrix4f().set(new Matrix3f(RenderSystem.getInverseViewRotationMatrix()));
        var position = camera.getPosition();
        return new Matrix4f()
                .translation((float) position.x, (float) position.y, (float) position.z)
                .mul(inverseRotation)
                .mul(local);
    }

    private static Matrix4f orbit(PeachZhuozhuoPackage pack, int index, float elapsed) {
        NodeData node = pack.node(LIVE[index]);
        float[] origin = node == null || node.origin() == null ? new float[] {0.0F, 0.0F, 0.0F} : node.origin();
        float phase = 2.7F * elapsed + 2.21F * index;
        float[] blade = {0.0F, -0.242F, 0.9703F};
        float[] edge = {0.0F, 0.9703F, 0.242F};
        float[] normal = {-1.0F, 0.0F, 0.0F};
        float north = 1.6498F * Mth.cos(phase);
        float east = 2.745F * Mth.sin(phase);
        float binormal = 0.69F * Mth.sin(0.84F * phase);
        Matrix4f local = new Matrix4f().translation(
                (origin[0] + normal[0] * north + edge[0] * east + blade[0] * binormal) / 16.0F,
                (origin[1] + normal[1] * north + edge[1] * east + blade[1] * binormal) / 16.0F,
                (origin[2] + normal[2] * north + edge[2] * east + blade[2] * binormal) / 16.0F);
        local.rotateZ(Mth.DEG_TO_RAD * 58.0F * Mth.sin(0.9F * phase));
        local.rotateY(Mth.DEG_TO_RAD * (26.0F * Mth.cos(phase) + 14.0F * index));
        local.rotateX(Mth.DEG_TO_RAD * 18.0F * Mth.sin(phase));
        return local;
    }

    /** 行主序 4×4。平移在 m30/m31/m32，并换成格；3×3 不转置。 */
    private static Matrix4f socketArtToItem(PeachZhuozhuoPackage pack) {
        float[] row = pack.socketArtToCenteredItemPx();
        float block = 1.0F / 16.0F;
        return new Matrix4f()
                .m00(row[0]).m10(row[1]).m20(row[2]).m30(row[3] * block)
                .m01(row[4]).m11(row[5]).m21(row[6]).m31(row[7] * block)
                .m02(row[8]).m12(row[9]).m22(row[10]).m32(row[11] * block)
                .m03(row[12]).m13(row[13]).m23(row[14]).m33(row[15]);
    }

    /** drawNodeLocal 不再乘节点枢轴，护手原点只在这里乘一次。 */
    private static Matrix4f pivot(PeachZhuozhuoPackage pack, String nodeId) {
        NodeData node = pack.node(nodeId);
        float[] origin = node == null || node.origin() == null ? new float[] {0.0F, 0.0F, 0.0F} : node.origin();
        return new Matrix4f().translation(origin[0] / 16.0F, origin[1] / 16.0F, origin[2] / 16.0F);
    }

    private static PoseFrame frame(Player player, boolean firstPerson, boolean leftHand, float partialTick) {
        PeachZhuozhuoPackage pack = PeachZhuozhuoPackage.current();
        if (pack == null) {
            return null;
        }
        PoseFrame[] frames = pack.pose((firstPerson ? "firstperson_" : "thirdperson_")
                + (leftHand ? "lefthand" : "righthand"));
        if (frames.length == 0) {
            return null;
        }
        float elapsed = Math.min(STROKE_SECONDS, seconds(player, partialTick));
        int upper = 0;
        while (upper < frames.length && frames[upper].time() < elapsed) {
            upper++;
        }
        if (upper <= 0) {
            return frames[0];
        }
        if (upper >= frames.length) {
            return frames[frames.length - 1];
        }
        PoseFrame before = frames[upper - 1];
        PoseFrame after = frames[upper];
        float span = after.time() - before.time();
        return blend(before, after, span <= 1.0E-5F ? 0.0F : (elapsed - before.time()) / span);
    }

    private static PoseFrame blend(PoseFrame before, PoseFrame after, float weight) {
        return new PoseFrame(Mth.lerp(weight, before.time(), after.time()),
                blendRows(before.arm(), after.arm(), weight),
                blendRows(before.forearm(), after.forearm(), weight),
                blendRows(before.hand(), after.hand(), weight),
                blendRows(before.offArm(), after.offArm(), weight),
                blendRows(before.offForearm(), after.offForearm(), weight),
                blendRows(before.item(), after.item(), weight));
    }

    private static float[] blendRows(float[] before, float[] after, float weight) {
        Matrix4f start = matrix(before);
        Matrix4f end = matrix(after);
        VectorScale left = VectorScale.of(start);
        VectorScale right = VectorScale.of(end);
        Quaternionf rotation = new Quaternionf(left.rotation).slerp(right.rotation, weight);
        Matrix4f mixed = new Matrix4f().translation(
                Mth.lerp(weight, left.x, right.x),
                Mth.lerp(weight, left.y, right.y),
                Mth.lerp(weight, left.z, right.z))
                .rotate(rotation)
                .scale(
                        Mth.lerp(weight, left.scaleX, right.scaleX),
                        Mth.lerp(weight, left.scaleY, right.scaleY),
                        Mth.lerp(weight, left.scaleZ, right.scaleZ));
        return rows(mixed);
    }

    private static void write(ModelPart part, OpenMatrix4f local) {
        if (part == null || local == null) {
            return;
        }
        Quaternionf rotation = local.toQuaternion();
        org.joml.Vector3f euler = rotation.getEulerAnglesZYX(new org.joml.Vector3f());
        part.setPos(local.m30 * 16.0F, local.m31 * 16.0F, local.m32 * 16.0F);
        part.xRot = euler.x;
        part.yRot = euler.y;
        part.zRot = euler.z;
    }

    private static void copySleeve(PlayerModel<?> model, boolean leftHand) {
        ModelPart arm = leftHand ? model.leftArm : model.rightArm;
        ModelPart sleeve = leftHand ? model.leftSleeve : model.rightSleeve;
        ModelPart offArm = leftHand ? model.rightArm : model.leftArm;
        ModelPart offSleeve = leftHand ? model.rightSleeve : model.leftSleeve;
        if (arm != null && sleeve != null) {
            sleeve.copyFrom(arm);
        }
        if (offArm != null && offSleeve != null) {
            offSleeve.copyFrom(offArm);
        }
    }

    private static OpenMatrix4f rigid(float[] goal) {
        if (goal == null || goal.length < 12) {
            return null;
        }
        return PeachZhuozhuoRig.rows(goal, false);
    }

    private static Matrix4f matrix(float[] source) {
        return new Matrix4f()
                .m00(source[0]).m10(source[1]).m20(source[2]).m30(source[3])
                .m01(source[4]).m11(source[5]).m21(source[6]).m31(source[7])
                .m02(source[8]).m12(source[9]).m22(source[10]).m32(source[11])
                .m33(1.0F);
    }

    private static float[] rows(Matrix4f matrix) {
        return new float[] {
                matrix.m00(), matrix.m10(), matrix.m20(), matrix.m30(),
                matrix.m01(), matrix.m11(), matrix.m21(), matrix.m31(),
                matrix.m02(), matrix.m12(), matrix.m22(), matrix.m32()
        };
    }

    /**
     * 首人称表已经在相机空间。直接写入该次持物基，只让原版 display 应用一次。
     */
    private static void applyFirstPersonItem(PoseStack pose, float[] item) {
        if (pose == null || item == null || item.length < 12) {
            return;
        }
        Matrix4f placed = new Matrix4f(
                item[0], item[4], item[8], 0.0F,
                item[1], item[5], item[9], 0.0F,
                item[2], item[6], item[10], 0.0F,
                item[3], item[7], item[11], 1.0F);
        Matrix3f normal = new Matrix3f();
        placed.normal(normal);
        pose.last().pose().set(placed);
        pose.last().normal().set(normal);
    }

    private static Matrix4f copy(Matrix4f source) {
        return new Matrix4f(source);
    }

    private static Matrix3f normalOf(Matrix4f source) {
        Matrix3f normal = new Matrix3f();
        source.normal(normal);
        return normal;
    }

    /** 包住本次第一人称桃花玩家渲染。非触发或系数接近 1 时不改投影。 */
    public static void openFirstPersonProjection() {
        openFirstPersonProjection(null);
    }

    /**
     * 切换第一人称手部投影前先刷清已排队的延迟批次，避免前序世界实体吃进放大投影；
     * 恢复原投影前同样刷清，确保手臂、木剑（cutout/translucent 固定缓冲）、护手花和游瓣
     * 全部在同一投影矩阵下提交 GPU，不因延迟合批产生焦距撕裂。
     */
    public static void openFirstPersonProjection(MultiBufferSource buffer) {
        if (PROJECTION.get() != null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.gameRenderer == null) {
            return;
        }
        Camera camera = minecraft.gameRenderer.getMainCamera();
        float partialTick = com.bslx.XueXiMod.client.action.ActionRenderClock.partialOr(minecraft.getPartialTick());
        double fov = ((com.bslx.XueXiMod.mixin.client.GameRendererFovInvoker) minecraft.gameRenderer)
                .xuexi$invokeFov(camera, partialTick, true);
        if (!PlayerAnimFpProjection.changes(fov)) {
            return;
        }
        flushProjectionBuffers(buffer);
        Matrix4f previous = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sorting = RenderSystem.getVertexSorting();
        PROJECTION.set(previous);
        RenderSystem.setProjectionMatrix(PlayerAnimFpProjection.scale(previous, fov), sorting);
    }

    public static void closeFirstPersonProjection() {
        closeFirstPersonProjection(null);
    }

    public static void closeFirstPersonProjection(MultiBufferSource buffer) {
        Matrix4f previous = PROJECTION.get();
        if (previous == null) {
            return;
        }
        try {
            flushProjectionBuffers(buffer);
        } finally {
            PROJECTION.remove();
            RenderSystem.setProjectionMatrix(previous, RenderSystem.getVertexSorting());
        }
    }

    private static void flushProjectionBuffers(MultiBufferSource buffer) {
        if (buffer instanceof MultiBufferSource.BufferSource source) {
            source.endBatch();
            return;
        }
        if (buffer instanceof net.minecraft.client.renderer.OutlineBufferSource outline) {
            outline.endOutlineBatch();
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft != null && minecraft.renderBuffers() != null) {
            minecraft.renderBuffers().bufferSource().endBatch();
        }
    }

    private static ItemDisplayContext display(boolean leftHand, boolean firstPerson) {
        if (firstPerson) {
            return leftHand ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
        }
        return leftHand ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
    }

    private static boolean eligible(Player player, ItemStack stack, ItemDisplayContext context) {
        return player != null && context != null && heldContext(context)
                && activeFor(player) && wooden(stack);
    }

    private static boolean heldContext(ItemDisplayContext context) {
        return context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
    }

    private static boolean ownsMainSword(ItemInHandRenderer renderer, Player player, InteractionHand hand,
                                         ItemStack stack) {
        return renderer != null && player != null && hand == InteractionHand.MAIN_HAND
                && selectedMainHand(player, stack, display(player.getMainArm() == HumanoidArm.LEFT, true))
                && wooden(stack) && activeFor(player);
    }

    /**
     * 首人称用本帧缓存的主手引用。第三人称没有这份缓存，仍核对当前主手。
     * 缓存存在但引用不同时拒绝，避免把刚换上的库存剑画进旧姿态。
     */
    private static boolean selectedMainHand(Player player, ItemStack stack, ItemDisplayContext context) {
        if (player == null || stack == null || context == null || !context.firstPerson()) {
            return stack == player.getMainHandItem();
        }
        ItemStack held = HELD_MAIN.get();
        if (held != null) {
            return stack == held;
        }
        return stack == player.getMainHandItem();
    }

    private static boolean wooden(ItemStack stack) {
        return stack != null && stack.getItem() instanceof SwordItem sword
                && sword.getTier().getRepairIngredient().test(new ItemStack(Blocks.OAK_PLANKS));
    }

    public static float seconds(Player player, float partialTick) {
        Enchantment enchantment = ENCHANTMENTS.get(player.getUUID());
        if (enchantment == null) {
            return STROKE_SECONDS;
        }
        Minecraft minecraft = Minecraft.getInstance();
        long now = minecraft.level == null ? enchantment.startedAtTick : minecraft.level.getGameTime();
        return Math.max(0.0F, (now - enchantment.startedAtTick + partialTick) / 20.0F);
    }

    private record Enchantment(long startedAtTick) {
    }

    private static final class Mount {
        private final Player player;
        private final ItemStack stack;
        private final ItemDisplayContext context;
        private final boolean firstPerson;
        private final boolean leftHand;
        private final float partialTick;
        private final boolean stroking;
        private final boolean fpTrack;
        private final Matrix4f[] live = new Matrix4f[3];
        private Matrix4f display;
        private boolean pushed;

        private Mount(Player player, ItemStack stack, ItemDisplayContext context, boolean firstPerson,
                      boolean leftHand, float partialTick, boolean stroking) {
            this(player, stack, context, firstPerson, leftHand, partialTick, stroking, false);
        }

        private Mount(Player player, ItemStack stack, ItemDisplayContext context, boolean firstPerson,
                      boolean leftHand, float partialTick, boolean stroking, boolean fpTrack) {
            this.player = player;
            this.stack = stack;
            this.context = context;
            this.firstPerson = firstPerson;
            this.leftHand = leftHand;
            this.partialTick = partialTick;
            this.stroking = stroking;
            this.fpTrack = fpTrack;
        }
    }

    private static final class SwingTrail {
        private final List<Sample> samples = new ArrayList<>();
        private final Matrix4f[] previous = new Matrix4f[3];
        private long anchorAt;
        private long nextSlot = Long.MIN_VALUE;
        private int sequence = -1;
        private float lastSwing = 1.0F;

        private boolean accept(Matrix4f[] petals, long now) {
            if (sequence >= 0 && now - anchorAt < 5_000_000L) {
                return false;
            }
            boolean fresh = sequence < 0 || now - anchorAt > 250_000_000L;
            if (fresh) {
                sequence = 0;
                nextSlot = now + SAMPLE_NANOS;
                copy(petals, previous);
                anchorAt = now;
                return false;
            }
            boolean added = false;
            while (sequence < SAMPLE_LIMIT && nextSlot <= now) {
                float weight = Mth.clamp((nextSlot - anchorAt) / (float) Math.max(1L, now - anchorAt), 0.0F, 1.0F);
                int source = SOURCES[sequence] - 1;
                Matrix4f world = blend(previous[source], petals[source], weight);
                if (world != null) {
                    samples.add(new Sample(world, nextSlot, sequence));
                    sequence++;
                    added = true;
                }
                nextSlot += SAMPLE_NANOS;
            }
            while (samples.size() > SAMPLE_LIMIT) {
                samples.remove(0);
            }
            copy(petals, previous);
            anchorAt = now;
            return added;
        }

        private void stop() {
            sequence = -1;
            nextSlot = Long.MIN_VALUE;
            anchorAt = 0L;
        }

        private void draw(PoseStack pose, MultiBufferSource buffers, int packedLight, long now) {
            PeachZhuozhuoMesh mesh = PeachZhuozhuoMesh.current();
            if (mesh == null) {
                return;
            }
            Iterator<Sample> cursor = samples.iterator();
            while (cursor.hasNext()) {
                Sample sample = cursor.next();
                int shape = SHAPES[sample.index];
                float hold = shape == 1 ? 0.077F : shape == 2 ? 0.089F : 0.065F;
                float life = shape == 1 ? 0.255F : shape == 2 ? 0.290F : 0.220F;
                float age = (now - sample.created) / 1_000_000_000.0F;
                if (age > life) {
                    cursor.remove();
                    continue;
                }
                pose.pushPose();
                Matrix4f placed = new Matrix4f(pose.last().pose()).mul(sample.world);
                pose.last().pose().set(placed);
                pose.last().normal().mul(normalOf(sample.world));
                float fall = age <= hold ? 0.0F : (age - hold) / Math.max(0.001F, life - hold);
                pose.translate(0.0F, -0.64F / 16.0F * fall, 0.0F);
                mesh.drawNodeLocal(pose, buffers, packedLight, LIVE[shape]);
                pose.popPose();
            }
        }
    }

    private static final int[] SOURCES = {2, 3, 3, 2, 3, 3, 2, 3};
    private static final int[] SHAPES = {0, 1, 2, 0, 1, 2, 0, 1};

    private static Matrix4f blend(Matrix4f before, Matrix4f after, float weight) {
        if (before == null || after == null) {
            return after == null ? null : new Matrix4f(after);
        }
        return matrix(blendRows(rows(before), rows(after), weight));
    }

    private static void copy(Matrix4f[] source, Matrix4f[] destination) {
        for (int index = 0; index < source.length; index++) {
            destination[index] = source[index] == null ? null : new Matrix4f(source[index]);
        }
    }

    private record Sample(Matrix4f world, long created, int index) {
    }

    private record VectorScale(Quaternionf rotation, float x, float y, float z,
                               float scaleX, float scaleY, float scaleZ) {
        private static VectorScale of(Matrix4f source) {
            Matrix4f copy = new Matrix4f(source);
            org.joml.Vector3f translation = copy.getTranslation(new org.joml.Vector3f());
            Quaternionf rotation = copy.getNormalizedRotation(new Quaternionf());
            Matrix3f linear = new Matrix3f(source);
            linear.mul(new Matrix3f().set(rotation).transpose());
            return new VectorScale(rotation, translation.x, translation.y, translation.z,
                    linear.m00(), linear.m11(), linear.m22());
        }
    }
}
