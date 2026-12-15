package com.bslx.XueXiMod.animation.runtime;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.bslx.XueXiMod.animation.core.math.OpenMatrix4f;
import com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseBinding;
import com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseLibrary;
import com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseSolver;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutFrame;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutItemMount;
import com.bslx.XueXiMod.client.action.spacecut.SpaceCutScope;
import com.bslx.XueXiMod.network.ActionSyncS2CPacket;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
/**
 * 离线证明第二条骨骼动作只换数据和配置。
 * 它走生产注册、ActionPlayer 启动、同步包、客户端 adopt 和共用采样。
 */
public final class SkeletalBindingProof {
    private static final ResourceLocation SECOND_ID = ResourceLocation.fromNamespaceAndPath("xueximod", "dev_pose_second");
    private static final Path PROJECT = Path.of("D:/alianximod");
    private static final Path DEV_RESOURCES = PROJECT.resolve("src/test/resources");
    private static int checks;

    private SkeletalBindingProof() {
    }

    public static void main(String[] programArguments) throws Exception {
        ActionRegistry.releaseForProof();
        SkeletalPoseLibrary.clear();
        try {
            proveBuiltinFallback();
            provePackagedCatalog();
            proveDevelopmentCatalog();
            proveSharedSampling();
            provePlayback();
            proveMountBoundaries();
            proveMalformedResources();
            proveIsolatedIndexEntries();
            System.out.println("SkeletalBindingProof: " + checks + " assertions");
        } finally {
            ActionRegistry.releaseForProof();
            SkeletalPoseLibrary.clear();
        }
    }

    private static void proveBuiltinFallback() throws Exception {
        registerBuiltinOnly();
        ActionStatus status = ActionRegistry.status(OriginalHumanoid.SPACE_CUT_ID);
        SkeletalActionBinding binding = SkeletalActionCatalog.binding(OriginalHumanoid.SPACE_CUT_ID);
        yes(status != null && "skeletal".equals(status.categoryText()), "built-in space cut is consumable as skeletal");
        yes(binding != null && binding.trackLocation().getPath().endsWith("space_cut_grip_fast_v6.json"), "built-in binding points at v6");
        yes(!binding.loopingDefault(), "built-in v6 fallback rejects looping");
        SkeletalPoseLibrary.publish(fileProvider(PROJECT.resolve("src/main/resources")));
        SkeletalPoseBinding pose = SkeletalPoseLibrary.binding(OriginalHumanoid.SPACE_CUT_ID);
        yes(pose != null, "production library loads the built-in v6 binding");
        SkeletalPoseSolver.SolvedBone sword = SkeletalPoseSolver.solve(pose, "SwordHand", 0.0F);
        yes(sword != null && distance(sword.worldX(), sword.worldY(), sword.worldZ(), 5.3F, 15.5F, -3.6F) <= 0.05F,
                "built-in library samples the v6 sword bone");
        ActionRegistry.releaseForProof();
        SkeletalPoseLibrary.clear();
    }

    private static void provePackagedCatalog() throws Exception {
        List<SkeletalActionBinding> bindings = SkeletalActionFiles.load(PROJECT.resolve("src/main/resources"));
        SkeletalActionBinding spaceCut = bindingNamed(bindings, OriginalHumanoid.SPACE_CUT_ID);
        yes(spaceCut != null, "packaged index contains space cut");
        yes(OriginalHumanoid.SPACE_CUT_ID.equals(spaceCut.actionId()), "packaged action id");
        yes(OriginalHumanoid.ARMATURE_NAME.equals(spaceCut.armatureName()), "packaged armature");
        near(spaceCut.durationSeconds(), 0.5F, "packaged duration");
        yes(!spaceCut.loopingDefault(), "packaged action plays once");
        near(spaceCut.blendSeconds(), 0.06F, "packaged blend");
        yes(spaceCut.notices().size() == 1, "packaged notice count");
        near(spaceCut.notices().get(0).seconds(), 0.15F, "packaged draw release");
        yes("draw-release".equals(spaceCut.notices().get(0).noticeId()), "packaged notice id");
        yes(spaceCut.rightPalmMount(), "packaged right palm mount");
        yes("xueximod:actions/space_cut_grip_fast_v6.json".equals(spaceCut.trackLocation().toString()), "packaged v6 track");
        String packaged = Files.readString(PROJECT.resolve("src/main/resources/assets/xueximod/actions/skeletal-actions.json"), StandardCharsets.UTF_8);
        yes(!packaged.contains("dev_pose_second"), "second action is absent from the release index");
    }

    private static SkeletalActionBinding bindingNamed(List<SkeletalActionBinding> bindings, ResourceLocation actionId) {
        for (SkeletalActionBinding binding : bindings) {
            if (actionId.equals(binding.actionId())) {
                return binding;
            }
        }
        return null;
    }

    private static void registerBuiltinOnly() {
        ActionRegistry.releaseForProof();
        OriginalHumanoid.register();
    }

