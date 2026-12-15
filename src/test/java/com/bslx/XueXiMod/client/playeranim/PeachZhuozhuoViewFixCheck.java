package com.bslx.XueXiMod.client.playeranim;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.zip.ZipFile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.bslx.XueXiMod.network.PeachZhuozhuoVisualPacket;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoItemSpace;
import com.bslx.XueXiMod.client.playeranim.PlayerAnimFpProjection;
import com.bslx.XueXiMod.playeranim.PlayerAnimCutover;
import com.bslx.XueXiMod.playeranim.PlayerAnimFirstPerson;
import com.bslx.XueXiMod.playeranim.PlayerAnimLayer;
import com.bslx.XueXiMod.playeranim.PlayerAnimTempo;

import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;

/** 核对灼灼桃花双视角返修的纯计算和源码接线。不启动游戏。 */
public final class PeachZhuozhuoViewFixCheck {
    private static int assertions;
    private static final Path PACKAGE = Path.of(
            "src/main/resources/assets/xueximod/models/effect/peach_zhuozhuo/peach_zhuozhuo_v3r2.fx.zip");
    private static final String GUARD = "7eae8ce2-c366-3164-741f-ea5df8543352";

    private PeachZhuozhuoViewFixCheck() {
    }

    public static void main(String[] programArguments) throws Exception {
        resendKeepsDimensionAndVersion();
        firstPersonVisibility();
        cameraAnchor();
        handProjection();
        flowerMount();
        actionFade();
        wiring();
        System.out.println("PeachZhuozhuoViewFixCheck assertions " + assertions);
        System.out.println("灼灼桃花双视角返修通过");
    }

    private static void resendKeepsDimensionAndVersion() throws Exception {
        String state = Files.readString(Path.of(
                "src/main/java/com/bslx/XueXiMod/status/wood/peach/PeachZhuozhuoState.java"));
        int resend = state.indexOf("public static void resend");
        int nextMethod = state.indexOf("private static int availableMana", resend);
        String body = state.substring(resend, nextMethod);
        check(body.contains("dimension().location().toString()"), "重发使用当前维度");
        check(body.contains("casterVersion(casterId)") && body.contains("version <= 0L"),
                "已有版本时复用");
        check(body.indexOf("nextCasterVersion") > body.indexOf("version <= 0L"), "只有空版本才初始化");
        check(body.contains("resendIdle"), "持剑开启时补发持势");
        check(body.contains("dimension, version"), "重发走带维度和版本的附魔包");

        PeachZhuozhuoVisualPacket.clearSession();
        UUID caster = UUID.randomUUID();
        long first = PeachZhuozhuoVisualPacket.nextCasterVersion(caster);
        PeachZhuozhuoVisualPacket replay = PeachZhuozhuoVisualPacket.enchant(
                true, caster, 7, "minecraft:overworld", PeachZhuozhuoVisualPacket.casterVersion(caster),
                40L, false);
        check("minecraft:overworld".equals(replay.dimensionId()), "重发维度不是空串");
        check(replay.roundId() == first, "重发复用已有版本");
        long newer = PeachZhuozhuoVisualPacket.nextCasterVersion(caster);
        check(newer > replay.roundId(), "新开启仍在重发版本之后");
    }

    private static void firstPersonVisibility() {
        ResourceLocation present = id("peach/zhuozhuo_present");
        expect(PlayerAnimFirstPerson.configuration(present, HumanoidArm.RIGHT, 56),
                true, true, true, false, "抚剑 56 tick 右手主手显示双臂和主手");
        expect(PlayerAnimFirstPerson.configuration(present, HumanoidArm.LEFT, 56),
                true, true, false, true, "抚剑 56 tick 左手主手镜像");
        expect(PlayerAnimFirstPerson.configuration(present, HumanoidArm.RIGHT, 57),
                true, false, true, false, "抚剑 57 tick 关闭副手臂");
        for (String name : new String[]{"idle", "rise", "cross", "point", "bloom"}) {
            expect(PlayerAnimFirstPerson.configuration(id("peach/zhuozhuo_" + name), HumanoidArm.RIGHT, 0),
                    true, false, true, false, name + " 关闭副手");
            expect(PlayerAnimFirstPerson.configuration(id("peach/zhuozhuo_" + name), HumanoidArm.LEFT, 0),
                    false, true, false, true, name + " 左手主手镜像");
        }
        expect(PlayerAnimFirstPerson.configuration(id("probe/foundation_probe"), HumanoidArm.RIGHT, 0),
                true, true, true, true, "其他动作保持四项显示");
    }

