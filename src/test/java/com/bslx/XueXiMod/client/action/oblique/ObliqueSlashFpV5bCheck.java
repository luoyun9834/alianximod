package com.bslx.XueXiMod.client.action.oblique;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * 离线核对 v5 B。过中时间由正式网格、骨骼和确认预览相机实际算出，不用归档毫秒倒推。
 * 不启动客户端，也不把编辑器预览当成游戏实测。
 */
public final class ObliqueSlashFpV5bCheck {
    private static final Path ROOT = Path.of("D:/alianximod");
    private static final Path SOURCE = ROOT.resolve(
            "docs/资源库/动画/剑术/第一人称斩击_v5B/source/slash-tempo.bbmodel");
    private static final Path ACTION = ROOT.resolve(
            "src/main/resources/assets/xueximod/actions/oblique_slash_fp_v5b.json");

    private ObliqueSlashFpV5bCheck() {
    }

    public static void main(String[] arguments) throws Exception {
        require("EFDF93F0549A2F8E537045C541F8D2FD2D777777180711CC28087F6933DB38E0".equals(sha256(SOURCE)),
                "正式工程摘要不符");
        JsonObject root = JsonParser.parseString(Files.readString(ACTION, StandardCharsets.UTF_8)).getAsJsonObject();
        require(root.get("sourceSha256").getAsString().equals(sha256(SOURCE)), "运行轨没有指向同版工程");
        require(root.get("lengthSeconds").getAsFloat() == 0.55F, "时长不是 550 ms");
        require(root.get("actionSamples").getAsInt() == 33, "动作采样不是 33");
        JsonArray bones = root.getAsJsonArray("bones");
        require(bones.size() == 36, "共同骨骼数量不是 36");
        JsonObject upper = bone(bones, "FP_R_upper");
        JsonArray rotation = upper.getAsJsonArray("rotation");
        require(rotation.size() == 58, "上臂采样不是 58");
        require(rotation.get(0).getAsJsonArray().get(0).getAsFloat() == 0.0F, "手轨没有从 0 开始");
        require(rotation.get(rotation.size() - 1).getAsJsonArray().get(0).getAsFloat() == 0.55F, "手轨没有收到 550 ms");
        int distinct = 0;
        float previous = -1.0F;
        for (int sample = 0; sample < 33; sample++) {
            float[] value = sample(rotation, sample / 60.0F);
            float signature = value[0] + value[1] * 0.01F + value[2] * 0.0001F;
            if (Math.abs(signature - previous) > 1.0E-4F) {
                distinct += 1;
                previous = signature;
            }
        }
        require(distinct == 33, "33 个动作采样有重复姿态");
        float[] reset = sample(rotation, 0.55F);
        float[] beforeReset = sample(rotation, 32.0F / 60.0F);
        require(Math.abs(reset[0] - beforeReset[0]) > 0.01F, "复位端点被当成第 34 个动作帧");
        JsonObject project = JsonParser.parseString(Files.readString(SOURCE, StandardCharsets.UTF_8)).getAsJsonObject();
        calibrate(project, bones);
        JsonArray cards = root.getAsJsonArray("hitCards");
        float[] windows = {0.0F, 0.02F, 0.06F, 0.10F, 0.14F};
        require(cards.size() == 4, "命中反馈不是四格");
        for (int cardIndex = 0; cardIndex < 4; cardIndex++) {
            JsonObject card = cards.get(cardIndex).getAsJsonObject();
            require(card.get("startSeconds").getAsFloat() == windows[cardIndex]
                    && card.get("endSeconds").getAsFloat() == windows[cardIndex + 1],
                    "命中四格不是 20/40/40/40 ms");
        }
        String mixin = Files.readString(ROOT.resolve(
                "src/main/java/com/bslx/XueXiMod/mixin/client/ItemInHandRendererActionMixin.java"),
                StandardCharsets.UTF_8);
        int spaceCut = mixin.indexOf("SpaceCutScope.push");
        int oblique = mixin.indexOf("ObliqueSlashFpViews.active(player, partialTick)");
        int cooperative = mixin.indexOf("CooperativeActionViews.holds");
        require(spaceCut >= 0 && spaceCut < oblique && oblique < cooperative, "第一人称入口顺序不对");
        require(mixin.contains("ObliqueSlashFpViews.claimDraw"), "接管没有按同一 partialTick 只提交一次");
        require(mixin.contains("ObliqueSlashFpViews.beginHandBatch"), "手部批次开始没有重置去重");
        String firstPerson = Files.readString(ROOT.resolve(
                "src/main/java/com/bslx/XueXiMod/client/action/oblique/ObliqueSlashFirstPerson.java"),
                StandardCharsets.UTF_8);
        require(!firstPerson.contains("-1.501"), "右手仍在下移 1.501");
        require(firstPerson.contains("ObliqueSlashFpMath.cameraColumns")
                && firstPerson.contains("ObliqueSlashFpMath.itemUnitScale")
                && firstPerson.contains("ObliqueSlashFpMath.poses"), "绘制没有使用同一套相机和物品数学");
        String family = Files.readString(ROOT.resolve(
                "src/main/java/com/bslx/XueXiMod/shu/technique/release/cooperative/FamilyExecutionService.java"),
                StandardCharsets.UTF_8);
        int published = family.indexOf("note(PerfCounter.COOPERATIVE_PUBLISHES)");
        int cueIndex = family.indexOf("ObliqueSlashFpCue.start");
        require(published >= 0 && cueIndex > published,
                "第一人称起播没有放在成功发布之后");
        System.out.println("family indexes " + published + " " + cueIndex);
        String cue = Files.readString(ROOT.resolve(
                "src/main/java/com/bslx/XueXiMod/shu/technique/release/cooperative/ObliqueSlashFpCue.java"),
                StandardCharsets.UTF_8);
        require(cue.contains("ReleaseGateKind.IMMEDIATE"), "缺少立即门");
        require(cue.contains("recipe.cooperationRequested()"), "缺少未请求协同");
        require(cue.contains("CooperativeTechniqueIds.OBLIQUE_SLASH"), "缺少斩击编号");
        require(cue.contains("HitVerdict.DAMAGE_ACCEPTED"), "缺少正伤");
        require(!firstPerson.contains("drawHits") && !firstPerson.contains("placedSparks"),
                "命中卡片仍画在手部通道里");
        String hitRenderer = Files.readString(ROOT.resolve(
                "src/main/java/com/bslx/XueXiMod/client/action/oblique/ObliqueSlashFpHitRenderer.java"),
                StandardCharsets.UTF_8);
        require(hitRenderer.contains("RenderLevelStageEvent.Stage.AFTER_ENTITIES")
                && hitRenderer.contains("isFirstPerson()")
                && hitRenderer.contains("event.getCamera().rotation()")
                && hitRenderer.contains("ObliqueSlashFpMath.facingCorners"), "命中卡片没有用世界阶段的游戏相机");
        require(!hitRenderer.contains("65"), "命中卡片写死了预览视野");
        String views = Files.readString(ROOT.resolve(
                "src/main/java/com/bslx/XueXiMod/client/action/oblique/ObliqueSlashFpViews.java"),
                StandardCharsets.UTF_8);
        int startKind = views.indexOf("ObliqueSlashFpS2CPacket.START");
        int recorded = views.indexOf("hits.record");
        require(startKind >= 0 && recorded > startKind
                && !views.substring(startKind, recorded).contains("hits.clear()"), "下一次起播清掉了已收到的卡片");
        require(family.contains("manualPlayerRelease") && family.contains("ObliqueSlashFpCue.soloOblique"),
                "成功发布没有要求手动来源");
        String router = Files.readString(ROOT.resolve(
                "src/main/java/com/bslx/XueXiMod/network/CooperativeCastRouter.java"), StandardCharsets.UTF_8);
        require(router.contains("openBuild(player, skill, weapon, skillSlot, build, true, null, true)"),
                "手动入口没有把来源传进去");
        require(router.contains("openBuild(player, skill, weapon, 0, build, false, fundedBudget.receipt, false)"),
                "自动入口被默认打开了第一人称");
        String automatic = Files.readString(ROOT.resolve(
                "src/main/java/com/bslx/XueXiMod/network/AutomaticRound.java"), StandardCharsets.UTF_8);
        require(!automatic.contains("ObliqueSlashFpCue"), "自动轮直接触发了斩击第一人称");
        require(cue.contains("reportedTargets.add(targetId)"), "同一目标会重复发包");
        require(cue.contains("contactMark") && cue.contains("mark.offset()"), "回调没有使用当拍存下的偏移");
        require(!cue.contains("target.position()"), "回调仍按结算时的目标位置重算偏移");
        String tally = Files.readString(ROOT.resolve(
                "src/main/java/com/bslx/XueXiMod/shu/technique/release/ReleaseBatch.java"),
                StandardCharsets.UTF_8);
        require(tally.contains("ObliqueSlashFpMath.relativeOffset") && tally.contains("contactMarks.putIfAbsent"),
                "世界点和当拍偏移没有写在同一条记录里");
        checkCardDirection(project, cards);
        checkHits();
        checkClock();
        checkContact();
        checkProjection();
        System.out.println("oblique slash v5b offline check passed");
    }

