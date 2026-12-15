package com.bslx.XueXiMod.client.peach;

import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.LandingData;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.MountData;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.PointData;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.SprigTemplate;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.TrackData;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * 一次续击的花瓣与独立绿萼。每枚从当前花托跟踪到精确离萼，之后走固定世界路径。
 * 网格作者提供 drawNode 后，Renderer 调 {@link #draw}；本类不生成第二套冠。
 */
public final class PeachZhuozhuoPetals {
    private static final String[] LETTERS = {"A", "B", "C"};
    private static final float[] YOUNG_SCALE = {0.75F, 0.75F, 0.94F};
    private static final float[] INSERT_LENGTH = {0.20F, 0.20F, 0.20F};
    private static final float[] CLOSE_LENGTH = {0.23F, 0.23F, 0.23F};
    private static final float[] OPEN_LENGTH = {0.31F, 0.324F, 0.338F};
    private static final float CALYX_LENGTH = 0.37F;

    private PeachZhuozhuoPetals() {
    }

    /** 纯桃三枝四份；两桃两份；一桃一份。每份 4、5 或 6 枚。 */
    public static int lotCount(int peachBranches) {
        return switch (peachBranches) {
            case 1 -> 1;
            case 2 -> 2;
            case 3 -> 4;
            default -> 0;
        };
    }

    public static List<PetalId> allocate(int[] pieceCounts, int[] peachBranches) {
        int branches = peachBranches == null ? 0 : peachBranches.length;
        int lots = lotCount(branches);
        if (lots == 0 || pieceCounts == null || pieceCounts.length != lots) {
            return List.of();
        }
        for (int branch : peachBranches) {
            if (branch < 0 || branch > 2) {
                return List.of();
            }
        }
        int[] ranks = new int[3];
        List<PetalId> petals = new ArrayList<>();
        for (int lot = 0; lot < lots; lot++) {
            int pieces = pieceCounts[lot];
            if (pieces < 4 || pieces > 6) {
                return List.of();
            }
            for (int shape = 0; shape < pieces; shape++) {
                int branch = peachBranches[(lot + shape) % branches];
                int slot = ranks[branch];
                if (slot >= 8) {
                    return List.of();
                }
                petals.add(new PetalId(lot, shape, branch, slot, LETTERS[branch]));
                ranks[branch]++;
            }
        }
        return List.copyOf(petals);
    }

    /** 幼苞。只给本枝的枝身和苞，冠保持关闭。 */
    public static List<NodeDraw> insert(int branchIndex, float seconds) {
        if (branchIndex < 0 || branchIndex > 2) {
            return List.of();
        }
        float scale = scale(seconds, INSERT_LENGTH[branchIndex], 0.21F, 0.75F, 1.0F, 0.09F);
        return List.of(node("SPRIG_" + LETTERS[branchIndex], scale),
                node("BUD_" + LETTERS[branchIndex], YOUNG_SCALE[branchIndex]));
    }

    /** 第三击成苞。三枝都收成苞，仍不打开冠。 */
    public static List<NodeDraw> close(int branchIndex, float seconds) {
        if (branchIndex < 0 || branchIndex > 2) {
            return List.of();
        }
        float bud = branchIndex == 2
                ? lerp(0.998036984F, 1.0F, clamp(seconds / CLOSE_LENGTH[branchIndex]))
                : lerp(YOUNG_SCALE[branchIndex], 1.0F, clamp(seconds / CLOSE_LENGTH[branchIndex]));
        return List.of(node("SPRIG_" + LETTERS[branchIndex], 1.0F),
                node("BUD_" + LETTERS[branchIndex], bud));
    }

    /** 同人续击后的苞退与冠开。冠网格只列在这里，不另建一套。 */
    public static List<NodeDraw> open(int branchIndex, float seconds) {
        if (branchIndex < 0 || branchIndex > 2) {
            return List.of();
        }
        float bud = seconds <= 0.13F
                ? lerp(1.0F, 0.68F, seconds / 0.13F)
                : lerp(0.68F, 0.0001F, (seconds - 0.13F) / 0.12F);
        float bloom = seconds <= 0.12F
                ? lerp(0.12F, 0.68F, seconds / 0.12F)
                : lerp(0.68F, 1.0F, (seconds - 0.12F) / (OPEN_LENGTH[branchIndex] - 0.12F));
        return List.of(node("SPRIG_" + LETTERS[branchIndex], 1.0F),
                node("BUD_" + LETTERS[branchIndex], clamp(bud)),
                node("BLOOM_" + LETTERS[branchIndex], clamp(bloom)));
    }

    /** 最后一枚离开后，枝萼单独淡退。 */
    public static List<NodeDraw> calyx(int branchIndex, float seconds) {
        if (branchIndex < 0 || branchIndex > 2) {
            return List.of();
        }
        float scale = seconds <= 0.17F
                ? lerp(1.0F, 0.65F, seconds / 0.17F)
                : lerp(0.65F, 0.0001F, (seconds - 0.17F) / 0.20F);
        return List.of(node("SPRIG_" + LETTERS[branchIndex], clamp(scale)));
    }

    /** 当前花托相对枝根，单位格。LUT 轨道仍用枝模局部，不再乘这个校正。 */
    public static float[] socket(PeachZhuozhuoPackage pack, int branchIndex) {
        SprigTemplate template = pack == null ? null : pack.template(branchIndex);
        float[] socket = template == null ? null : template.socketPx();
        if (socket == null || socket.length < 3) {
            return null;
        }
        return new float[] {socket[0] / 16.0F, socket[1] / 16.0F, socket[2] / 16.0F};
    }

    /** 花托局部：当前冠方向乘参考冠逆，只给留在原位的萼。 */
    public static float[] calyxCorrection(PeachZhuozhuoPackage pack, PointData point, int branchIndex) {
        SprigTemplate template = pack == null ? null : pack.template(branchIndex);
        MountData mount = PeachZhuozhuoAttach.mount(point, branchIndex);
        float[] reference = template == null ? null : template.referenceCrown();
        if (mount == null || mount.crown() == null || reference == null) {
            return null;
        }
        return PeachZhuozhuoMath.multiplyRigid(mount.crown(),
                PeachZhuozhuoMath.invertRigid(reference));
    }

    /** 增量只乘冠校正的旋转，平移留给已经换到新花托的父矩阵。 */
    public static float[] rotationOf(float[] rigid) {
        if (rigid == null || rigid.length < 12) {
            return null;
        }
        float[] rotation = rigid.clone();
        rotation[3] = 0.0F;
        rotation[7] = 0.0F;
        rotation[11] = 0.0F;
        return rotation;
    }

    /**
     * 同一枚瓣。资源仍在时跟随当前花托；离萼帧冻结 P/Q/scale，之后不再跟目标。
     * 资源被提前删除时返回 null，Renderer 应取消这一枚。
     */
    public static PetalPose pose(PeachZhuozhuoPackage pack, PetalId petal, String pointId, float[] socketWorld,
                                 float[] socketBasis, float[] landing, float[] supportNormal, float[] supportHalf,
                                 float parentScale, float seconds, boolean resourcePresent, float catalogueYaw) {
        return pose(pack, petal, pointId, socketWorld, socketBasis, landing, supportNormal, supportHalf,
                parentScale, seconds, resourcePresent, catalogueYaw, null, seconds);
    }

    public static PetalPose pose(PeachZhuozhuoPackage pack, PetalId petal, String pointId, float[] socketWorld,
                                 float[] socketBasis, float[] landing, float[] supportNormal, float[] supportHalf,
                                 float parentScale, float seconds, boolean resourcePresent, float catalogueYaw,
                                 UUID layoutRoot) {
        return pose(pack, petal, pointId, socketWorld, socketBasis, landing, supportNormal, supportHalf,
                parentScale, seconds, resourcePresent, catalogueYaw, layoutRoot, seconds);
    }

    public static PetalPose pose(PeachZhuozhuoPackage pack, PetalId petal, String pointId, float[] socketWorld,
                                 float[] socketBasis, float[] landing, float[] supportNormal, float[] supportHalf,
                                 float parentScale, float seconds, boolean resourcePresent, float catalogueYaw,
                                 UUID layoutRoot, float heldOpen) {
        if (!resourcePresent || pack == null || petal == null || socketWorld == null
                || (socketWorld.length < 12 && socketBasis == null)
                || landing == null || pointId == null) {
            return null;
        }
        TrackData track = pack.track(pointId + "/" + petal.letter + "/" + petal.flowerSlot);
        LandingData landingData = pack.landing(petal.lot * 6 + petal.shape);
        SprigTemplate template = pack.template(petal.branch);
        String attachedMesh = template == null ? null : template.petalMesh(petal.flowerSlot);
        float[] turned = PeachPetalScatter.orient(landingData == null ? null : landingData.offset(),
                PeachPetalScatter.yaw(layoutRoot));
        if (track == null || landingData == null || landingData.duration() <= 0.0F || attachedMesh == null) {
            return null;
        }
        float[] parent = socketWorld.length >= 12 ? socketWorld : rigidPose(socketWorld, socketBasis, parentScale);
        float[] release = PeachZhuozhuoMath.sample(track, track.release());
        float[] releaseWorld = PeachZhuozhuoMath.multiplyAffine(parent, release);
        float[] end = constrained(landing, turned, supportNormal, supportHalf);
        float[] endRotation = PeachZhuozhuoMath.alignUp(landingData.end(), supportNormal);
        float takeoffScale = template.scaleToLanding(petal.flowerSlot);
        if (seconds <= track.release()) {
            float[] local = PeachChargeBloom.attachedSample(track, seconds, heldOpen);
            addDelta(local, rotationOf(calyxCorrection(pack, pack.point(pointId), petal.branch)),
                    PeachZhuozhuoBloomDelta.offset(petal.letter, petal.flowerSlot, Math.max(0.0F, seconds)));
            return new PetalPose(petal, attachedMesh,
                    PeachZhuozhuoMath.multiplyAffine(parent, local), false, 0.0F);
        }
        float[] releasePose = PeachZhuozhuoMath.poseOf(releaseWorld);
        float progress = (seconds - track.release()) / landingData.duration();
        float[] flown = PeachZhuozhuoMath.flightPose(progress, Arrays.copyOf(releasePose, 3),
                Arrays.copyOfRange(releasePose, 3, 7), end, endRotation, track.angle(), track.radial(),
                petal.lot * 6 + petal.shape, petal.flowerSlot, catalogueYaw);
        float amount = progress <= 0.0F ? 0.0F : Math.min(1.0F, progress);
        float releaseScale = releasePose[7] * takeoffScale;
        float scale = releaseScale + (PeachZhuozhuoMath.GROUND_SCALE - releaseScale) * amount;
        return new PetalPose(petal, landingData.mesh(), PeachZhuozhuoMath.affine(
                flown[0], flown[1], flown[2], Arrays.copyOfRange(flown, 3, 7), scale), true, progress);
    }

    /** 只旋转参考枝局部位移，不把花冠校正的平移再加到基轨。 */
    private static void addDelta(float[] local, float[] correction, float[] delta) {
        if (local == null || local.length < 3 || correction == null || correction.length < 12
                || delta == null || delta.length < 3) {
            return;
        }
        float deltaX = correction[0] * delta[0] + correction[1] * delta[1] + correction[2] * delta[2];
        float deltaY = correction[4] * delta[0] + correction[5] * delta[1] + correction[6] * delta[2];
        float deltaZ = correction[8] * delta[0] + correction[9] * delta[1] + correction[10] * delta[2];
        local[0] += deltaX;
        local[1] += deltaY;
        local[2] += deltaZ;
    }

    /** 离萼时冻结的世界位移。只用花托线性部分和花冠旋转，不含花冠平移。 */
    public static float[] worldDelta(float[] socket, float[] correction, float[] delta) {
        if (socket == null || socket.length < 12 || correction == null || correction.length < 12
                || delta == null || delta.length < 3) {
            return new float[] {0.0F, 0.0F, 0.0F};
        }
        float localX = correction[0] * delta[0] + correction[1] * delta[1] + correction[2] * delta[2];
        float localY = correction[4] * delta[0] + correction[5] * delta[1] + correction[6] * delta[2];
        float localZ = correction[8] * delta[0] + correction[9] * delta[1] + correction[10] * delta[2];
        return new float[] {
                socket[0] * localX + socket[1] * localY + socket[2] * localZ,
                socket[4] * localX + socket[5] * localY + socket[6] * localZ,
                socket[8] * localX + socket[9] * localY + socket[10] * localZ
        };
    }

    /** 把结果交给外部网格入口。同一枚只画一次，萼另用 {@link #drawCalyx}。 */
    public static void draw(MeshSink sink, PetalPose pose, int light) {
        if (sink == null || pose == null) {
            return;
        }
        sink.drawNode(pose.meshId, pose.world, light);
    }

    /** 留在当前花托的萼。只画花萼网格，不把整朵 BLOOM 再画一次。 */
    public static void drawCalyx(MeshSink sink, String calyxMeshId, float[] socketWorld, float[] correction, int light) {
        if (sink == null || calyxMeshId == null || socketWorld == null || correction == null) {
            return;
        }
        float[] placed = PeachZhuozhuoMath.multiplyRigid(quaternionRigid(socketWorld), correction);
        sink.drawNode(calyxMeshId, placed, light);
    }

    public static String calyxMesh(PeachZhuozhuoPackage pack, int branchIndex) {
        SprigTemplate template = pack == null ? null : pack.template(branchIndex);
        return template == null ? null : template.calyxMesh();
    }

    public static String petalMesh(PeachZhuozhuoPackage pack, int branchIndex, int slot) {
        SprigTemplate template = pack == null ? null : pack.template(branchIndex);
        return template == null ? null : template.petalMesh(slot);
    }

    /** 与 {@link #pose} 同一承托约束。晚到快照没有花轨时，地面瓣仍落在这个点上。 */
    public static float[] supportPoint(float[] center, float[] offset, float[] normal, float[] half) {
        return supportPoint(center, offset, normal, half, null);
    }

    public static float[] supportPoint(float[] center, float[] offset, float[] normal, float[] half, UUID layoutRoot) {
        if (center == null || center.length < 3) {
            return null;
        }
        return constrained(center, PeachPetalScatter.orient(offset, PeachPetalScatter.yaw(layoutRoot)), normal, half);
    }

    private static float[] constrained(float[] center, float[] offset, float[] normal, float[] half) {
        float shiftX = offset == null || offset.length < 2 ? 0.0F : offset[0];
        float shiftZ = offset == null || offset.length < 2 ? 0.0F : offset[1];
        if (offset != null && offset.length >= 2 && normal != null && normal.length >= 3) {
            float[] tangent = tangent(normal);
            float[] bitangent = cross(normal, tangent);
            shiftX = tangent[0] * offset[0] + bitangent[0] * offset[1];
            shiftZ = tangent[2] * offset[0] + bitangent[2] * offset[1];
        }
        if (half != null && half.length >= 2 && (Math.abs(shiftX) > half[0] || Math.abs(shiftZ) > half[1])) {
            float limit = shrink(shiftX, half[0], 1.0F);
            limit = shrink(shiftZ, half[1], limit);
            shiftX *= limit;
            shiftZ *= limit;
        }
        return new float[] {center[0] + shiftX, center[1], center[2] + shiftZ};
    }

    /** 半宽不大于零时，任何非零位移都收回到锚点；否则按两侧安全界等比缩小。 */
    private static float shrink(float shift, float half, float limit) {
        float magnitude = Math.abs(shift);
        if (magnitude <= 1.0E-6F) {
            return limit;
        }
        if (half <= 0.0F) {
            return 0.0F;
        }
        return Math.min(limit, half / magnitude);
    }

    private static float[] rigidPose(float[] position, float[] rotation, float scale) {
        float[] basis = rotation == null || rotation.length < 4
                ? new float[] {0.0F, 0.0F, 0.0F, 1.0F} : rotation;
        float size = Math.abs(scale) < 1.0E-4F ? 1.0F : scale;
        return PeachZhuozhuoMath.affine(position[0], position[1], position[2], basis, size);
    }

    private static float[] tangent(float[] normal) {
        float[] source = Math.abs(normal[1]) > 0.9F ? new float[] {1.0F, 0.0F, 0.0F} : new float[] {0.0F, 1.0F, 0.0F};
        return normalize(cross(source, normal));
    }

    private static float[] cross(float[] left, float[] right) {
        return new float[] {
                left[1] * right[2] - left[2] * right[1],
                left[2] * right[0] - left[0] * right[2],
                left[0] * right[1] - left[1] * right[0]
        };
    }

    private static float[] normalize(float[] vector) {
        float length = (float) Math.sqrt(vector[0] * vector[0] + vector[1] * vector[1] + vector[2] * vector[2]);
        if (length < 1.0E-6F) {
            return new float[] {1.0F, 0.0F, 0.0F};
        }
        return new float[] {vector[0] / length, vector[1] / length, vector[2] / length};
    }

    private static float[] rows(float... values) {
        float[] matrix = Arrays.copyOf(values, 16);
        matrix[15] = 1.0F;
        return matrix;
    }

    private static float[] quaternionRigid(float[] quaternion) {
        float axisX = quaternion[0];
        float axisY = quaternion[1];
        float axisZ = quaternion[2];
        float axisW = quaternion[3];
        return rows(
                1.0F - 2.0F * (axisY * axisY + axisZ * axisZ), 2.0F * (axisX * axisY - axisZ * axisW),
                2.0F * (axisX * axisZ + axisY * axisW), quaternion.length > 4 ? quaternion[4] : 0.0F,
                2.0F * (axisX * axisY + axisZ * axisW), 1.0F - 2.0F * (axisX * axisX + axisZ * axisZ),
                2.0F * (axisY * axisZ - axisX * axisW), quaternion.length > 5 ? quaternion[5] : 0.0F,
                2.0F * (axisX * axisZ - axisY * axisW), 2.0F * (axisY * axisZ + axisX * axisW),
                1.0F - 2.0F * (axisX * axisX + axisY * axisY), quaternion.length > 6 ? quaternion[6] : 0.0F);
    }

    private static float scale(float seconds, float length, float start, float middle, float end, float middleTime) {
        if (seconds <= middleTime) {
            return lerp(start, middle, seconds / middleTime);
        }
        return lerp(middle, end, (seconds - middleTime) / (length - middleTime));
    }

    private static NodeDraw node(String nodeId, float scale) {
        return new NodeDraw(nodeId, scale);
    }

    private static float lerp(float start, float end, float amount) {
        return start + (end - start) * clamp(amount);
    }

    private static float clamp(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    public record PetalId(int lot, int shape, int branch, int flowerSlot, String letter) {
        public String key(UUID fragmentId) {
            return (fragmentId == null ? "missing" : fragmentId) + ":" + lot + ":" + shape;
        }
    }

    public record NodeDraw(String nodeId, float scale) {
    }

    public record PetalPose(PetalId id, String meshId, float[] world, boolean released, float progress) {
    }

    @FunctionalInterface
    public interface MeshSink {
        /** 网格作者的 drawNode。矩阵前七项是位置加 XYZW，第八项是等比 scale；萼矩阵则是 16 项行主序。 */
        void drawNode(String nodeId, float[] transform, int light);
    }
}