    private static void proveDevelopmentCatalog() throws Exception {
        List<SkeletalActionBinding> bindings = SkeletalActionFiles.load(DEV_RESOURCES);
        SkeletalActionFiles.registerLoaded(bindings, "development-fixture");
        ActionDefinition spaceCut = ActionRegistry.definition(OriginalHumanoid.SPACE_CUT_ID);
        ActionDefinition second = ActionRegistry.definition(SECOND_ID);
        yes(spaceCut != null && second != null, "both development actions register");
        near(spaceCut.durationSeconds(), 0.5F, "space cut authoritative duration");
        near(second.durationSeconds(), 1.6F, "second authoritative duration");
        near(ActionRegistry.clip(SECOND_ID).getClipTime(), 1.6F, "second clock duration");
        yes(spaceCut.armatureName().equals(second.armatureName()), "both actions use one armature");
        yes(SkeletalActionCatalog.registered(SECOND_ID), "second action keeps its skeletal binding");
        yes(!packagedReleaseContains(SECOND_ID), "second action is not loaded by the packaged catalog");
    }

    private static boolean packagedReleaseContains(ResourceLocation actionId) throws Exception {
        for (SkeletalActionBinding binding : SkeletalActionFiles.load(PROJECT.resolve("src/main/resources"))) {
            if (binding.actionId().equals(actionId)) {
                return true;
            }
        }
        return false;
    }

    private static void proveSharedSampling() throws Exception {
        SkeletalPoseLibrary.publish(fileProvider(DEV_RESOURCES));
        SkeletalPoseBinding spaceCut = SkeletalPoseLibrary.binding(OriginalHumanoid.SPACE_CUT_ID);
        SkeletalPoseBinding second = SkeletalPoseLibrary.binding(SECOND_ID);
        yes(spaceCut != null && second != null, "client publishes both bindings");
        yes(spaceCut.trackLocation().getPath().endsWith("space_cut_grip_fast_v6.json"), "space cut visual track");
        yes(second.trackLocation().getPath().endsWith("dev_pose_second_v5.json"), "second visual track");
        UUID ownerId = UUID.randomUUID();
        SpaceCutFrame start = SkeletalPoseSolver.compose(ownerId, 0.0F, spaceCut);
        SolvedPalm palm = SolvedPalm.at(spaceCut, 0.0F);
        yes(palm.distance(5.3F, 15.5F, -3.6F) <= 0.05F, "v6 start palm stays inside its own tolerance");
        lockSword("v6 start", start, 5.3F, 8.5F, -3.6F, 0.0F, -1.0F, 0.0F, 0.0F, 0.0F, -1.0F, 1.0F, 0.0F, 0.0F, -0.26063F, -0.64921F, 0.08337F, 0.33125F, 0.60544F, -0.12769F);
        lockSword("v6 draw release", SkeletalPoseSolver.compose(ownerId, 0.15F, spaceCut), 3.5F, 6.0F, -9.0F, 0.0F, -1.0F, 0.0F, -0.939693F, 0.0F, -0.342020F, 0.342020F, 0.0F, -0.939693F, -0.24945F, -0.49296F, -0.22617F, 0.31019F, 0.44919F, -0.52922F);
        lockSword("v6 midpoint", SkeletalPoseSolver.compose(ownerId, 0.25F, spaceCut), -9.5F, 6.0F, -4.5F, 0.866025F, 0.0F, -0.5F, 0.5F, 0.0F, 0.866025F, 0.0F, -1.0F, 0.0F, 0.62117F, -0.56562F, -0.08282F, -0.70665F, 0.37500F, -0.32843F);
        lockSword("v6 end", SkeletalPoseSolver.compose(ownerId, 0.5F, spaceCut), -9.0F, 8.0F, -4.0F, 0.168248F, -0.616890F, -0.768856F, 0.447900F, -0.646966F, 0.617106F, -0.878111F, -0.448197F, 0.167454F, 0.52629F, -0.68816F, -0.04942F, -0.61857F, 0.60872F, -0.25301F);
        SpaceCutFrame secondMiddle = SkeletalPoseSolver.compose(ownerId, 0.8F, second);
        SpaceCutFrame spaceMiddle = SkeletalPoseSolver.compose(ownerId, 0.25F, spaceCut);
        yes(matrixDistance(secondMiddle.swordHand().rotation(), spaceMiddle.swordHand().rotation()) > 0.05F,
                "middle sword tracks differ");
        yes(SkeletalPoseLibrary.binding(ResourceLocation.fromNamespaceAndPath("xueximod", "missing")) == null,
                "missing action has no binding");
    }

