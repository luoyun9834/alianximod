package com.bslx.XueXiMod.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;

import com.bslx.XueXiMod.animation.runtime.ActionRegistry;
import com.bslx.XueXiMod.animation.runtime.ActionVisualFallback;
import com.bslx.XueXiMod.animation.runtime.SkeletalActionBinding;
import com.bslx.XueXiMod.animation.runtime.SkeletalActionCatalog;
import com.bslx.XueXiMod.animation.runtime.SkeletalActionFiles;
import com.bslx.XueXiMod.client.action.ActionVisualCatalog;
import com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseBinding;
import com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseLibrary;
import com.bslx.XueXiMod.client.action.spacecut.SkeletalPoseSolver;
import com.bslx.XueXiMod.shu.technique.effects.SwordGuardEffect;
import com.bslx.XueXiMod.shu.technique.release.ReleaseRegistry;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** 架剑 v1 的离线接入证明。它不启动游戏，也不改 10 tick 窗口。 */
public final class SwordGuardRuntimeProof {
    private static final Path PROJECT = Path.of("D:/alianximod");
    private static final String CONTACT_HASH = "dca82a16522cd2ad6f28a3441cac572d41d5fe62aeed463dd83772b830b86caf";
    private static int checks;

    private SwordGuardRuntimeProof() {
    }

    public static void main(String[] programArguments) throws Exception {
        ActionRegistry.releaseForProof();
        SkeletalPoseLibrary.clear();
        try {
            proveCatalog();
            proveTrack();
            proveContact();
            proveWindow();
            System.out.println("SwordGuardRuntimeProof: " + checks + " assertions");
        } finally {
            ActionRegistry.releaseForProof();
            SkeletalPoseLibrary.clear();
        }
    }

    private static void proveCatalog() throws Exception {
        SkeletalActionBinding guard = null;
        boolean spaceCut = false;
        boolean tideSever = false;
        for (SkeletalActionBinding binding : SkeletalActionFiles.load(PROJECT.resolve("src/main/resources"))) {
            if (SwordGuardEffect.CROSS_GUARD_ID.equals(binding.actionId())) {
                guard = binding;
            }
            spaceCut |= com.bslx.XueXiMod.animation.runtime.OriginalHumanoid.SPACE_CUT_ID.equals(binding.actionId());
            tideSever |= com.bslx.XueXiMod.shu.technique.effects.TideSeverEffect.REVERSE_UPCUT_ID.equals(binding.actionId());
        }
        yes(spaceCut, "space cut remains loadable");
        yes(tideSever, "tide sever remains loadable");
        yes(guard != null, "sword guard action loads");
        if (guard == null) {
            return;
        }
        yes("xueximod:target/humanoid".equals(guard.armatureName()), "shared humanoid armature");
        yes(guard.rightPalmMount(), "right palm mount");
        near(guard.durationSeconds(), 0.82F, "action duration");
        yes(!guard.loopingDefault(), "plays once");
        near(guard.blendSeconds(), 0.06F, "default blend");
        yes("xueximod:actions/sword_guard_cross_v1.json".equals(guard.trackLocation().toString()), "v1 track");
        SkeletalActionFiles.registerLoaded(SkeletalActionFiles.load(PROJECT.resolve("src/main/resources")), "proof");
        yes(SkeletalActionCatalog.registered(SwordGuardEffect.CROSS_GUARD_ID), "catalog registers sword guard");
        yes(ActionVisualFallback.fallbackFor(SwordGuardEffect.CROSS_GUARD_ID).equals(SwordGuardEffect.CROSS_GUARD_ID),
                "missing sword guard does not borrow another slash");
        yes(ActionVisualCatalog.blade(SwordGuardEffect.CROSS_GUARD_ID), "sword guard drives the right hand pose");
        yes(ReleaseRegistry.submitsHostGroup("sword_guard"), "sword guard uses the existing attack group");
        yes(ReleaseRegistry.submitsHostGroup("space_cut"), "space cut host group stays registered");
        yes(ReleaseRegistry.submitsHostGroup("tide_sever"), "tide sever host group stays registered");
    }