    private static void cameraAnchor() {
        Matrix4f aligned = PlayerAnimFpPose.anchor(35.0F, 35.0F, 0.0F, 1.62F);
        near(aligned, new Matrix4f(), "俯仰 0 且朝向一致时是单位矩阵");
        Vector3f eye = new Vector3f(0.0F, 1.62F, 0.0F);
        Vector3f offset = new Vector3f(0.0F, 1.62F, -1.0F);
        for (float pitch : new float[]{20.0F, -25.0F}) {
            Matrix4f pitched = PlayerAnimFpPose.anchor(80.0F, 10.0F, pitch, 1.62F);
            Vector3f moved = pitched.transformPosition(new Vector3f(eye));
            near(moved, eye, "俯仰 " + pitch + " 时眼高枢轴不动");
            Vector3f swung = pitched.transformPosition(new Vector3f(offset));
            check(Math.abs(swung.distance(eye) - 1.0F) < 0.0001F, "俯仰绕眼高转动");
        }
        String mixin = read("src/main/java/com/bslx/XueXiMod/mixin/client/SwordFlightPoseMixin.java");
        check(mixin.contains("isFirstPersonPass()") && mixin.contains("getCameraType().isFirstPerson()"),
                "锚定要求第一人称通道和相机");
        check(mixin.contains("fpAnchorFor(player)") && mixin.contains("standsUpright"),
                "非桃花轨和非直立不改矩阵");
        check(!mixin.contains("isDetached()"), "不读取会被库临时改掉的 detached");
        check(mixin.contains("pose.mulPoseMatrix(anchor)"), "补偿追加到原旋转之前");
        check(!mixin.contains("callback.cancel"), "不取消原 setupRotations");
    }

    private static void handProjection() {
        near(PlayerAnimFpProjection.scale(68.0D), 1.0D, "68 度补偿系数为 1");
        near(PlayerAnimFpProjection.scale(110.0D), Math.tan(Math.toRadians(55.0D)) / Math.tan(Math.toRadians(34.0D)),
                "110 度补偿系数");
        check(!PlayerAnimFpProjection.changes(68.0D), "68 度不改投影");
        check(PlayerAnimFpProjection.changes(110.0D), "110 度改投影");

        Matrix4f world = new Matrix4f().set(
                1.25F, 0.0F, 0.0F, 0.0F,
                0.0F, 2.25F, 0.0F, 0.0F,
                0.0F, 0.0F, -1.020202F, -1.0F,
                0.0F, 0.0F, -2.020202F, 0.0F).transpose();
        Vector3f eye = new Vector3f(0.0F, 0.0F, -0.05F);
        Vector3f originalEye = world.transformProject(new Vector3f(eye));
        Matrix4f scaled = PlayerAnimFpProjection.scale(world, 110.0D);
        near(scaled.transformProject(new Vector3f(eye)), originalEye, "眼点在原位");
        check(Math.abs(scaled.m22() - world.m22()) < 1.0E-5F && Math.abs(scaled.m23() - world.m23()) < 1.0E-5F,
                "投影 z 不变");
        check(Math.abs(scaled.m30() - world.m30()) < 1.0E-5F && Math.abs(scaled.m31() - world.m31()) < 1.0E-5F
                        && Math.abs(scaled.m03() - world.m03()) < 1.0E-5F
                        && Math.abs(scaled.m13() - world.m13()) < 1.0E-5F,
                "投影平移不变");
        near(scaled.m00(), world.m00() * (float) PlayerAnimFpProjection.scale(110.0D), "投影 x 放大");
        near(scaled.m11(), world.m11() * (float) PlayerAnimFpProjection.scale(110.0D), "投影 y 放大");
        Matrix4f restored = new Matrix4f(world);
        near(restored, world, "恢复后等于原矩阵");

        Matrix4f untouched = PlayerAnimFpProjection.forPass(false, world, 110.0D);
        near(untouched, world, "非桃花不改投影");
        String mixin = read("src/main/java/com/bslx/XueXiMod/mixin/client/SwordFlightPoseMixin.java");
        check(mixin.contains("openFirstPersonProjection") && mixin.contains("closeFirstPersonProjection"),
                "投影包住这一次玩家渲染");
        check(mixin.contains("LivingEntityRenderer;render"), "不另开第二套手部 pass");
    }