    private static void checkHits() {
        ObliqueSlashFpHitBook book = new ObliqueSlashFpHitBook();
        UUID castId = UUID.randomUUID();
        UUID firstTarget = UUID.randomUUID();
        UUID secondTarget = UUID.randomUUID();
        require(!book.record(castId, firstTarget, 1, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, true, 5.04D),
                "没有起播却记了命中");
        book.start(castId, 5.04D, ObliqueSlashFpMath.retainTicks(60));
        require(book.record(castId, firstTarget, 1, 4.0D, 2.0D, 1.0D, 3.0D, 1.0D, 0.0D, true, 5.04D),
                "正伤没有记下");
        ObliqueSlashFpHitBook.Spark spark = book.sparks().get(0);
        float ageAtReceipt = ObliqueSlashFpHitBook.ageSeconds(spark, 5.04D);
        float ageBeforeEnd = ObliqueSlashFpHitBook.ageSeconds(spark, 5.179D);
        float ageAtEnd = ObliqueSlashFpHitBook.ageSeconds(spark, 5.18D);
        System.out.println("receipt age ms " + ageAtReceipt * 1000.0F
                + " before 140 ms " + ageBeforeEnd * 1000.0F
                + " at 140 ms " + ageAtEnd * 1000.0F);
        require(Math.abs(ageAtReceipt) < 0.001F, "收包后立刻采样不是从 0 附近开始");
        require(book.visibleCount(5.179D) == 1, "140 ms 之前卡片被截断");
        require(book.visibleCount(5.18D) == 0, "140 ms 边界之后卡片还留着");
        require(!book.record(castId, firstTarget, 1, 9.0D, 9.0D, 9.0D, 0.0D, 0.0D, 0.0D, true, 5.04D),
                "同一施法同一目标记了两次");
        require(book.record(castId, secondTarget, 2, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, false, 5.04D),
                "第二个目标没有记下");
        require(book.visibleCount(5.04D) == 2, "多个目标没有同时留下");
        book.start(UUID.randomUUID(), 5.05D, ObliqueSlashFpMath.retainTicks(4));
        book.expire(5.05D);
        require(book.visibleCount(5.05D) == 2, "下一次起播截断了已收到的卡片");
        book.clear();
        require(book.visibleCount(5.05D) == 0, "换世界或退出后卡片还在");
        int retained = ObliqueSlashFpMath.retainTicks(60);
        System.out.println("retain ticks for 60 tick life " + retained);
        ObliqueSlashFpHitBook longLife = new ObliqueSlashFpHitBook();
        longLife.start(castId, 0.0D, retained);
        require(longLife.record(castId, firstTarget, 1, 1.0D, 0.0D, 0.0D, 0.25D, 0.0D, 0.0D, true, 41.0D / 20.0D),
                "60 刻寿命在第 41 刻的命中没有留下");
        require(!longLife.record(castId, secondTarget, 2, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, false,
                (retained + 1.0D) / 20.0D), "超过寿命、结算和余量仍接受命中");
        double[] offset = ObliqueSlashFpMath.relativeOffset(10.0D, 2.5D, -3.0D, 8.0D, 1.0D, -4.0D);
        double shown = ObliqueSlashFpMath.follow(16.0D, 18.0D, 0.5F, offset[0]);
        double late = ObliqueSlashFpMath.follow(16.0D, 18.0D, 0.5F, 10.0D - 18.0D);
        System.out.println("contact offset " + offset[0] + "," + offset[1] + "," + offset[2]
                + " shown " + shown + " late subtraction " + late);
        require(Math.abs(offset[0] - 2.0D) < 1.0E-9D && Math.abs(offset[1] - 1.5D) < 1.0E-9D
                && Math.abs(offset[2] - 1.0D) < 1.0E-9D, "当拍偏移不是世界点减接触位置");
        require(Math.abs(shown - 19.0D) < 1.0E-9D, "客户端没有把当拍偏移加到插值位置");
        require(Math.abs(shown - late) > 1.0D, "移动后重算的偏移和当拍偏移相同");
        double followed = ObliqueSlashFpMath.follow(0.0D, 10.0D, 0.25F, 1.5D);
        require(Math.abs(followed - 4.0D) < 1.0E-9D, "受击点没有跟着目标做正常插值");
        long sameTime = ObliqueSlashFpMath.drawToken(7, 80L, 0.25F);
        ObliqueSlashFpViews.beginHandBatch();
        require(ObliqueSlashFpMath.claimDraw(sameTime), "第一个手部批次没有提交");
        require(!ObliqueSlashFpMath.claimDraw(sameTime), "同一批次提交了第二次");
        ObliqueSlashFpViews.beginHandBatch();
        require(ObliqueSlashFpMath.claimDraw(sameTime), "相同时间的下一个手部批次没有重新提交");
        require(!ObliqueSlashFpMath.claimDraw(sameTime), "第二个手部批次里重复提交");
    }