    private static void provePlayback() throws Exception {
        ActionPlaybackStarter.Result spaceCut = ActionPlaybackStarter.play(OriginalHumanoid.SPACE_CUT_ID, 100L, 1.0F, false, 15.0F);
        yes(spaceCut.accepted(), "space cut playback starts");
        ActionSyncS2CPacket decoded = roundTrip(spaceCut.packet());
        yes(decoded.kind() == ActionSyncS2CPacket.START, "start packet kind");
        yes(OriginalHumanoid.SPACE_CUT_ID.toString().equals(decoded.actionIdText()), "packet action id");
        near(decoded.authoritativeDurationSeconds(), 0.5F, "packet duration");
        near(decoded.blendSeconds(), 0.06F, "packet blend");
        ActionPlaybackStarter.Started started = spaceCut.started();
        started.player().advanceEvents(103L, 0.0F);
        List<String> notices = started.player().drainNotices();
        yes(notices.contains("draw-release"), "space cut emits draw release at 0.15 seconds");

        ActionPlayer.Decision paused = started.player().pause(103L);
        yes(paused.accepted(), "pause is accepted");
        ActionSampleContext frozen = ActionPlaybackStarter.inspect(started, 130L, 0.5F);
        near(frozen.elapsedSeconds(), 0.15F, "paused elapsed stays frozen");
        yes(frozen.visualActionId().equals(OriginalHumanoid.SPACE_CUT_ID), "paused visual id");
        ActionPlayer.Decision resumed = started.player().resume(130L);
        yes(resumed.accepted(), "resume is accepted");
        ActionSyncS2CPacket finished = roundTrip(ActionPlaybackStarter.packet(started, ActionSyncS2CPacket.FINISH));
        yes(finished.kind() == ActionSyncS2CPacket.FINISH, "finish packet kind");
        started.player().finish(140L);
        yes(started.player().phase() == ActionPlayer.Phase.FINISHED, "finish ends playback");
        ActionPlaybackStarter.Result cancelled = ActionPlaybackStarter.play(OriginalHumanoid.SPACE_CUT_ID, 200L, 1.0F, false, null);
        yes(cancelled.started().player().stop().accepted(), "cancel is accepted");
        yes(cancelled.started().player().phase() == ActionPlayer.Phase.CANCELLED, "cancel clears playback");

        ActionPlaybackStarter.Result second = ActionPlaybackStarter.play(SECOND_ID, 300L, 1.0F, false, null);
        yes(second.accepted(), "second action playback starts");
        ActionSyncS2CPacket secondPacket = roundTrip(second.packet());
        yes(SECOND_ID.toString().equals(secondPacket.actionIdText()), "second packet id");
        near(secondPacket.authoritativeDurationSeconds(), 1.6F, "second packet duration");
        Object link = new Object();
        ActionSampleContext adopted = com.bslx.XueXiMod.client.action.ActionClientPlayback.acceptProof(
                secondPacket, link, "minecraft:overworld", 316L);
        yes(adopted.active(), "client adopts the second action");
        yes(SECOND_ID.equals(adopted.visualActionId()), "adopted visual id");
        near(adopted.elapsedSeconds(), 0.8F, "adopted middle elapsed");
        near(adopted.authoritativeDurationSeconds(), 1.6F, "adopted authoritative duration");
        ActionPlaybackStarter.Result looped = ActionPlaybackStarter.play(OriginalHumanoid.SPACE_CUT_ID, 350L, 1.0F, true, null);
        yes(!looped.accepted(), "shared starter rejects a skeletal loop override");
        registerLoopFixture();
        ActionPlaybackStarter.Result fallbackLoop = ActionPlaybackStarter.play(
                ResourceLocation.fromNamespaceAndPath("xueximod", "proof_loop"), 360L, 1.0F, true, null);
        yes(fallbackLoop.accepted(), "non-skeletal action still accepts its loop override");
        yes(fallbackLoop.started().player().looping(), "non-skeletal loop reaches the player");
        ActionPlaybackStarter.Result missing = ActionPlaybackStarter.play(
                ResourceLocation.fromNamespaceAndPath("xueximod", "missing_pose"), 400L, 1.0F, false, null);
        yes(!missing.accepted(), "missing action does not start");
    }

    private static void registerLoopFixture() {
        ResourceLocation actionId = ResourceLocation.fromNamespaceAndPath("xueximod", "proof_loop");
        com.bslx.XueXiMod.animation.core.AnimationClip clip = new com.bslx.XueXiMod.animation.core.AnimationClip();
        com.bslx.XueXiMod.animation.core.TransformSheet held = new com.bslx.XueXiMod.animation.core.TransformSheet(List.of(
                new com.bslx.XueXiMod.animation.core.Keyframe(0.0F, com.bslx.XueXiMod.animation.core.JointTransform.empty()),
                new com.bslx.XueXiMod.animation.core.Keyframe(0.4F, com.bslx.XueXiMod.animation.core.JointTransform.empty())));
        clip.addJointTransform("Root", held);
        clip.setClipTime(0.4F);
        ActionDefinition definition = new ActionDefinition(
                actionId,
                OriginalHumanoid.ARMATURE_NAME,
                0.4F,
                true,
                0.0F,
                java.util.Set.of("Root"),
                java.util.Set.of(ActionDefinition.Channel.ROTATION),
                List.of(),
                "proof loop fixture");
        ActionRegistry.registerPlayable(definition, clip, new ActionStatus(
                actionId,
                ActionStatus.Availability.EXAMPLE,
                "proof only",
                OriginalHumanoid.ARMATURE_NAME,
                "",
                "",
                "proof",
                "",
                0.4F,
                "clock",
                "",
                true));
    }