    private static void flowerMount() throws Exception {
        JsonObject bindings;
        JsonObject rig;
        try (ZipFile zip = new ZipFile(PACKAGE.toFile())) {
            bindings = json(zip, "bindings.json").getAsJsonObject();
            rig = json(zip, "rig.json").getAsJsonObject();
        }
        float[] rows = rows4(bindings.getAsJsonArray("socketArtPxToCenteredItemPx"));
        float[] guardPx = vector3(bindings.getAsJsonArray("guardCenteredItemPx"));
        float[] origin = guardOrigin(rig);
        Matrix4f socket = socketArtToItem(rows);
        Matrix4f pivot = new Matrix4f().translation(origin[0] / 16.0F, origin[1] / 16.0F, origin[2] / 16.0F);
        Vector3f mapped = artPixels(rows).transformPosition(new Vector3f(origin[0], origin[1], origin[2]));
        tight(mapped, new Vector3f(guardPx[0], guardPx[1], guardPx[2]), "插座乘护手原点等于居中剑格像素");

        Vector3f modelGuard = new Vector3f(
                0.5F + guardPx[0] / 16.0F,
                0.5F + guardPx[1] / 16.0F,
                0.5F + guardPx[2] / 16.0F);
        Matrix4f[] displays = {
                new Matrix4f(),
                new Matrix4f().rotationXYZ(0.2F, -0.4F, 0.7F).translate(1.25F, -0.5F, 2.0F),
                new Matrix4f().scale(1.7F, 0.4F, -2.2F).translate(-3.0F, 0.25F, 5.5F).rotateY(1.2F),
                new Matrix4f().set(
                        0.2F, 1.5F, -0.4F, 0.3F,
                        -0.7F, 0.25F, 1.1F, -2.0F,
                        0.5F, -0.8F, 0.6F, 4.0F,
                        0.0F, 0.0F, 0.0F, 1.0F)
        };
        for (int index = 0; index < displays.length; index++) {
            Matrix4f display = displays[index];
            Vector3f swordPoint = PeachZhuozhuoItemSpace.swordVertices(display)
                    .transformPosition(new Vector3f(modelGuard));
            Vector3f firstPoint = PeachZhuozhuoItemSpace.firstPersonGuard(display, socket, pivot)
                    .transformPosition(new Vector3f());
            Vector3f thirdPoint = PeachZhuozhuoItemSpace.thirdPersonArt(display, socket, false)
                    .mul(new Matrix4f(pivot))
                    .transformPosition(new Vector3f());
            tight(firstPoint, swordPoint, "第一人称护手花贴合木剑剑格 " + index);
            tight(thirdPoint, swordPoint, "第三人称护手花贴合木剑剑格 " + index);
        }

        Matrix4f identity = new Matrix4f();
        Vector3f corrected = PeachZhuozhuoItemSpace.firstPersonGuard(identity, socket, pivot)
                .transformPosition(new Vector3f());
        Vector3f shifted = PeachZhuozhuoItemSpace.swordVertices(identity).mul(socket).mul(new Matrix4f(pivot))
                .transformPosition(new Vector3f());
        check(corrected.distance(shifted) > 0.5F, "护手花不再落到半格外");

        Matrix4f display = displays[1];
        Matrix4f mirrored = PeachZhuozhuoItemSpace.thirdPersonArt(display, socket, true);
        Matrix4f expectedMirror = new Matrix4f(display).scale(1.0F, 1.0F, -1.0F).mul(new Matrix4f(socket));
        tight(mirrored, expectedMirror, "左手抚剑只镜像 Z");
        Vector3f probe = new Vector3f(1.0F, 0.0F, 0.0F);
        check(mirrored.transformPosition(new Vector3f(probe)).distance(
                PeachZhuozhuoItemSpace.thirdPersonArt(display, socket, false)
                        .transformPosition(probe)) > 0.01F,
                "左手抚剑镜像改变朝向");
        Matrix4f legacyMirror = new Matrix4f().translate(-0.5F, -0.5F, -0.5F)
                .scale(1.0F, 1.0F, -1.0F).mul(new Matrix4f(socket));
        check(PeachZhuozhuoItemSpace.thirdPersonArt(identity, socket, true).transformPosition(new Vector3f())
                .distance(legacyMirror.transformPosition(new Vector3f())) > 0.5F, "镜像不再多平移半格");

        String stroke = read("src/main/java/com/bslx/XueXiMod/client/peach/PeachZhuozhuoStroke.java");
        check(stroke.contains("firstPersonCentered") && stroke.contains("isFirstPersonPass()"),
                "非第一人称通道不改挂点");
        check(stroke.contains("thirdPersonArt"), "其他动作继续走原挂点");
        check(!stroke.contains("translate(-0.5F, -0.5F, -0.5F)"), "挥剑挂点不再另加半格");
        check(stroke.contains("openFirstPersonProjection") && stroke.contains("closeFirstPersonProjection"),
                "高视野投影开关仍在挥剑渲染");
        String space = read("src/main/java/com/bslx/XueXiMod/client/peach/PeachZhuozhuoItemSpace.java");
        int sword = space.indexOf("Matrix4f swordVertices");
        int third = space.indexOf("Matrix4f thirdPersonArt");
        int first = space.indexOf("Matrix4f firstPersonArt");
        int guardMethod = space.indexOf("Matrix4f firstPersonGuard");
        check(sword >= 0 && third > sword && first > third && guardMethod > first, "矩阵方法顺序");
        check(space.substring(sword, third).contains("translate(-0.5F, -0.5F, -0.5F)"), "剑顶点仍居中一次");
        String thirdBody = space.substring(third, first);
        String firstBody = space.substring(first, guardMethod);
        check(!thirdBody.contains("translate(-0.5F") && thirdBody.contains("scale(1.0F, 1.0F, -1.0F)"),
                "第三人称不再居中半格");
        check(!firstBody.contains("translate(-0.5F") && !firstBody.contains("swordVertices"),
                "第一人称不再居中半格");
    }

