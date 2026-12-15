package com.bslx.XueXiMod.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import com.bslx.XueXiMod.animation.runtime.ActionRegistry;
import com.bslx.XueXiMod.animation.runtime.SkeletalActionBinding;
import com.bslx.XueXiMod.animation.runtime.SkeletalActionCatalog;
import com.bslx.XueXiMod.animation.runtime.SkeletalActionFiles;
import com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseBinding;
import com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseLibrary;
import com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseSolver;
import com.bslx.XueXiMod.shu.technique.effects.TideSeverEffect;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * 薄水切 v1r6 的离线接入证明。它不启动游戏，也不把残差改写成通过。
 */
public final class TideSeverRuntimeProof {
    private static final Path PROJECT = Path.of("D:/alianximod");
    private static int checks;

    private TideSeverRuntimeProof() {
    }

    public static void main(String[] programArguments) throws Exception {
        ActionRegistry.releaseForProof();
        SkeletalPoseLibrary.clear();
        try {
            proveCatalog();
            proveTrack();
            proveMoments();
            proveCurtain();
            System.out.println("TideSeverRuntimeProof: " + checks + " assertions");
        } finally {
            ActionRegistry.releaseForProof();
            SkeletalPoseLibrary.clear();
        }
    }

    private static void proveCatalog() throws Exception {
        SkeletalActionBinding tide = null;
        boolean spaceCut = false;
        for (SkeletalActionBinding binding : SkeletalActionFiles.loadPackaged()) {
            if (TideSeverEffect.REVERSE_UPCUT_ID.equals(binding.actionId())) {
                tide = binding;
            }
            spaceCut |= com.bslx.XueXiMod.animation.runtime.OriginalHumanoid.SPACE_CUT_ID.equals(binding.actionId());
        }
        yes(spaceCut, "space cut remains loadable");
        yes(tide != null, "tide sever action loads");
        if (tide == null) {
            return;
        }
        yes("xueximod:target/humanoid".equals(tide.armatureName()), "shared humanoid armature");
        yes(tide.rightPalmMount(), "right palm mount");
        near(tide.durationSeconds(), 1.12F, "action duration");
        yes(!tide.loopingDefault(), "plays once");
        near(tide.blendSeconds(), 0.06F, "default blend");
        yes("xueximod:actions/tide_sever_reverse_upcut_v1r6.json".equals(tide.trackLocation().toString()), "v1r6 track");
        SkeletalActionFiles.registerLoaded(SkeletalActionFiles.loadPackaged(), "proof");
        yes(SkeletalActionCatalog.registered(TideSeverEffect.REVERSE_UPCUT_ID), "catalog registers tide sever");
        yes(ReleaseRegistry.submitsHostGroup("tide_sever"), "tide sever uses the existing attack group");
        yes(ReleaseRegistry.submitsHostGroup("space_cut"), "space cut host group stays registered");
        yes(!ReleaseRegistry.submitsHostGroup("water_yielding_ribbon"), "water yielding keeps its own release");
    }

    private static void proveTrack() throws Exception {
        JsonObject root = JsonParser.parseString(Files.readString(PROJECT.resolve(
                "src/main/resources/assets/xueximod/actions/tide_sever_reverse_upcut_v1r6.json"))).getAsJsonObject();
        SkeletalActionBinding binding = SkeletalActionCatalog.binding(TideSeverEffect.REVERSE_UPCUT_ID);
        SkeletalPoseBinding pose = SkeletalPoseBinding.read(binding, root);
        for (String bone : new String[] {
                "Body", "Head", "ArmRight", "ForearmRight", "SwordHand",
                "ArmLeft", "ForearmLeft", "LegRight", "LegLeft"}) {
            yes(pose.hasBone(bone), bone + " is present");
            float[] start = pose.boneTrack(bone).sampleRotation(0.0F);
            float[] end = pose.boneTrack(bone).sampleRotation(1.12F);
            yes(finite(start) && finite(end), bone + " rotation is finite");
            yes(finite(pose.boneTrack(bone).samplePosition(0.24F)), bone + " position is finite");
        }
        SkeletalPoseLibrary.publish(location -> java.util.Optional.empty());
        yes(SkeletalPoseLibrary.binding(TideSeverEffect.REVERSE_UPCUT_ID) == null, "missing resource does not bind");
    }

    private static void proveMoments() {
        SkeletalPoseLibrary.publish(location -> {
            Path path = PROJECT.resolve("src/main/resources").resolve(SkeletalActionFiles.pathOf(location));
            if (!Files.isRegularFile(path)) {
                return java.util.Optional.empty();
            }
            return java.util.Optional.of(new net.minecraft.server.packs.resources.Resource(null, () -> Files.newInputStream(path)));
        });
        SkeletalPoseBinding pose = SkeletalPoseLibrary.binding(TideSeverEffect.REVERSE_UPCUT_ID);
        yes(pose != null, "client binds the tide sever track");
        if (pose == null) {
            return;
        }
        UUID owner = UUID.randomUUID();
        reportMoment("240ms", SkeletalPoseSolver.compose(owner, 0.24F, pose), -5.14F, 24.0F - 4.0F, -5.0F);
        reportMoment("400ms", SkeletalPoseSolver.compose(owner, 0.40F, pose), -5.14F, 24.0F - 18.702F, 14.874F);
        reportMoment("540ms", SkeletalPoseSolver.compose(owner, 0.54F, pose), -5.14F, 24.0F - 33.6F, 21.0F);
    }