    private static void proveMountBoundaries() {
        SkeletalPoseBinding spaceCut = SkeletalPoseLibrary.binding(OriginalHumanoid.SPACE_CUT_ID);
        SpaceCutFrame frame = SkeletalPoseSolver.compose(UUID.randomUUID(), 0.25F, spaceCut);
        OpenMatrix4f first = SpaceCutItemMount.gripMatrix(frame, true);
        OpenMatrix4f third = SpaceCutItemMount.gripMatrix(frame, false);
        yes(first != null && third != null, "both perspectives keep a grip matrix");
        yes(matrixDistance(first, third) > 0.01F, "first and third person grips differ");
        float[] camera = new float[3];
        SpaceCutItemMount.rememberedGrip(frame, true, camera);
        yes(Float.isFinite(camera[0]) && Float.isFinite(camera[1]) && Float.isFinite(camera[2]), "camera grip is finite");
        int depth = SpaceCutScope.depth();
        SpaceCutScope.pushFrame(frame);
        yes(SpaceCutScope.depth() == depth + 1, "nested scope pushes one frame");
        SpaceCutScope.pop();
        yes(SpaceCutScope.depth() == depth, "scope restores the previous depth");
        yes(SpaceCutScope.current() == null, "scope returns to empty");
        yes(SpaceCutItemMount.mountedHand((net.minecraft.world.entity.player.Player) null) == null, "missing player mounts nothing");
        yes(SpaceCutItemMount.mountedHand(false, false) == null, "empty hands mount nothing");
        yes(SpaceCutItemMount.mountedHand(false, true) == net.minecraft.world.InteractionHand.OFF_HAND, "offhand sword is second priority");
        yes(SpaceCutItemMount.mountedHand(true, false) == net.minecraft.world.InteractionHand.MAIN_HAND, "main hand sword is first priority");
        yes(SpaceCutItemMount.mountedHand(true, true) == net.minecraft.world.InteractionHand.MAIN_HAND, "main hand sword wins when both hands hold swords");
        proveChargedCrossbowSubmission();
        proveStableHandSelection();
    }

    private static void proveChargedCrossbowSubmission() {
        yes(!SpaceCutItemMount.rightPalmCall(net.minecraft.world.entity.HumanoidArm.LEFT, true, false, net.minecraft.world.InteractionHand.OFF_HAND),
                "suppressed offhand is not the right palm submission");
        yes(SpaceCutItemMount.rightPalmCall(net.minecraft.world.entity.HumanoidArm.LEFT, true, false, net.minecraft.world.InteractionHand.MAIN_HAND),
                "left main charged crossbow submits the right palm once");
        yes(SpaceCutItemMount.rightPalmCall(net.minecraft.world.entity.HumanoidArm.RIGHT, true, false, net.minecraft.world.InteractionHand.MAIN_HAND),
                "right main charged crossbow keeps its own right palm call");
        yes(!SpaceCutItemMount.rightPalmCall(net.minecraft.world.entity.HumanoidArm.RIGHT, true, false, net.minecraft.world.InteractionHand.OFF_HAND),
                "right main charged crossbow does not wait for the suppressed offhand");
        yes(!SpaceCutItemMount.rightPalmCall(net.minecraft.world.entity.HumanoidArm.LEFT, true, true, net.minecraft.world.InteractionHand.MAIN_HAND),
                "ordinary left main hand is not the final right palm call");
        yes(SpaceCutItemMount.rightPalmCall(net.minecraft.world.entity.HumanoidArm.LEFT, true, true, net.minecraft.world.InteractionHand.OFF_HAND),
                "ordinary right offhand remains the final right palm call");
    }

    private static void proveStableHandSelection() {
        SpaceCutItemMount.HandSelection beforeEvents = SpaceCutItemMount.evaluateVanillaHands(
                net.minecraft.world.entity.HumanoidArm.LEFT,
                false,
                true,
                false,
                net.minecraft.world.InteractionHand.MAIN_HAND,
                false,
                false,
                false);
        yes(beforeEvents.mainHandSelected() && beforeEvents.offHandSelected(), "pre-event vanilla selection draws both hands");
        int depth = SpaceCutItemMount.handDepth();
        boolean[] failed = {false};
        SpaceCutItemMount.runHands(
                net.minecraft.world.entity.HumanoidArm.RIGHT, true, true,
                () -> {
                    failed[0] = proveFailedInnerHands(beforeEvents);
                    yes(SpaceCutItemMount.handDepth() == depth + 1, "outer selection remains after the inner failure");
                    SpaceCutItemMount.HandSelection outer = SpaceCutItemMount.capturedSelection();
                    yes(outer != null && outer.rightPalmHand() == net.minecraft.world.InteractionHand.MAIN_HAND,
                            "outer selection stays readable");
                });
        yes(failed[0], "inner hand draw throws and restores only itself");
        yes(SpaceCutItemMount.handDepth() == depth, "outer scope clears the saved selection");
        yes(depth > 0 || SpaceCutItemMount.capturedSelection() == null, "empty outer scope leaves no selection");
    }