    private static void checkClock() {
        double[] now = {5.04D};
        boolean[] paused = {false};
        double[] held = {5.04D};
        ObliqueSlashFpViews.useClock(() -> {
            if (paused[0]) {
                return held[0];
            }
            held[0] = now[0];
            return now[0];
        });
        float sameFrame = ObliqueSlashFpMath.elapsedSeconds(5.04D, ObliqueSlashFpViews.nowSeconds());
        now[0] = 5.04D + 1.0D / 60.0D;
        float nextFrame = ObliqueSlashFpMath.elapsedSeconds(5.04D, ObliqueSlashFpViews.nowSeconds());
        paused[0] = true;
        now[0] += 1.0D;
        float pausedFrame = ObliqueSlashFpMath.elapsedSeconds(5.04D, ObliqueSlashFpViews.nowSeconds());
        paused[0] = false;
        now[0] = 5.04D + 0.55D;
        float handEnd = ObliqueSlashFpMath.elapsedSeconds(5.04D, ObliqueSlashFpViews.nowSeconds());
        now[0] = 5.04D + 0.140D;
        float cardEnd = ObliqueSlashFpMath.elapsedSeconds(5.04D, ObliqueSlashFpViews.nowSeconds());
        ObliqueSlashFpViews.useClock(null);
        System.out.println("same display frame ms " + sameFrame * 1000.0F
                + " next frame ms " + nextFrame * 1000.0F
                + " paused ms " + pausedFrame * 1000.0F
                + " hand end ms " + handEnd * 1000.0F
                + " card end ms " + cardEnd * 1000.0F);
        require(Math.abs(sameFrame) < 0.001F, "同一显示帧收包和渲染不是 0 ms");
        require(Math.abs(nextFrame - 1.0F / 60.0F) < 0.0005F, "下一帧没有只计真实帧间隔");
        require(Math.abs(pausedFrame - nextFrame) < 0.0005F, "暂停后视觉时间仍在前进");
        require(Math.abs(handEnd - 0.55F) < 0.0005F, "550 ms 手轨边界不对");
        require(Math.abs(cardEnd - 0.14F) < 0.0005F, "140 ms 卡片边界不对");
    }