    private static void proveTrack() throws Exception {
        JsonObject root = JsonParser.parseString(Files.readString(PROJECT.resolve(
                "src/main/resources/assets/xueximod/actions/sword_guard_cross_v1.json"))).getAsJsonObject();
        SkeletalActionBinding binding = SkeletalActionCatalog.binding(SwordGuardEffect.CROSS_GUARD_ID);
        SkeletalPoseBinding pose = SkeletalPoseBinding.read(binding, root);
        for (String bone : new String[] {
                "Body", "Head", "ArmRight", "ForearmRight", "SwordHand",
                "ArmLeft", "ForearmLeft", "LegRight", "LegLeft"}) {
            yes(pose.hasBone(bone), bone + " is present");
            yes(finite(pose.boneTrack(bone).sampleRotation(0.12F)), bone + " rotation is finite");
            yes(finite(pose.boneTrack(bone).samplePosition(0.12F)), bone + " position is finite");
        }
        SkeletalPoseLibrary.publish(location -> java.util.Optional.empty());
        yes(SkeletalPoseLibrary.binding(SwordGuardEffect.CROSS_GUARD_ID) == null, "missing resource does not bind");
    }

    private static void proveContact() throws Exception {
        Path texture = PROJECT.resolve("src/main/resources/assets/xueximod/textures/effect/sword_guard_contact_v1.png");
        yes(CONTACT_HASH.equals(sha256(texture)), "confirmed contact sheet hash");
        SkeletalPoseLibrary.publish(location -> {
            Path path = PROJECT.resolve("src/main/resources").resolve(SkeletalActionFiles.pathOf(location));
            if (!Files.isRegularFile(path)) {
                return java.util.Optional.empty();
            }
            return java.util.Optional.of(new net.minecraft.server.packs.resources.Resource(
                    null, () -> Files.newInputStream(path)));
        });
        SkeletalPoseBinding pose = SkeletalPoseLibrary.binding(SwordGuardEffect.CROSS_GUARD_ID);
        yes(pose != null, "client binds the sword guard track");
        if (pose == null) {
            return;
        }
        SkeletalPoseSolver.SolvedBone palm = SkeletalPoseSolver.solve(pose, "SwordHand", 0.28F);
        float[] contact = SkeletalPoseSolver.palmPoint(palm, -1.50260191F, 9.91717261F, -0.425F);
        float error = distance(contact, 3.013505F, 23.769625F, -8.495817F);
        yes(error < 0.001F, "contact anchor stays on the confirmed edge");
    }

    private static void proveWindow() {
        yes(SwordGuardEffect.WINDOW_TICKS == 10, "response window stays ten ticks");
        yes(Math.abs(SwordGuardEffect.HALF_ANGLE_DEGREES - 60.0D) < 1.0E-9D, "front cone stays sixty degrees each side");
    }

    private static String sha256(Path path) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hashed = digest.digest(Files.readAllBytes(path));
        StringBuilder text = new StringBuilder(hashed.length * 2);
        for (byte value : hashed) {
            text.append(Character.forDigit((value >> 4) & 0xF, 16));
            text.append(Character.forDigit(value & 0xF, 16));
        }
        return text.toString();
    }

    private static float distance(float[] actual, float expectedX, float expectedY, float expectedZ) {
        float errorX = actual[0] - expectedX;
        float errorY = actual[1] - expectedY;
        float errorZ = actual[2] - expectedZ;
        return (float) Math.sqrt(errorX * errorX + errorY * errorY + errorZ * errorZ);
    }

    private static boolean finite(float[] values) {
        return values != null && values.length == 3
                && Float.isFinite(values[0]) && Float.isFinite(values[1]) && Float.isFinite(values[2]);
    }

    private static void yes(boolean condition, String label) {
        checks++;
        if (!condition) {
            throw new AssertionError(label);
        }
    }

    private static void near(float actual, float expected, String label) {
        checks++;
        if (!Float.isFinite(actual) || Math.abs(actual - expected) > 0.002F) {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }
}