    private static boolean proveFailedInnerHands(SpaceCutItemMount.HandSelection beforeEvents) {
        int outerDepth = SpaceCutItemMount.handDepth();
        boolean failed = false;
        try {
            SpaceCutItemMount.runHands(
                net.minecraft.world.entity.HumanoidArm.LEFT,
                beforeEvents.mainHandSelected(),
                beforeEvents.offHandSelected(),
                () -> {
                    int innerDepth = SpaceCutItemMount.handDepth();
                    SpaceCutItemMount.HandSelection afterMainEvent = SpaceCutItemMount.evaluateVanillaHands(
                            net.minecraft.world.entity.HumanoidArm.LEFT, false, true, false,
                            net.minecraft.world.InteractionHand.MAIN_HAND, false, true, false);
                    SpaceCutItemMount.HandSelection afterOffEvent = SpaceCutItemMount.evaluateVanillaHands(
                            net.minecraft.world.entity.HumanoidArm.LEFT, false, true, false,
                            net.minecraft.world.InteractionHand.OFF_HAND, false, false, false);
                    yes(!afterMainEvent.offHandSelected() && afterOffEvent.mainHandSelected() && afterOffEvent.offHandSelected(),
                            "the two Forge events would otherwise choose different hands");
                    SpaceCutItemMount.HandSelection captured = SpaceCutItemMount.capturedSelection();
                    int submissions = 0;
                    if (captured.rightPalmHand() == net.minecraft.world.InteractionHand.MAIN_HAND) {
                        submissions++;
                    }
                    if (captured.rightPalmHand() == net.minecraft.world.InteractionHand.OFF_HAND) {
                        submissions++;
                    }
                    yes(captured.mainHandSelected() && captured.offHandSelected() && submissions == 1,
                            "captured selection submits the sword once after both events change state");
                    yes(SpaceCutItemMount.handDepth() == innerDepth, "hand selection stays nested");
                    throw new IllegalStateException("inner hand draw failed");
                });
        } catch (IllegalStateException failure) {
            failed = "inner hand draw failed".equals(failure.getMessage());
        }
        yes(failed, "inner hand draw throws");
        yes(SpaceCutItemMount.handDepth() == outerDepth, "failed inner scope restores the outer selection");
        return failed;
    }