    private static void checkContact() {
        double[] shifted = contact(1.0D, 64.0D, -2.0D);
        double[] origin = contact(0.0D, 0.0D, 0.0D);
        double[] front = ObliqueSlashFpMath.contactPoint(
                0.0D, 1.0D, 0.0D, 0.0D, 0.0D, 1.0D, 35.0D, 3.0D, 5.0D, 0.5D,
                -0.3D, 0.0D, 0.5D, 0.3D, 1.8D, 1.1D);
        double[] approximate = ObliqueSlashFpMath.contactPoint(
                0.0D, 1.0D, -8.0D, 0.0D, 0.0D, 1.0D, 35.0D, 3.0D, 5.0D, 0.5D,
                -0.3D, 0.0D, 0.5D, 0.3D, 1.8D, 1.1D);
        double[] shiftedDelta = {
                shifted[0] - origin[0] - 1.0D, shifted[1] - origin[1] - 64.0D, shifted[2] - origin[2] + 2.0D};
        double[] local = slab(origin, 0.0D, 1.0D, 0.0D);
        System.out.println("review contact " + text(origin) + " front " + text(front)
                + " approximate " + text(approximate)
                + " slab depth " + local[0] + " across " + local[1] + " thickness " + local[2]
                + " translation delta " + shiftedDelta[0] + "," + shiftedDelta[1] + "," + shiftedDelta[2]);
        require(onTargetSurface(origin, -1.3D, 0.0D, -0.3D, -0.7D, 1.8D, 0.3D),
                "相交例的接触点不在目标表面");
        require(Math.abs(local[2]) <= 0.25D + 1.0E-6D && Math.abs(local[0]) <= 1.5D + 1.0E-6D
                && Math.abs(local[1]) <= 2.5D + 1.0E-6D,
                "相交例的接触点离开斜盒中轴超过 0.25");
        require(onTargetSurface(front, -0.3D, 0.0D, 0.5D, 0.3D, 1.8D, 1.1D),
                "正面目标的接触点不在迎向表面");
        require(Math.abs(approximate[2] - 0.5D) < 1.0E-6D && Math.abs(approximate[0]) <= 0.3D
                && approximate[1] >= 0.0D && approximate[1] <= 1.8D, "仅近似时没有回到最近外表点");
        require(Math.abs(shiftedDelta[0]) < 1.0E-6D && Math.abs(shiftedDelta[1]) < 1.0E-6D
                && Math.abs(shiftedDelta[2]) < 1.0E-6D, "坐标平移后相对接触点改变");
    }

    private static double[] contact(double shiftX, double shiftY, double shiftZ) {
        return ObliqueSlashFpMath.contactPoint(
                shiftX, 1.0D + shiftY, shiftZ, 0.0D, 0.0D, 1.0D, 35.0D, 3.0D, 5.0D, 0.5D,
                shiftX - 1.3D, shiftY, -0.3D + shiftZ, shiftX - 0.7D, 1.8D + shiftY, 0.3D + shiftZ);
    }

    private static boolean onTargetSurface(double[] point, double minX, double minY, double minZ,
                                             double maxX, double maxY, double maxZ) {
        boolean insideX = point[0] >= minX - 1.0E-6D && point[0] <= maxX + 1.0E-6D;
        boolean insideY = point[1] >= minY - 1.0E-6D && point[1] <= maxY + 1.0E-6D;
        boolean insideZ = point[2] >= minZ - 1.0E-6D && point[2] <= maxZ + 1.0E-6D;
        boolean faceX = Math.abs(point[0] - minX) <= 1.0E-5D || Math.abs(point[0] - maxX) <= 1.0E-5D;
        boolean faceY = Math.abs(point[1] - minY) <= 1.0E-5D || Math.abs(point[1] - maxY) <= 1.0E-5D;
        boolean faceZ = Math.abs(point[2] - minZ) <= 1.0E-5D || Math.abs(point[2] - maxZ) <= 1.0E-5D;
        return insideX && insideY && insideZ && (faceX || faceY || faceZ);
    }

    private static double[] slab(double[] point, double centerX, double centerY, double centerZ) {
        double radians = Math.toRadians(35.0D);
        double cosine = Math.cos(radians);
        double sine = Math.sin(radians);
        double offsetX = point[0] - centerX;
        double offsetY = point[1] - centerY;
        double offsetZ = point[2] - centerZ;
        return new double[] {
                offsetZ,
                offsetX * cosine + offsetY * sine,
                offsetX * -sine + offsetY * cosine
        };
    }

    private static String text(double[] value) {
        return value[0] + "," + value[1] + "," + value[2];
    }

    private static void checkCardDirection(JsonObject project, JsonArray cards) {
        int width = 160;
        for (JsonElement textureElement : project.getAsJsonArray("textures")) {
            JsonObject texture = textureElement.getAsJsonObject();
            if ("2".equals(texture.get("id").getAsString())) {
                width = texture.get("width").getAsInt();
            }
        }
        for (int cardIndex = 0; cardIndex < cards.size(); cardIndex++) {
            JsonArray south = elementNamed(project, "ink_1_" + cardIndex)
                    .getAsJsonObject("faces").getAsJsonObject("south").getAsJsonArray("uv");
            float sourceLeft = south.get(0).getAsFloat() / width;
            float sourceRight = south.get(2).getAsFloat() / width;
            JsonObject card = cards.get(cardIndex).getAsJsonObject();
            float screenLeft = ObliqueSlashFpMath.facingCardU(
                    card.get("u0").getAsFloat(), card.get("u1").getAsFloat(), true);
            float screenRight = ObliqueSlashFpMath.facingCardU(
                    card.get("u0").getAsFloat(), card.get("u1").getAsFloat(), false);
            System.out.println("card " + cardIndex + " screen u " + screenLeft + " " + screenRight
                    + " south u " + sourceLeft + " " + sourceRight);
            require(screenLeft < screenRight, "卡片屏幕 UV 仍然左右反");
            require(Math.abs(screenLeft - sourceLeft) < 1.0E-4F && Math.abs(screenRight - sourceRight) < 1.0E-4F,
                    "卡片左右和原预览朝向不一致");
        }
    }

    private static JsonObject elementNamed(JsonObject project, String name) {
        for (JsonElement element : project.getAsJsonArray("elements")) {
            JsonObject cube = element.getAsJsonObject();
            if (name.equals(cube.get("name").getAsString())) {
                return cube;
            }
        }
        throw new IllegalStateException("缺少原片 " + name);
    }