    private static void proveCurtain() throws Exception {
        byte[] packed = Files.readAllBytes(PROJECT.resolve(
                "src/main/resources/assets/xueximod/models/effect/tide_sever_reverse_upcut_v1r6.bin"));
        TideSeverCurtainMesh mesh = TideSeverCurtainMesh.decode(packed);
        yes(mesh.frameCount() == 49, "curtain has 49 frames");
        yes(mesh.quadCount(TideSeverCurtainRenderer.frameIndex(0.20F)) == 0, "water is absent at 200ms");
        yes(mesh.quadCount(TideSeverCurtainRenderer.frameIndex(0.26F)) > 0, "water is visible at 260ms");
        int full = mesh.quadCount(TideSeverCurtainRenderer.frameIndex(0.54F));
        int broken = mesh.quadCount(TideSeverCurtainRenderer.frameIndex(0.74F));
        int tip = mesh.quadCount(TideSeverCurtainRenderer.frameIndex(0.90F));
        int empty = mesh.quadCount(TideSeverCurtainRenderer.frameIndex(0.96F));
        yes(full > broken && broken > tip && tip > 0, "clearing removes lower stations before the tip");
        yes(empty == 0, "curtain is empty at 960ms");
        yes(sameQuad(mesh, TideSeverCurtainRenderer.frameIndex(0.86F), TideSeverCurtainRenderer.frameIndex(0.90F)),
                "the final tip stays in place");
        yes(!returns(mesh, TideSeverCurtainRenderer.frameIndex(0.70F), TideSeverCurtainRenderer.frameIndex(0.96F)),
                "cleared stations do not return");
        yes(Files.exists(PROJECT.resolve(
                "src/main/resources/assets/xueximod/textures/effect/tide_sever_reverse_upcut_v1r6.png")),
                "original rgba texture is packaged");
    }

    private static void reportMoment(String label, com.bslx.XueXiMod.client.action.spacecut.SpaceCutFrame frame,
                                     float tipX, float tipY, float tipZ) {
        yes(frame != null && frame.swordHand() != null, label + " frame exists");
        if (frame == null || frame.swordHand() == null) {
            return;
        }
        float[] tip = tip(frame);
        float error = distance(tip[0], tip[1], tip[2], tipX, tipY, tipZ);
        System.out.println(label + " tip residual " + error + " at " + tip[0] + "," + tip[1] + "," + tip[2]);
        yes(Float.isFinite(error), label + " residual is finite");
        yes(Math.abs(frame.bladeX()) + Math.abs(frame.bladeY()) + Math.abs(frame.bladeZ()) > 0.5F,
                label + " blade direction is present");
    }

    private static float[] tip(com.bslx.XueXiMod.client.action.spacecut.SpaceCutFrame frame) {
        com.bslx.XueXiMod.animation.core.math.OpenMatrix4f rotation = frame.swordHand().rotation();
        float localX = -0.19F;
        float localY = 0.36F;
        float localZ = -14.6F;
        return new float[] {
                frame.swordHand().pivotX() + rotation.m00 * localX + rotation.m10 * localY + rotation.m20 * localZ,
                frame.swordHand().pivotY() + rotation.m01 * localX + rotation.m11 * localY + rotation.m21 * localZ,
                frame.swordHand().pivotZ() + rotation.m02 * localX + rotation.m12 * localY + rotation.m22 * localZ
        };
    }

    private static boolean sameQuad(TideSeverCurtainMesh mesh, int firstFrame, int secondFrame) {
        return mesh.quadCount(firstFrame) == mesh.quadCount(secondFrame)
                && Math.abs(mesh.component(mesh.quadOffset(firstFrame), 0, 1)
                - mesh.component(mesh.quadOffset(secondFrame), 0, 1)) < 0.0001F;
    }

    private static boolean returns(TideSeverCurtainMesh mesh, int firstFrame, int lastFrame) {
        int previous = mesh.quadCount(firstFrame);
        for (int frame = firstFrame + 1; frame <= lastFrame; frame++) {
            int count = mesh.quadCount(frame);
            if (count > previous) {
                return true;
            }
            previous = count;
        }
        return false;
    }

    private static boolean finite(float[] values) {
        for (float value : values) {
            if (!Float.isFinite(value)) {
                return false;
            }
        }
        return true;
    }

    private static float distance(float coordinateX, float coordinateY, float coordinateZ,
                                  float otherX, float otherY, float otherZ) {
        float deltaX = coordinateX - otherX;
        float deltaY = coordinateY - otherY;
        float deltaZ = coordinateZ - otherZ;
        return (float) Math.sqrt(deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ);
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
}