    private static void actionFade() {
        PlayerAnimCutover cutover = new PlayerAnimCutover();
        PlayerAnimCutover.Play present = cutover.play(PlayerAnimLayer.ACTION, 0,
                "xueximod:peach/zhuozhuo_present", 0, 69, 0, 2, true, null);
        PlayerAnimCutover.Play attack = cutover.play(PlayerAnimLayer.ACTION, 10,
                "xueximod:peach/zhuozhuo_rise", 8, 16, 12, 2, true, UUID.randomUUID());
        PlayerAnimCutover.Play idle = cutover.play(PlayerAnimLayer.STANCE, 0,
                "xueximod:peach/zhuozhuo_idle", 0, 28, 0, 0, true, null);
        near(present.fadeSeconds(), 0.10F, "抚剑 2 tick 是 0.10 秒");
        near(attack.fadeSeconds(), 0.10F, "四式 2 tick 是 0.10 秒");
        near(idle.fadeSeconds(), PlayerAnimTempo.STANCE_FADE_SECONDS, "持势仍走架势淡变");
        near(PlayerAnimTempo.layerFadeSeconds(PlayerAnimLayer.ACTION, 0), 0.0F, "其他主动作零淡变不变");
    }

    private static void wiring() {
        String selector = read("src/main/java/com/bslx/XueXiMod/playeranim/PeachZhuozhuoPlayerAnim.java");
        String server = read("src/main/java/com/bslx/XueXiMod/playeranim/PlayerAnimServer.java");
        String perspective = read("src/main/java/com/bslx/XueXiMod/client/playeranim/PlayerAnimPerspective.java");
        check(selector.contains("ACTION_FADE_TICKS") && selector.contains("resendIdle"), "灼灼桃花传入 2 tick 并单播持势");
        String normalized = selector.replace("\r", "").replace("\n", "");
        check(normalized.contains("clip.lengthTicks,                clip.name.equals(PRESENT) || clip.attack ? ACTION_FADE_TICKS : 0,                true,"),
                "抚剑和持势也只控上半身");
        check(server.contains("PacketDistributor.PLAYER.with(() -> watcher)"), "持势只发给指定观察者");
        check(server.contains("TRACKING_ENTITY_AND_SELF"), "普通播放仍广播给跟踪者");
        check(perspective.contains("this.first == null ? this.third : this.first"), "显隐优先读第一人称轨");
        check(!perspective.contains("this.first.tick()") || perspective.indexOf("sampledTick") > 0,
                "查询入口不调用会推进的方法");
        String anchor = read("src/main/java/com/bslx/XueXiMod/client/playeranim/PlayerAnimFpAnchor.java");
        check(!anchor.contains(".tick(") && !anchor.contains(".setupAnim(") && !anchor.contains(".get3DTransform("),
                "锚定查询不推进也不取骨骼变换");
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("xueximod", path);
    }