    private static void checkProjection() {
        float[] level = ObliqueSlashFpMath.cameraForward(0.0F, 0.0F);
        float[] turned = ObliqueSlashFpMath.cameraForward(140.0F, -32.0F);
        require(faces(level, 0.0F, 0.0F), "平视时卡片没有正对游戏相机");
        require(faces(turned, 140.0F, -32.0F), "斜向看时卡片没有正对游戏相机");
        float wide = ObliqueSlashFpMath.verticalNdc(0.4F, -4.0F, 70.0F);
        float narrow = ObliqueSlashFpMath.verticalNdc(0.4F, -4.0F, 30.0F);
        require(Math.abs(narrow) > Math.abs(wide) && Math.abs(wide - narrow) > 0.2F, "玩家视野没有改变卡片的投影大小");
    }

    private static boolean faces(float[] forward, float yawDegrees, float pitchDegrees) {
        float[] quaternion = ObliqueSlashFpMath.cameraQuaternion(yawDegrees, pitchDegrees);
        float centerX = forward[0] * 4.0F;
        float centerY = forward[1] * 4.0F;
        float centerZ = forward[2] * 4.0F;
        float[] centerView = ObliqueSlashFpMath.gameView(centerX, centerY, centerZ, yawDegrees, pitchDegrees);
        if (Math.abs(centerView[0]) > 1.0E-3F || Math.abs(centerView[1]) > 1.0E-3F || centerView[2] >= -1.0F) {
            return false;
        }
        float[][] corners = ObliqueSlashFpMath.facingCorners(centerX, centerY, centerZ, quaternion, 0.39F, 0.285F);
        float[] left = ObliqueSlashFpMath.gameView(corners[0][0], corners[0][1], corners[0][2], yawDegrees, pitchDegrees);
        float[] right = ObliqueSlashFpMath.gameView(corners[1][0], corners[1][1], corners[1][2], yawDegrees, pitchDegrees);
        if (left[0] >= -0.1F || right[0] <= 0.1F || left[1] <= 0.1F) {
            return false;
        }
        for (float[] corner : corners) {
            float[] viewed = ObliqueSlashFpMath.gameView(corner[0], corner[1], corner[2], yawDegrees, pitchDegrees);
            if (Math.abs(viewed[2] - centerView[2]) > 0.02F) {
                return false;
            }
        }
        float normalX = (corners[1][1] - corners[0][1]) * (corners[3][2] - corners[0][2])
                - (corners[1][2] - corners[0][2]) * (corners[3][1] - corners[0][1]);
        float normalY = (corners[1][2] - corners[0][2]) * (corners[3][0] - corners[0][0])
                - (corners[1][0] - corners[0][0]) * (corners[3][2] - corners[0][2]);
        float normalZ = (corners[1][0] - corners[0][0]) * (corners[3][1] - corners[0][1])
                - (corners[1][1] - corners[0][1]) * (corners[3][0] - corners[0][0]);
        return normalX * forward[0] + normalY * forward[1] + normalZ * forward[2] > 0.0F;
    }