    private static void proveMalformedResources() throws Exception {
        Path broken = Files.createTempDirectory("skeletal-binding-proof");
        try {
            Path actions = broken.resolve(SkeletalActionFiles.pathOf(SkeletalActionIndex.LOCATION)).getParent();
            Files.createDirectories(actions);
            Files.copy(PROJECT.resolve("src/main/resources/assets/xueximod/actions/space_cut_grip_fast_v6.json"), actions.resolve("space_cut_grip_fast_v6.json"));
            Files.writeString(actions.resolve("skeletal-actions.json"), "{\"format\":1,\"actions\":[{\"action\":\"xueximod:space_cut\",\"armature\":\"xueximod:target/humanoid\",\"track\":\"xueximod:actions/space_cut_grip_fast_v6.json\",\"duration\":0.5,\"loop\":false,\"blend\":0.06,\"hand\":\"right\",\"mount\":\"right-palm\",\"origin\":\"\u7a7a\u95f4\u5207\u5272 0.5 \u79d2\u5355\u6b21\",\"notices\":[{\"time\":0.15,\"id\":\"draw-release\"}]},{\"action\":\"xueximod:dev_pose_second\",\"armature\":\"xueximod:target/humanoid\",\"track\":\"xueximod:actions/dev_pose_second_v5.json\",\"duration\":1.6,\"loop\":false,\"blend\":0.06,\"hand\":\"right\",\"mount\":\"right-palm\",\"origin\":\"\u7f3a\u5931\u8f68\u9053\",\"notices\":[{\"time\":0.8,\"id\":\"dev-second-mid\"}]}]}", StandardCharsets.UTF_8);
            List<SkeletalActionBinding> partial = SkeletalActionFiles.load(broken);
            yes(partial.size() == 1 && OriginalHumanoid.SPACE_CUT_ID.equals(partial.get(0).actionId()), "missing second track skips only that entry");
            Files.writeString(actions.resolve("skeletal-actions.json"), "{\"format\":1,\"actions\":[{\"action\":\"xueximod:space_cut\",\"armature\":\"xueximod:target/humanoid\",\"track\":\"xueximod:actions/space_cut_grip_fast_v6.json\",\"duration\":9.0,\"loop\":false,\"blend\":0.06,\"hand\":\"right\",\"mount\":\"right-palm\",\"origin\":\"bad\",\"notices\":[{\"time\":0.15,\"id\":\"draw-release\"}]}]}", StandardCharsets.UTF_8);
            boolean rejected = false;
            try {
                SkeletalActionFiles.load(broken);
            } catch (RuntimeException failure) {
                rejected = true;
            }
            yes(rejected, "duration mismatch is rejected before registration");
            Files.delete(actions.resolve("skeletal-actions.json"));
            boolean missingIndex = false;
            try {
                SkeletalActionFiles.load(broken);
            } catch (IOException failure) {
                missingIndex = true;
            }
            yes(missingIndex, "missing index stays on the built-in fallback");
            yes(ActionRegistry.definition(OriginalHumanoid.SPACE_CUT_ID) != null, "failed index keeps the registered action");
            ActionRegistry.releaseForProof();
            registerBuiltinOnly();
            SkeletalPoseLibrary.publish(fileProvider(PROJECT.resolve("src/main/resources")));
            SkeletalPoseBinding fallbackPose = SkeletalPoseLibrary.binding(OriginalHumanoid.SPACE_CUT_ID);
            SkeletalPoseSolver.SolvedBone fallbackSword = SkeletalPoseSolver.solve(fallbackPose, "SwordHand", 0.0F);
            yes(fallbackPose != null && distance(fallbackSword.worldX(), fallbackSword.worldY(), fallbackSword.worldZ(), 5.3F, 15.5F, -3.6F) <= 0.05F,
                    "missing whole index still publishes and samples built-in v6");
            ActionRegistry.releaseForProof();
            SkeletalPoseLibrary.clear();
            Path secondTrack = actions.resolve("dev_pose_second_v5.json");
            Files.copy(DEV_RESOURCES.resolve("assets/xueximod/actions/dev_pose_second_v5.json"), secondTrack);
            Files.writeString(actions.resolve("skeletal-actions.json"), "{\"format\":1,\"actions\":[{\"action\":\"xueximod:space_cut\",\"armature\":\"xueximod:target/humanoid\",\"track\":\"xueximod:actions/space_cut_grip_fast_v6.json\",\"duration\":0.5,\"loop\":false,\"blend\":0.06,\"hand\":\"right\",\"mount\":\"right-palm\",\"origin\":\"valid\",\"notices\":[{\"time\":0.15,\"id\":\"draw-release\"}]},{\"action\":\"xueximod:dev_pose_second\",\"armature\":\"xueximod:target/humanoid\",\"track\":\"xueximod:actions/dev_pose_second_v5.json\",\"duration\":1.6,\"loop\":false,\"blend\":0.06,\"hand\":\"right\",\"mount\":\"right-palm\",\"origin\":\"broken bone\",\"notices\":[{\"time\":0.8,\"id\":\"dev-second-mid\"}]}]}", StandardCharsets.UTF_8);
            JsonObject brokenTrack = JsonParser.parseString(Files.readString(secondTrack, StandardCharsets.UTF_8)).getAsJsonObject();
            brokenTrack.getAsJsonObject("bones").remove("SwordHand");
            Files.writeString(secondTrack, brokenTrack.toString(), StandardCharsets.UTF_8);
            ActionRegistry.releaseForProof();
            SkeletalActionFiles.registerLoaded(SkeletalActionFiles.load(broken), "broken-track");
            SkeletalPoseLibrary.publish(fileProvider(broken));
            yes(SkeletalPoseLibrary.binding(OriginalHumanoid.SPACE_CUT_ID) != null, "valid track remains bound");
            yes(SkeletalPoseLibrary.binding(SECOND_ID) == null, "broken second track does not bind");
            yes(!SkeletalPoseLibrary.rejection(SECOND_ID).isBlank(), "broken second track records its own rejection");
        } finally {
            Files.walk(broken).sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (Exception ignored) {
                    // The proof only needs the temporary files removed when the filesystem allows it.
                }
            });
        }
        JsonObject root = JsonParser.parseString(Files.readString(
                PROJECT.resolve("src/main/resources/assets/xueximod/actions/space_cut_grip_fast_v6.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        root.getAsJsonObject("bones").remove("SwordHand");
        boolean missingBone = false;
        try {
            SkeletalPoseBinding.read(SkeletalActionCatalog.binding(OriginalHumanoid.SPACE_CUT_ID), root);
        } catch (RuntimeException failure) {
            missingBone = true;
        }
        yes(missingBone, "missing bone is rejected");
    }

    private static void proveIsolatedIndexEntries() throws Exception {
        Path broken = Files.createTempDirectory("skeletal-binding-isolation");
        try {
            Path actions = broken.resolve(SkeletalActionFiles.pathOf(SkeletalActionIndex.LOCATION)).getParent();
            Files.createDirectories(actions);
            Files.copy(PROJECT.resolve("src/main/resources/assets/xueximod/actions/space_cut_grip_fast_v6.json"), actions.resolve("space_cut_grip_fast_v6.json"));
            Files.copy(DEV_RESOURCES.resolve("assets/xueximod/actions/dev_pose_second_v5.json"), actions.resolve("dev_pose_second_v5.json"));
            String valid = "{\"action\":\"xueximod:space_cut\",\"armature\":\"xueximod:target/humanoid\",\"track\":\"xueximod:actions/space_cut_grip_fast_v6.json\",\"duration\":0.5,\"loop\":false,\"blend\":0.06,\"hand\":\"right\",\"mount\":\"right-palm\",\"origin\":\"valid\",\"notices\":[{\"time\":0.15,\"id\":\"draw-release\"}]}";
            String badArmature = "{\"action\":\"xueximod:dev_pose_second\",\"armature\":\"xueximod:target/unknown\",\"track\":\"xueximod:actions/dev_pose_second_v5.json\",\"duration\":1.6,\"loop\":false,\"blend\":0.06,\"hand\":\"right\",\"mount\":\"right-palm\",\"origin\":\"bad armature\",\"notices\":[{\"time\":0.8,\"id\":\"dev-second-mid\"}]}";
            String badMount = "{\"action\":\"xueximod:space_cut\",\"armature\":\"xueximod:target/humanoid\",\"track\":\"xueximod:actions/space_cut_grip_fast_v6.json\",\"duration\":0.5,\"loop\":false,\"blend\":0.06,\"hand\":\"left\",\"mount\":\"left-palm\",\"origin\":\"bad mount\",\"notices\":[{\"time\":0.15,\"id\":\"draw-release\"}]}";
            Files.writeString(actions.resolve("skeletal-actions.json"), "{\"format\":1,\"actions\":[" + valid + "," + badArmature + "," + badMount + "]}", StandardCharsets.UTF_8);
            List<SkeletalActionBinding> accepted = SkeletalActionFiles.load(broken);
            yes(accepted.size() == 1 && OriginalHumanoid.SPACE_CUT_ID.equals(accepted.get(0).actionId()),
                    "unknown armature and mount do not remove the valid entry");
            ActionRegistry.releaseForProof();
            SkeletalActionFiles.registerLoaded(accepted, "isolation");
            SkeletalPoseLibrary.publish(fileProvider(broken));
            SkeletalPoseBinding pose = SkeletalPoseLibrary.binding(OriginalHumanoid.SPACE_CUT_ID);
            SkeletalPoseSolver.SolvedBone sword = SkeletalPoseSolver.solve(pose, "SwordHand", 0.0F);
            yes(pose != null && distance(sword.worldX(), sword.worldY(), sword.worldZ(), 5.3F, 15.5F, -3.6F) <= 0.05F,
                    "valid v6 still samples after rejected neighbors");
            yes(SkeletalPoseLibrary.binding(SECOND_ID) == null, "unsupported second armature is not published");
        } finally {
            deleteTree(broken);
            ActionRegistry.releaseForProof();
            SkeletalPoseLibrary.clear();
        }
    }

    private static void deleteTree(Path root) throws Exception {
        if (root == null || !Files.exists(root)) {
            return;
        }
        Files.walk(root).sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
            try {
                Files.deleteIfExists(path);
            } catch (Exception ignored) {
                // Temporary proof files are removed when the filesystem allows it.
            }
        });
    }

    private static float distance(float actualX, float actualY, float actualZ, float expectedX, float expectedY, float expectedZ) {
        float deltaX = actualX - expectedX;
        float deltaY = actualY - expectedY;
        float deltaZ = actualZ - expectedZ;
        return (float) Math.sqrt(deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ);
    }

    private static void lockSword(
            String label,
            SpaceCutFrame frame,
            float pivotX,
            float pivotY,
            float pivotZ,
            float m00,
            float m01,
            float m02,
            float m10,
            float m11,
            float m12,
            float m20,
            float m21,
            float m22,
            float firstX,
            float firstY,
            float firstZ,
            float thirdX,
            float thirdY,
            float thirdZ) {
        yes(frame != null && frame.swordHand() != null, label + " sword exists");
        near(frame.swordHand().pivotX(), pivotX, label + " pivot x");
        near(frame.swordHand().pivotY(), pivotY, label + " pivot y");
        near(frame.swordHand().pivotZ(), pivotZ, label + " pivot z");
        OpenMatrix4f rotation = frame.swordHand().rotation();
        near(rotation.m00, m00, label + " m00");
        near(rotation.m01, m01, label + " m01");
        near(rotation.m02, m02, label + " m02");
        near(rotation.m10, m10, label + " m10");
        near(rotation.m11, m11, label + " m11");
        near(rotation.m12, m12, label + " m12");
        near(rotation.m20, m20, label + " m20");
        near(rotation.m21, m21, label + " m21");
        near(rotation.m22, m22, label + " m22");
        OpenMatrix4f firstGrip = SpaceCutItemMount.gripMatrix(frame, true);
        OpenMatrix4f thirdGrip = SpaceCutItemMount.gripMatrix(frame, false);
        yes(firstGrip != null && thirdGrip != null, label + " grips exist");
        near(firstGrip.m30, firstX, label + " first grip x");
        near(firstGrip.m31, firstY, label + " first grip y");
        near(firstGrip.m32, firstZ, label + " first grip z");
        near(thirdGrip.m30, thirdX, label + " third grip x");
        near(thirdGrip.m31, thirdY, label + " third grip y");
        near(thirdGrip.m32, thirdZ, label + " third grip z");
    }

    private static SpaceCutFrame reference(SkeletalPoseBinding binding, float elapsedSeconds) {
        return SkeletalPoseSolver.compose(UUID.randomUUID(), elapsedSeconds, binding);
    }

    private static void assertPose(String label, SpaceCutFrame actual, SpaceCutFrame expected) {
        yes(actual != null && expected != null, label + " exists");
        if (actual == null || expected == null) {
            return;
        }
        assertBone(label + " body", actual.body(), expected.body());
        assertBone(label + " head", actual.head(), expected.head());
        assertBone(label + " right arm", actual.armRight(), expected.armRight());
        assertBone(label + " right forearm", actual.forearmRight(), expected.forearmRight());
        assertBone(label + " sword", actual.swordHand(), expected.swordHand());
        assertBone(label + " left arm", actual.armLeft(), expected.armLeft());
        assertBone(label + " left forearm", actual.forearmLeft(), expected.forearmLeft());
        assertBone(label + " right leg", actual.legRight(), expected.legRight());
        assertBone(label + " left leg", actual.legLeft(), expected.legLeft());
        near(actual.bladeX(), expected.bladeX(), label + " blade x");
        near(actual.bladeY(), expected.bladeY(), label + " blade y");
        near(actual.bladeZ(), expected.bladeZ(), label + " blade z");
    }

    private static void assertBone(String label, SpaceCutFrame.SpaceCutBone actual, SpaceCutFrame.SpaceCutBone expected) {
        near(actual.pivotX(), expected.pivotX(), label + " pivot x");
        near(actual.pivotY(), expected.pivotY(), label + " pivot y");
        near(actual.pivotZ(), expected.pivotZ(), label + " pivot z");
        yes(matrixDistance(actual.rotation(), expected.rotation()) < 0.0001F, label + " rotation");
    }

    private static ActionSyncS2CPacket roundTrip(ActionSyncS2CPacket packet) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        packet.encode(buffer);
        ActionSyncS2CPacket decoded = ActionSyncS2CPacket.decode(buffer);
        yes(buffer.readableBytes() == 0, "packet bytes are fully consumed");
        buffer.release();
        return decoded;
    }

    private static ResourceProvider fileProvider(Path root) {
        return location -> {
            Path path = root.resolve(SkeletalActionFiles.pathOf(location));
            if (!Files.isRegularFile(path)) {
                return java.util.Optional.empty();
            }
            return java.util.Optional.of(new net.minecraft.server.packs.resources.Resource(
                    null,
                    () -> Files.newInputStream(path)));
        };
    }

    private static float matrixDistance(OpenMatrix4f left, OpenMatrix4f right) {
        float total = 0.0F;
        float[] values = {
                left.m00 - right.m00, left.m01 - right.m01, left.m02 - right.m02,
                left.m10 - right.m10, left.m11 - right.m11, left.m12 - right.m12,
                left.m20 - right.m20, left.m21 - right.m21, left.m22 - right.m22
        };
        for (float value : values) {
            total += value * value;
        }
        return (float) Math.sqrt(total);
    }

    private static void yes(boolean condition, String label) {
        checks++;
        if (!condition) {
            throw new AssertionError(label);
        }
    }

    private static void near(float actual, float expected, String label) {
        checks++;
        if (!Float.isFinite(actual) || Math.abs(actual - expected) > 0.0001F) {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }

    private record SolvedPalm(float worldX, float worldY, float worldZ) {
        private static SolvedPalm at(SkeletalPoseBinding binding, float elapsedSeconds) {
            SkeletalPoseSolver.SolvedBone bone = SkeletalPoseSolver.solve(binding, "SwordHand", elapsedSeconds);
            return new SolvedPalm(bone.worldX(), bone.worldY(), bone.worldZ());
        }

        private float distance(float coordinateX, float coordinateY, float coordinateZ) {
            float deltaX = this.worldX - coordinateX;
            float deltaY = this.worldY - coordinateY;
            float deltaZ = this.worldZ - coordinateZ;
            return (float) Math.sqrt(deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ);
        }
    }

}