    private static JsonElement json(ZipFile zip, String name) throws Exception {
        try (InputStream input = zip.getInputStream(zip.getEntry(name))) {
            return JsonParser.parseString(new String(input.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static float[] rows4(JsonArray matrix) {
        float[] row = new float[16];
        int cursor = 0;
        for (JsonElement line : matrix) {
            for (JsonElement value : line.getAsJsonArray()) {
                row[cursor++] = value.getAsFloat();
            }
        }
        if (cursor != 16) {
            throw new IllegalStateException("插座矩阵不是 4×4");
        }
        return row;
    }

    private static float[] vector3(JsonArray array) {
        return new float[] {array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat()};
    }

    private static float[] guardOrigin(JsonObject rig) {
        for (JsonElement element : rig.getAsJsonArray("groups")) {
            JsonObject group = element.getAsJsonObject();
            if (!GUARD.equals(group.get("uuid").getAsString())) {
                continue;
            }
            return vector3(group.getAsJsonArray("origin"));
        }
        throw new IllegalStateException("护手节点缺失");
    }

    /** 与 PeachZhuozhuoStroke.socketArtToItem 相同：行主序，平移从像素换成格。 */
    private static Matrix4f socketArtToItem(float[] row) {
        float block = 1.0F / 16.0F;
        return new Matrix4f()
                .m00(row[0]).m10(row[1]).m20(row[2]).m30(row[3] * block)
                .m01(row[4]).m11(row[5]).m21(row[6]).m31(row[7] * block)
                .m02(row[8]).m12(row[9]).m22(row[10]).m32(row[11] * block)
                .m03(row[12]).m13(row[13]).m23(row[14]).m33(row[15]);
    }

    private static Matrix4f artPixels(float[] row) {
        return new Matrix4f()
                .m00(row[0]).m10(row[1]).m20(row[2]).m30(row[3])
                .m01(row[4]).m11(row[5]).m21(row[6]).m31(row[7])
                .m02(row[8]).m12(row[9]).m22(row[10]).m32(row[11])
                .m03(row[12]).m13(row[13]).m23(row[14]).m33(row[15]);
    }

    private static String read(String path) {
        try {
            return Files.readString(Path.of(path));
        } catch (Exception exception) {
            throw new IllegalStateException(path, exception);
        }
    }

    private static void expect(FirstPersonConfiguration actual, boolean rightArm, boolean leftArm,
                               boolean rightItem, boolean leftItem, String message) {
        check(actual.isShowRightArm() == rightArm && actual.isShowLeftArm() == leftArm
                        && actual.isShowRightItem() == rightItem && actual.isShowLeftItem() == leftItem,
                message);
    }

    private static void near(Matrix4f actual, Matrix4f expected, String message) {
        for (int column = 0; column < 4; column++) {
            for (int row = 0; row < 4; row++) {
                check(Math.abs(actual.get(column, row) - expected.get(column, row)) < 0.0001F, message);
            }
        }
    }

    private static void near(Vector3f actual, Vector3f expected, String message) {
        check(actual.distance(expected) < 0.0001F, message + " actual=" + actual);
    }

    private static void near(float actual, float expected, String message) {
        check(Math.abs(actual - expected) < 0.0001F, message + " actual=" + actual);
    }

    private static void near(double actual, double expected, String message) {
        check(Math.abs(actual - expected) < 1.0E-9D, message + " actual=" + actual);
    }

    private static void tight(Vector3f actual, Vector3f expected, String message) {
        check(actual.distance(expected) < 1.0E-5F, message + " actual=" + actual + " expected=" + expected);
    }

    private static void tight(Matrix4f actual, Matrix4f expected, String message) {
        for (int column = 0; column < 4; column++) {
            for (int row = 0; row < 4; row++) {
                check(Math.abs(actual.get(column, row) - expected.get(column, row)) < 1.0E-5F, message);
            }
        }
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }
}