    private static void calibrate(JsonObject project, JsonArray bones) throws Exception {
        JsonObject editor = project.getAsJsonObject("editor_state").getAsJsonObject("previews").getAsJsonObject("main");
        System.out.println("editor camera position " + editor.get("position") + " target " + editor.get("target"));
        System.out.println("preview camera eye " + ObliqueSlashFpMath.EYE_X + "," + ObliqueSlashFpMath.EYE_Y + ","
                + ObliqueSlashFpMath.EYE_Z + " look " + ObliqueSlashFpMath.LOOK_X + "," + ObliqueSlashFpMath.LOOK_Y
                + "," + ObliqueSlashFpMath.LOOK_Z);
        float[] gripLocal = gripLocal(project);
        float[] tipLocal = tipLocal(project);
        System.out.println("mesh grip local " + text(gripLocal) + " tip local " + text(tipLocal));
        float[] gripItem = ObliqueSlashFpMath.itemLocal(
                ObliqueSlashFpMath.GRIP_PIXEL_X, ObliqueSlashFpMath.GRIP_PIXEL_Y, ObliqueSlashFpMath.GRIP_PIXEL_Z);
        float[] tipItem = ObliqueSlashFpMath.itemLocal(
                ObliqueSlashFpMath.GRIP_PIXEL_X + gripShift(tipLocal[0]),
                ObliqueSlashFpMath.GRIP_PIXEL_Y + gripShift(tipLocal[1]),
                ObliqueSlashFpMath.GRIP_PIXEL_Z + gripShift(tipLocal[2]));
        require(distance(gripItem, gripLocal) < 1.0E-3F, "烘焙握点没有落到铁剑网格柄心");
        require(distance(tipItem, tipLocal) < 1.0E-3F, "烘焙剑尖没有落到铁剑网格尖端");
        require(distance(gripLocal, tipLocal) > 1.0F, "尖端被握柄原点代替");
        int sword = index(bones, "FP_iron_sprite__grip_px_3_12");
        float meshLength = distance(gripLocal, tipLocal);
        float[] gripView = viewOf(bones, sword, gripLocal, 0.10F, false);
        float[] tipView = viewOf(bones, sword, tipLocal, 0.10F, false);
        require(Math.abs(distance(gripView, tipView) * ObliqueSlashFpMath.MODEL_UNITS_PER_BLOCK - meshLength) < 1.0E-3F,
                "手部相机改变了剑的长度");
        float[] mirrored = viewOf(bones, sword, tipLocal, 0.10F, true);
        require(Math.abs(mirrored[0] + tipView[0]) < 1.0E-4F && Math.abs(mirrored[1] - tipView[1]) < 1.0E-4F
                && Math.abs(mirrored[2] - tipView[2]) < 1.0E-4F, "左手镜像动到了 Y 或 Z");
        float[] above = ObliqueSlashFpMath.viewPoint(0.0F, 30.0F, -10.0F, false);
        require(above[1] > 0.0F && above[2] < 0.0F, "眼点上方或视轴前方被翻到了错误一侧");
        float[] columns = ObliqueSlashFpMath.cameraColumns();
        float sampleX = 4.0F;
        float sampleY = 30.0F;
        float sampleZ = -12.0F;
        float offsetX = sampleX - ObliqueSlashFpMath.EYE_X;
        float offsetY = sampleY - ObliqueSlashFpMath.EYE_Y;
        float offsetZ = sampleZ - ObliqueSlashFpMath.EYE_Z;
        float[] expected = ObliqueSlashFpMath.viewPoint(sampleX, sampleY, sampleZ, false);
        float[] multiplied = new float[] {
                (columns[0] * offsetX + columns[1] * offsetY + columns[2] * offsetZ)
                        / ObliqueSlashFpMath.MODEL_UNITS_PER_BLOCK,
                (columns[3] * offsetX + columns[4] * offsetY + columns[5] * offsetZ)
                        / ObliqueSlashFpMath.MODEL_UNITS_PER_BLOCK,
                (columns[6] * offsetX + columns[7] * offsetY + columns[8] * offsetZ)
                        / ObliqueSlashFpMath.MODEL_UNITS_PER_BLOCK
        };
        require(distance(expected, multiplied) < 1.0E-5F, "绘制矩阵的列和视点公式不一致");
        String renderer = Files.readString(ROOT.resolve(
                "src/main/java/com/bslx/XueXiMod/client/action/oblique/ObliqueSlashFirstPerson.java"),
                StandardCharsets.UTF_8);
        require(renderer.contains("columns[0], columns[3], columns[6]"), "绘制没有按列写入相机矩阵");
        Float gripCross = null;
        Float tipCross = null;
        float previousGrip = viewOf(bones, sword, gripLocal, 0.0F, false)[0];
        float previousTip = viewOf(bones, sword, tipLocal, 0.0F, false)[0];
        for (int millis = 1; millis <= 550; millis++) {
            float seconds = millis / 1000.0F;
            float gripX = viewOf(bones, sword, gripLocal, seconds, false)[0];
            float tipX = viewOf(bones, sword, tipLocal, seconds, false)[0];
            if (gripCross == null && crossed(previousGrip, gripX)) {
                gripCross = crossedAt((millis - 1) / 1000.0F, seconds, previousGrip, gripX);
            }
            if (tipCross == null && crossed(previousTip, tipX)) {
                tipCross = crossedAt((millis - 1) / 1000.0F, seconds, previousTip, tipX);
            }
            previousGrip = gripX;
            previousTip = tipX;
        }
        require(gripCross != null && tipCross != null, "握柄或剑尖没有经过画面纵中线");
        float[] gripAtCross = viewOf(bones, sword, gripLocal, gripCross, false);
        float[] tipAtOwnCross = viewOf(bones, sword, tipLocal, tipCross, false);
        require(gripAtCross[2] < 0.0F && tipAtOwnCross[2] < 0.0F, "过中时剑不在视轴前方");
        require(gripCross < tipCross, "剑尖先于握柄过中线");
        float[] gripAtArchive = viewOf(bones, sword, gripLocal, 0.104F, false);
        float[] tipAtArchive = viewOf(bones, sword, tipLocal, 0.146F, false);
        System.out.println("archive crossing ms grip 104 tip 146");
        System.out.println("measured crossing ms grip " + gripCross * 1000.0F + " tip " + tipCross * 1000.0F);
        System.out.println("view at archive grip " + text(gripAtArchive) + " tip " + text(tipAtArchive));
        System.out.println("view sword length blocks " + distance(gripView, tipView));
        compareSweep(project, bones);
        ObliqueSlashFpMath.resetDrawClaim();
        long first = ObliqueSlashFpMath.drawToken(3, 40L, 0.25F);
        require(ObliqueSlashFpMath.claimDraw(first), "同一帧第一次没有提交");
        require(!ObliqueSlashFpMath.claimDraw(first), "同一 partialTick 提交了第二次");
        require(ObliqueSlashFpMath.claimDraw(ObliqueSlashFpMath.drawToken(3, 40L, 0.90F)), "下一采样被前一帧挡住");
        require(ObliqueSlashFpMath.playingTick(11.0F, 0.55F), "550 ms 复位帧被提前关掉");
        require(!ObliqueSlashFpMath.playingTick(11.05F, 0.55F), "超过 550 ms 仍在接管");
    }

    private static void compareSweep(JsonObject project, JsonArray bones) {
        JsonObject empty = clip(project, "B550_slash_empty");
        JsonObject hit = clip(project, "B550_slash_hit");
        JsonObject groups = groups(project);
        float latestVisible = 0.0F;
        for (String name : groups.keySet()) {
            if (!name.startsWith("FX_swept_edge_") && !name.startsWith("FX_0_cel_")) {
                continue;
            }
            JsonArray emptyKeys = scaleKeys(empty, groups.get(name).getAsString());
            JsonArray hitKeys = scaleKeys(hit, groups.get(name).getAsString());
            require(emptyKeys.toString().equals(hitKeys.toString()), name + " 空挥和命中的贴刃时间不同");
            JsonArray runtime = bone(bones, name).getAsJsonArray("scale");
            require(emptyKeys.size() == runtime.size(), name + " 运行轨和原片键数不同");
            for (int keyIndex = 0; keyIndex < emptyKeys.size(); keyIndex++) {
                JsonArray sourceKey = emptyKeys.get(keyIndex).getAsJsonArray();
                JsonArray runtimeKey = runtime.get(keyIndex).getAsJsonArray();
                for (int column = 0; column < 4; column++) {
                    require(sourceKey.get(column).getAsFloat() == runtimeKey.get(column).getAsFloat(),
                            name + " 原片和运行轨数值不同");
                }
                if (columnVisible(sourceKey) && sourceKey.get(0).getAsFloat() > latestVisible) {
                    latestVisible = sourceKey.get(0).getAsFloat();
                }
            }
            float[][] rows = rows(runtime);
            float[] atEnd = ObliqueSlashFpMath.sampleStep(rows, 0.2F);
            require(atEnd[0] == 0.0F && atEnd[1] == 0.0F && atEnd[2] == 0.0F, name + " 在 200 ms 没有按 step 退尽");
        }
        float[][] lastVisible = rows(bone(bones, "FX_swept_edge_100").getAsJsonArray("scale"));
        float[] held = ObliqueSlashFpMath.sampleStep(lastVisible, 0.19F);
        float[] faded = ObliqueSlashFpMath.sample(lastVisible, 0.19F);
        require(held[0] == 1.0F && Math.abs(faded[0] - 0.5F) < 1.0E-3F, "贴刃仍按线性淡出，不是原片 step");
        System.out.println("sweep source latest visible key ms " + latestVisible * 1000.0F + " archive end ms 200");
    }

    private static boolean columnVisible(JsonArray key) {
        return key.get(1).getAsFloat() != 0.0F || key.get(2).getAsFloat() != 0.0F || key.get(3).getAsFloat() != 0.0F;
    }

    private static JsonArray scaleKeys(JsonObject clip, String groupUuid) {
        JsonObject animator = clip.getAsJsonObject("animators").getAsJsonObject(groupUuid);
        JsonArray keys = new JsonArray();
        for (JsonElement element : animator.getAsJsonArray("keyframes")) {
            JsonObject key = element.getAsJsonObject();
            if (!"scale".equals(key.get("channel").getAsString())) {
                continue;
            }
            require("step".equals(key.get("interpolation").getAsString()), "贴刃缩放不是 step");
            JsonObject point = key.getAsJsonArray("data_points").get(0).getAsJsonObject();
            JsonArray row = new JsonArray();
            row.add(key.get("time").getAsFloat());
            row.add(Float.parseFloat(point.get("x").getAsString()));
            row.add(Float.parseFloat(point.get("y").getAsString()));
            row.add(Float.parseFloat(point.get("z").getAsString()));
            keys.add(row);
        }
        return keys;
    }

    private static JsonObject clip(JsonObject project, String name) {
        for (JsonElement element : project.getAsJsonArray("animations")) {
            JsonObject clip = element.getAsJsonObject();
            if (name.equals(clip.get("name").getAsString())) {
                return clip;
            }
        }
        throw new IllegalStateException("缺少 " + name);
    }

    private static JsonObject groups(JsonObject project) {
        JsonObject named = new JsonObject();
        for (JsonElement element : project.getAsJsonArray("groups")) {
            JsonObject group = element.getAsJsonObject();
            named.addProperty(group.get("name").getAsString(), group.get("uuid").getAsString());
        }
        return named;
    }

    private static float[] gripLocal(JsonObject project) {
        JsonObject group = group(project, "FP_iron_sprite__grip_px_3_12");
        JsonObject cube = element(project, "iron_3_12");
        return subtract(center(cube), vector(group.getAsJsonArray("origin")));
    }

    private static float[] tipLocal(JsonObject project) {
        JsonObject group = group(project, "FP_iron_sprite__grip_px_3_12");
        float[] origin = vector(group.getAsJsonArray("origin"));
        String parent = group.get("uuid").getAsString();
        float bestScore = Float.NEGATIVE_INFINITY;
        float[] best = null;
        int ties = 0;
        float sumX = 0.0F;
        float sumY = 0.0F;
        float sumZ = 0.0F;
        for (JsonElement element : project.getAsJsonArray("elements")) {
            JsonObject cube = element.getAsJsonObject();
            if (!cube.get("name").getAsString().startsWith("iron_")) {
                continue;
            }
            if (!parent.equals(parentOf(project.getAsJsonArray("outliner"), cube.get("uuid").getAsString()))) {
                continue;
            }
            float[] from = vector(cube.getAsJsonArray("from"));
            float[] extent = vector(cube.getAsJsonArray("to"));
            for (int corner = 0; corner < 8; corner++) {
                float[] local = new float[] {
                        ((corner & 1) == 0 ? from[0] : extent[0]) - origin[0],
                        ((corner & 2) == 0 ? from[1] : extent[1]) - origin[1],
                        ((corner & 4) == 0 ? from[2] : extent[2]) - origin[2]
                };
                float score = local[0] + local[1];
                if (score > bestScore + 1.0E-4F) {
                    bestScore = score;
                    best = local;
                    ties = 1;
                    sumX = local[0];
                    sumY = local[1];
                    sumZ = local[2];
                } else if (Math.abs(score - bestScore) <= 1.0E-4F) {
                    ties += 1;
                    sumX += local[0];
                    sumY += local[1];
                    sumZ += local[2];
                }
            }
        }
        require(best != null && ties > 0, "铁剑网格没有尖端");
        return new float[] {sumX / ties, sumY / ties, sumZ / ties};
    }

    private static String parentOf(JsonArray nodes, String uuid) {
        String[] parent = new String[1];
        boolean[] found = new boolean[1];
        walk(nodes, null, uuid, parent, found);
        require(found[0], "铁剑网格不在持剑骨下");
        return parent[0];
    }

    private static void walk(JsonArray nodes, String parent, String uuid, String[] foundParent, boolean[] found) {
        for (JsonElement node : nodes) {
            if (node.isJsonPrimitive()) {
                if (uuid.equals(node.getAsString())) {
                    foundParent[0] = parent;
                    found[0] = true;
                }
                continue;
            }
            JsonObject child = node.getAsJsonObject();
            String childUuid = child.get("uuid").getAsString();
            if (uuid.equals(childUuid)) {
                foundParent[0] = parent;
                found[0] = true;
            }
            if (child.has("children")) {
                walk(child.getAsJsonArray("children"), childUuid, uuid, foundParent, found);
            }
        }
    }

    private static float[] viewOf(JsonArray bones, int sword, float[] local, float seconds, boolean mirrorX) {
        ObliqueSlashFpMath.BonePose pose = poses(bones, seconds)[sword];
        float[] world = pose.place(local[0], local[1], local[2]);
        return ObliqueSlashFpMath.viewPoint(world[0], world[1], world[2], mirrorX);
    }

    private static ObliqueSlashFpMath.BonePose[] poses(JsonArray bones, float seconds) {
        float[][] pivots = new float[bones.size()][];
        int[] parents = new int[bones.size()];
        float[][][] rotations = new float[bones.size()][][];
        float[][][] positions = new float[bones.size()][][];
        float[][][] scales = new float[bones.size()][][];
        for (int boneIndex = 0; boneIndex < bones.size(); boneIndex++) {
            JsonObject bone = bones.get(boneIndex).getAsJsonObject();
            pivots[boneIndex] = vector(bone.getAsJsonArray("localPivot"));
            parents[boneIndex] = bone.get("parent").isJsonNull() ? -1 : index(bones, bone.get("parent").getAsString());
            rotations[boneIndex] = rows(bone.getAsJsonArray("rotation"));
            positions[boneIndex] = rows(bone.getAsJsonArray("position"));
            scales[boneIndex] = rows(bone.getAsJsonArray("scale"));
        }
        return ObliqueSlashFpMath.poses(pivots, parents, rotations, positions, scales, seconds);
    }

    private static boolean crossed(float previous, float current) {
        return previous == 0.0F || previous < 0.0F && current >= 0.0F || previous > 0.0F && current <= 0.0F;
    }

    private static float crossedAt(float previousTime, float currentTime, float previous, float current) {
        float span = Math.abs(previous) + Math.abs(current);
        float ratio = span <= 1.0E-6F ? 0.0F : Math.abs(previous) / span;
        return previousTime + (currentTime - previousTime) * ratio;
    }

    private static float gripShift(float modelUnits) {
        return modelUnits / ObliqueSlashFpMath.TEXEL_MODEL_UNITS;
    }

    private static float[] center(JsonObject cube) {
        float[] from = vector(cube.getAsJsonArray("from"));
        float[] extent = vector(cube.getAsJsonArray("to"));
        return new float[] {
                (from[0] + extent[0]) * 0.5F, (from[1] + extent[1]) * 0.5F, (from[2] + extent[2]) * 0.5F};
    }

    private static float[] subtract(float[] left, float[] right) {
        return new float[] {left[0] - right[0], left[1] - right[1], left[2] - right[2]};
    }

    private static float distance(float[] left, float[] right) {
        float differenceX = left[0] - right[0];
        float differenceY = left[1] - right[1];
        float differenceZ = left[2] - right[2];
        return (float) Math.sqrt(differenceX * differenceX + differenceY * differenceY + differenceZ * differenceZ);
    }

    private static String text(float[] value) {
        return value[0] + "," + value[1] + "," + value[2];
    }

    private static JsonObject group(JsonObject project, String name) {
        for (JsonElement element : project.getAsJsonArray("groups")) {
            JsonObject group = element.getAsJsonObject();
            if (name.equals(group.get("name").getAsString())) {
                return group;
            }
        }
        throw new IllegalStateException("缺少骨骼 " + name);
    }

    private static JsonObject element(JsonObject project, String name) {
        for (JsonElement element : project.getAsJsonArray("elements")) {
            JsonObject cube = element.getAsJsonObject();
            if (name.equals(cube.get("name").getAsString())) {
                return cube;
            }
        }
        throw new IllegalStateException("缺少网格 " + name);
    }

    private static JsonObject bone(JsonArray bones, String name) {
        return bones.get(index(bones, name)).getAsJsonObject();
    }

    private static int index(JsonArray bones, String name) {
        for (int boneIndex = 0; boneIndex < bones.size(); boneIndex++) {
            if (name.equals(bones.get(boneIndex).getAsJsonObject().get("name").getAsString())) {
                return boneIndex;
            }
        }
        throw new IllegalStateException("缺少骨骼 " + name);
    }

    private static float[] sample(JsonArray rows, float seconds) {
        return ObliqueSlashFpMath.sample(rows(rows), seconds);
    }

    private static float[][] rows(JsonArray source) {
        float[][] rows = new float[source.size()][];
        for (int rowIndex = 0; rowIndex < source.size(); rowIndex++) {
            JsonArray row = source.get(rowIndex).getAsJsonArray();
            rows[rowIndex] = new float[] {
                    row.get(0).getAsFloat(), row.get(1).getAsFloat(),
                    row.get(2).getAsFloat(), row.get(3).getAsFloat()
            };
        }
        return rows;
    }

    private static float[] vector(JsonArray source) {
        return new float[] {source.get(0).getAsFloat(), source.get(1).getAsFloat(), source.get(2).getAsFloat()};
    }

    private static String sha256(Path path) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        digest.update(Files.readAllBytes(path));
        StringBuilder text = new StringBuilder();
        for (byte piece : digest.digest()) {
            text.append(String.format("%02X", piece));
        }
        return text.toString();
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }
}
