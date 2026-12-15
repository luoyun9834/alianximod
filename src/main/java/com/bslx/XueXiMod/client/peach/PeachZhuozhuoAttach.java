package com.bslx.XueXiMod.client.peach;

import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.MountData;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.PointData;
import com.bslx.XueXiMod.mixin.client.ModelPartCubesAccessor;
import com.bslx.XueXiMod.mixin.client.AgeableListModelBabyAccessor;
import com.bslx.XueXiMod.mixin.client.HorseModelPartsAccessor;
import com.bslx.XueXiMod.mixin.client.QuadrupedModelPartsAccessor;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.model.QuadrupedModel;
import net.minecraft.client.model.geom.ModelPart;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Spider;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 把 A/B/C 枝根放到当前实体这次渲染的真实部位。
 * 人形、马、四足和蜘蛛都取这次模型上的部位。找不到就不画，不沿用上一实体。
 */
public final class PeachZhuozhuoAttach {
    public static final String BODY = "body";
    public static final String LEFT_ARM = "leftArm";
    public static final String RIGHT_ARM = "rightArm";
    public static final String LEFT_LEG = "leftLeg";
    public static final String RIGHT_LEG = "rightLeg";

    private PeachZhuozhuoAttach() {
    }

    /** 当前实体的五个部位。没有的部位为空，调用方不得回退到线程里留下的旧模型。 */
    public static BodyParts parts(LivingEntity entity, HumanoidModel<?> humanoid) {
        if (humanoid != null && entity != null && humanoidSupports(entity)) {
            return new BodyParts(humanoid.body, humanoid.leftArm, humanoid.rightArm,
                    humanoid.leftLeg, humanoid.rightLeg, "humanoid-model-part");
        }
        if (entity instanceof Spider) {
            return new BodyParts(null, null, null, null, null, "spider-live");
        }
        if (entity instanceof AbstractHorse) {
            return new BodyParts(null, null, null, null, null, "horse-live");
        }
        return new BodyParts(null, null, null, null, null, "unsupported");
    }

    public static ModelPart part(BodyParts parts, String partName) {
        if (parts == null || partName == null) {
            return null;
        }
        return switch (partName) {
            case LEFT_ARM -> parts.leftArm;
            case RIGHT_ARM -> parts.rightArm;
            case LEFT_LEG -> parts.leftLeg;
            case RIGHT_LEG -> parts.rightLeg;
            case BODY -> parts.body;
            default -> null;
        };
    }

    /**
     * 当前模型上的蜘蛛或马骨。只查这次渲染的层级根，找不到就返回空，不借上一个实体的骨。
     */
    public static ModelPart posedBone(EntityModel<?> model, LivingEntity entity, String partName) {
        if (!(model instanceof HierarchicalModel<?> hierarchical) || entity == null || partName == null) {
            return null;
        }
        String child = entity instanceof Spider ? spiderBone(partName)
                : entity instanceof AbstractHorse ? horseBone(partName) : null;
        ModelPart root = child == null ? null : hierarchical.root();
        if (root == null) {
            return null;
        }
        if (root.hasChild(child)) {
            return root.getChild(child);
        }
        if (!root.hasChild("body")) {
            return null;
        }
        ModelPart body = root.getChild("body");
        return body.hasChild(child) ? body.getChild(child) : null;
    }

    /**
     * 只从这次传入的模型取部位。人形用公开骨；蜘蛛、马和四足用已确认的部位；
     * 其他层级模型只认同版骨名。没有可识别的方盒就返回空，不沿用上一实体。
     */
    public static ModelPart resolve(EntityModel<?> model, LivingEntity entity, String partName) {
        if (model == null || entity == null || partName == null) {
            return null;
        }
        HumanoidModel<?> humanoid = model instanceof HumanoidModel<?> human ? human : null;
        ModelPart direct = part(parts(entity, humanoid), partName);
        if (direct != null && direct.visible) {
            return direct;
        }
        ModelPart horse = horsePart(model, partName);
        if (horse != null) {
            return horse;
        }
        ModelPart named = posedBone(model, entity, partName);
        if (named != null) {
            return named.visible ? named : null;
        }
        ModelPart quadruped = quadrupedPart(model, partName);
        if (quadruped != null) {
            return quadruped;
        }
        ModelPart standard = standardBone(model, partName);
        if (standard != null) {
            return standard;
        }
        return soleBody(model);
    }

    /**
     * 单体没有四肢时，三枝仍挂同一部位链，但按点的原部位分到四个侧面。
     * 多足模型返回假，继续用该点自己的法线和盒坐标。
     */
    public static boolean spreads(EntityModel<?> model, ModelPart bone) {
        return bone != null && bone == soleBody(model);
    }

    public static float[] placedRoot(EntityModel<?> model, ModelPart bone, PointData point, int branchIndex, RawBox box) {
        if (spreads(model, bone)) {
            return sideRoot(point, branchIndex, box);
        }
        return root(point, branchIndex, box);
    }

    public static float[] placedRoot(EntityModel<?> model, ModelPart bone, PointData point, int branchIndex, RawBox box,
                                     PeachZhuozhuoPackage.SprigTemplate template) {
        if (spreads(model, bone)) {
            return sideRoot(point, branchIndex, box, template);
        }
        return root(point, branchIndex, box, template);
    }

    /** 层级模型从当前根走到部位；其余体型的部位本身就是原版直接绘制的根。 */
    public static boolean applyChain(PoseStack pose, EntityModel<?> model, ModelPart target) {
        if (pose == null || target == null) {
            return false;
        }
        List<ModelPart> chain = new ArrayList<>();
        if (model instanceof HierarchicalModel<?> hierarchical) {
            if (!search(hierarchical.root(), target, chain)) {
                return false;
            }
        } else {
            chain.add(target);
        }
        for (ModelPart part : chain) {
            part.translateAndRotate(pose);
        }
        return true;
    }

    /**
     * 幼年身体缩放。调用方必须在部位链之前调用，顺序与 AgeableListModel 的身体绘制一致。
     * 数值走重映射 accessor，头部那一套不用于四肢。
     */
    public static void applyBabyBody(PoseStack pose, EntityModel<?> model) {
        if (pose == null || !(model instanceof AgeableListModel<?>) || !model.young) {
            return;
        }
        AgeableListModelBabyAccessor access = (AgeableListModelBabyAccessor) model;
        float scale = access.xuexiBabyBodyScale();
        if (Math.abs(scale) < 1.0E-4F) {
            return;
        }
        float inverse = 1.0F / scale;
        pose.scale(inverse, inverse, inverse);
        pose.translate(0.0F, access.xuexiBodyYOffset() / 16.0F, 0.0F);
    }

    /**
     * 试炼傀儡可见木件。盒是相对各自旋转原点、+Y 向下的像素，和原版部位一致。
     * 数据来自当前 {@code training_dummy_body.json}，角度都是 0。
     */
    public static float[] dummyPivot(String partName) {
        return switch (partName) {
            case BODY -> new float[] {8.0F, 12.5F, 7.0F};
            case LEFT_ARM -> new float[] {3.5F, 19.75F, 8.5F};
            case RIGHT_ARM -> new float[] {12.5F, 19.75F, 8.5F};
            case LEFT_LEG -> new float[] {6.0F, 9.0F, 8.25F};
            case RIGHT_LEG -> new float[] {10.0F, 9.0F, 7.25F};
            default -> null;
        };
    }

    public static RawBox dummyBox(String partName) {
        float[] pivot = dummyPivot(partName);
        float[] from = switch (partName) {
            case BODY -> new float[] {5.0F, 12.5F, 5.0F};
            case LEFT_ARM -> new float[] {2.5F, 9.75F, 7.0F};
            case RIGHT_ARM -> new float[] {11.5F, 9.75F, 6.25F};
            case LEFT_LEG -> new float[] {4.5F, 2.0F, 6.75F};
            case RIGHT_LEG -> new float[] {8.5F, 2.0F, 5.75F};
            default -> null;
        };
        float[] to = switch (partName) {
            case BODY -> new float[] {11.0F, 19.5F, 9.0F};
            case LEFT_ARM -> new float[] {4.5F, 18.75F, 10.0F};
            case RIGHT_ARM -> new float[] {13.5F, 18.75F, 9.25F};
            case LEFT_LEG -> new float[] {7.5F, 9.0F, 9.75F};
            case RIGHT_LEG -> new float[] {11.5F, 9.0F, 8.75F};
            default -> null;
        };
        if (pivot == null || from == null || to == null) {
            return null;
        }
        return new RawBox(from[0] - pivot[0], pivot[1] - to[1], from[2] - pivot[2],
                to[0] - pivot[0], pivot[1] - from[1], to[2] - pivot[2]);
    }

    private static boolean search(ModelPart current, ModelPart target, List<ModelPart> chain) {
        if (current == null) {
            return false;
        }
        chain.add(current);
        if (current == target) {
            return true;
        }
        for (ModelPart child : children(current)) {
            if (search(child, target, chain)) {
                return true;
            }
        }
        chain.remove(chain.size() - 1);
        return false;
    }

    private static List<ModelPart> children(ModelPart part) {
        Map<String, ModelPart> children = ((ModelPartCubesAccessor) (Object) part).xuexiChildren();
        if (children == null || children.isEmpty()) {
            return List.of();
        }
        return new ArrayList<>(children.values());
    }

    /**
     * 同版层级骨名。前腿对应两臂，后腿对应两腿；人形层级则用 arm/leg。
     * 同名多于一个就不选。苦力怕的字段左右写反，这里只认骨名。
     */
    private static ModelPart standardBone(EntityModel<?> model, String partName) {
        if (!(model instanceof HierarchicalModel<?> hierarchical)) {
            return null;
        }
        String[] names = switch (partName) {
            case BODY -> new String[] {"body"};
            case RIGHT_ARM -> new String[] {"right_arm", "right_front_leg"};
            case LEFT_ARM -> new String[] {"left_arm", "left_front_leg"};
            case RIGHT_LEG -> new String[] {"right_leg", "right_hind_leg"};
            case LEFT_LEG -> new String[] {"left_leg", "left_hind_leg"};
            default -> null;
        };
        return names == null ? null : uniqueNamed(hierarchical.root(), names);
    }

    /**
     * 没有标准四肢名时，只接受一个明显更大的可见方盒。
     * 史莱姆内层是 cube，眼睛和嘴小得多；岩浆怪各段体积接近，因此不选。
     */
    private static ModelPart soleBody(EntityModel<?> model) {
        if (!(model instanceof HierarchicalModel<?> hierarchical) || namedLimb(hierarchical.root())) {
            return null;
        }
        ModelPart best = null;
        float bestVolume = 0.0F;
        float secondVolume = 0.0F;
        List<ModelPart> pending = new ArrayList<>();
        pending.add(hierarchical.root());
        for (int index = 0; index < pending.size(); index++) {
            ModelPart part = pending.get(index);
            if (part == null) {
                continue;
            }
            pending.addAll(children(part));
            if (!part.visible) {
                continue;
            }
            float volume = volume(rawBox(part));
            if (volume > bestVolume) {
                secondVolume = bestVolume;
                bestVolume = volume;
                best = part;
            } else if (volume > secondVolume) {
                secondVolume = volume;
            }
        }
        if (best == null || secondVolume > 0.0F && bestVolume < secondVolume * 4.0F) {
            return null;
        }
        return best;
    }

    private static boolean namedLimb(ModelPart root) {
        String[] limbs = {"right_arm", "left_arm", "right_leg", "left_leg",
                "right_front_leg", "left_front_leg", "right_hind_leg", "left_hind_leg"};
        for (String name : limbs) {
            if (uniqueNamed(root, new String[] {name}) != null) {
                return true;
            }
        }
        return false;
    }

    private static ModelPart uniqueNamed(ModelPart root, String[] names) {
        List<ModelPart> found = new ArrayList<>();
        if (root != null && names != null) {
            for (String name : names) {
                collectNamed(root, name, found);
            }
        }
        if (found.size() != 1) {
            return null;
        }
        ModelPart part = found.get(0);
        return part.visible && rawBox(part) != null ? part : null;
    }

    private static void collectNamed(ModelPart current, String name, List<ModelPart> found) {
        if (current == null || found.size() > 1) {
            return;
        }
        Map<String, ModelPart> children = ((ModelPartCubesAccessor) (Object) current).xuexiChildren();
        if (children == null || children.isEmpty()) {
            return;
        }
        for (Map.Entry<String, ModelPart> child : children.entrySet()) {
            if (name.equals(child.getKey())) {
                found.add(child.getValue());
            }
            collectNamed(child.getValue(), name, found);
        }
    }

    private static float volume(RawBox box) {
        if (box == null) {
            return 0.0F;
        }
        return Math.abs((box.maxX - box.minX) * (box.maxY - box.minY) * (box.maxZ - box.minZ));
    }

    private static ModelPart horsePart(EntityModel<?> model, String partName) {
        if (!(model instanceof HorseModel<?>)) {
            return null;
        }
        HorseModelPartsAccessor access = (HorseModelPartsAccessor) model;
        boolean baby = model.young;
        ModelPart part = switch (partName) {
            case BODY -> access.xuexiBody();
            case RIGHT_ARM -> baby ? access.xuexiRightFrontBabyLeg() : access.xuexiRightFrontLeg();
            case LEFT_ARM -> baby ? access.xuexiLeftFrontBabyLeg() : access.xuexiLeftFrontLeg();
            case RIGHT_LEG -> baby ? access.xuexiRightHindBabyLeg() : access.xuexiRightHindLeg();
            case LEFT_LEG -> baby ? access.xuexiLeftHindBabyLeg() : access.xuexiLeftHindLeg();
            default -> null;
        };
        return part != null && part.visible ? part : null;
    }

    private static ModelPart quadrupedPart(EntityModel<?> model, String partName) {
        if (!(model instanceof QuadrupedModel<?>)) {
            return null;
        }
        QuadrupedModelPartsAccessor access = (QuadrupedModelPartsAccessor) model;
        ModelPart part = switch (partName) {
            case BODY -> access.xuexiBody();
            case RIGHT_ARM -> access.xuexiRightFrontLeg();
            case LEFT_ARM -> access.xuexiLeftFrontLeg();
            case RIGHT_LEG -> access.xuexiRightHindLeg();
            case LEFT_LEG -> access.xuexiLeftHindLeg();
            default -> null;
        };
        return part != null && part.visible ? part : null;
    }

    /** 只读这一部位自己的立方，不把子骨并进原盒。 */
    public static RawBox rawBox(ModelPart part) {
        if (part == null) {
            return null;
        }
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;
        for (ModelPart.Cube cube : ((ModelPartCubesAccessor) (Object) part).xuexiCubes()) {
            if (cube == null) {
                continue;
            }
            minX = Math.min(minX, cube.minX);
            minY = Math.min(minY, cube.minY);
            minZ = Math.min(minZ, cube.minZ);
            maxX = Math.max(maxX, cube.maxX);
            maxY = Math.max(maxY, cube.maxY);
            maxZ = Math.max(maxZ, cube.maxZ);
        }
        return minX == Float.POSITIVE_INFINITY ? null : new RawBox(minX, minY, minZ, maxX, maxY, maxZ);
    }

    /**
     * 在调用方已经套好的部位局部空间返回枝根矩阵。
     * 平移列是格；旋转把枝模 BB 局部送到 ModelPart 局部。
     */
    public static float[] root(PointData point, int branchIndex, RawBox box) {
        return root(point, branchIndex, box, null);
    }

    /**
     * v3r6 用真实首环和枝轴求同盒穿出。缺轴或弦长无效时返回 null，不回退旧表面内嵌。
     */
    public static float[] root(PointData point, int branchIndex, RawBox box,
                               PeachZhuozhuoPackage.SprigTemplate template) {
        MountData mount = mount(point, branchIndex);
        if (point == null || mount == null || !mount.eligible() || box == null
                || template == null || template.axisInSprig() == null || template.firstRingPx() == null) {
            return null;
        }
        float[] orientation = confirmedOrientation(mount);
        float[] surface = surfacePoint(box, point.box());
        float[] axis = unit(template.axisInSprig());
        float[] direction = rotate(orientation, axis);
        float[] chord = PeachZhuozhuoPierce.placedChord(surface, direction, point.normal(), box);
        float[] first = rotate(orientation, template.firstRingPx());
        if (orientation == null || surface == null || axis == null || chord == null || first == null) {
            return null;
        }
        float travel = chord[1] - dot(template.firstRingPx(), axis);
        if (!finite(travel)) {
            return null;
        }
        return rigid(orientation,
                (surface[0] - travel * chord[2] - first[0]) / 16.0F,
                (surface[1] - travel * chord[3] - first[1]) / 16.0F,
                (surface[2] - travel * chord[4] - first[2]) / 16.0F);
    }

    /** 短端根在木端内表面。尺寸已含 0.65，这里不再缩放中心。 */
    public static float[] shortRoot(PointData point, int branchIndex, RawBox box,
                                    PeachZhuozhuoPackage.SprigTemplate template) {
        MountData mount = mount(point, branchIndex);
        if (point == null || mount == null || !mount.eligible() || box == null || template == null
                || template.shortToSprig() == null || template.shortToSprig().length < 9) {
            return null;
        }
        float[] orientation = confirmedOrientation(mount);
        float[] surface = surfacePoint(box, point.box());
        float[] axis = unit(template.axisInSprig());
        float[] chord = PeachZhuozhuoPierce.placedChord(surface, rotate(orientation, axis), point.normal(), box);
        if (orientation == null || chord == null) {
            return null;
        }
        float back = chord[0] - chord[1];
        float[] rotation = multiply(orientation, template.shortToSprig());
        if (rotation == null || !finite(back)) {
            return null;
        }
        return rigid(rotation,
                (surface[0] - back * chord[2]) / 16.0F,
                (surface[1] - back * chord[3]) / 16.0F,
                (surface[2] - back * chord[4]) / 16.0F);
    }

    /**
     * 同一可见体的四个侧面。身体在前，右臂在 -X，左臂在 +X，两条腿在后；
     * 同一侧再用该点原来的盒坐标分开。朝向改沿这一面的外法线展开，不用正面那组朝向。
     */
    public static float[] sideRoot(PointData point, int branchIndex, RawBox box) {
        return sideRoot(point, branchIndex, box, null);
    }

    public static float[] sideRoot(PointData point, int branchIndex, RawBox box,
                                   PeachZhuozhuoPackage.SprigTemplate template) {
        MountData mount = mount(point, branchIndex);
        if (point == null || point.box() == null || point.box().length < 2 || mount == null || !mount.eligible()
                || box == null || template == null) {
            return null;
        }
        float across = point.box()[0];
        float upward = point.box()[1];
        float[] side = switch (point.part()) {
            case RIGHT_ARM -> new float[] {0.0F, upward, across, -1.0F, 0.0F, 0.0F};
            case LEFT_ARM -> new float[] {1.0F, upward, across, 1.0F, 0.0F, 0.0F};
            case RIGHT_LEG -> new float[] {across, upward, 1.0F, 0.0F, 0.0F, 1.0F};
            case LEFT_LEG -> new float[] {1.0F - across, upward, 1.0F, 0.0F, 0.0F, 1.0F};
            default -> new float[] {across, upward, 0.0F, 0.0F, 0.0F, -1.0F};
        };
        return root(new PointData(point.pointId(), point.part(), new float[] {side[0], side[1], side[2]},
                new float[] {side[3], side[4], side[5]}, point.mountA(), point.mountB(), point.mountC()),
                branchIndex, box, template);
    }

    /**
     * 侧面回退只改朝向盒。X 面把沿面切线放进 Z：
     * 原点已经在 X 面时用它自己的 box Z，正面点挤到侧面时仍用原来的 box X。
     */
    private static float[] faceBox(PointData point, float[] sideNormal) {
        float[] box = point.box();
        if (sideNormal[0] * sideNormal[0] <= 0.25F || box.length < 3) {
            return box;
        }
        float[] sourceNormal = point.normal();
        float tangent = sourceNormal != null && sourceNormal.length >= 3 && sourceNormal[0] * sourceNormal[0] > 0.25F
                ? box[2] : box[0];
        return new float[] {box[0], box[1], tangent};
    }

    /** 蜘蛛或马没有对应 ModelPart 时，按该模型的实际表面标定，不套人形盒。 */
    public static float[] calibratedRoot(LivingEntity entity, PointData point, int branchIndex) {
        return calibratedRoot(entity, point, branchIndex, null);
    }

    public static float[] calibratedRoot(LivingEntity entity, PointData point, int branchIndex,
                                         PeachZhuozhuoPackage.SprigTemplate template) {
        MountData mount = mount(point, branchIndex);
        if (entity == null || point == null || mount == null || !mount.eligible() || template == null) {
            return null;
        }
        float[] surface = entity instanceof Spider ? spider(point) : entity instanceof AbstractHorse ? horse(point) : null;
        if (surface == null) {
            return null;
        }
        return root(point, branchIndex,
                new RawBox(surface[0], surface[1], surface[2], surface[3], surface[4], surface[5]), template);
    }

    /** v3r6 确认朝向直接使用。旧的按盒坐标重算会把贯穿方向改掉。 */
    private static float[] confirmedOrientation(MountData mount) {
        float[] source = mount == null ? null : mount.orientation();
        return source == null || source.length < 9 ? null : source;
    }

    public static MountData mount(PointData point, int branchIndex) {
        if (point == null || branchIndex < 0 || branchIndex > 2) {
            return null;
        }
        return switch (branchIndex) {
            case 0 -> point.mountA();
            case 1 -> point.mountB();
            default -> point.mountC();
        };
    }

    public static String coverage(LivingEntity entity, HumanoidModel<?> humanoid) {
        return parts(entity, humanoid).coverage;
    }

    public static List<String> supported(LivingEntity entity, HumanoidModel<?> humanoid) {
        BodyParts available = parts(entity, humanoid);
        List<String> names = new ArrayList<>();
        if (available.body != null || !"humanoid-model-part".equals(available.coverage)) {
            names.add(BODY);
        }
        if (available.leftArm != null || calibrated(entity)) {
            names.add(LEFT_ARM);
        }
        if (available.rightArm != null || calibrated(entity)) {
            names.add(RIGHT_ARM);
        }
        if (available.leftLeg != null || calibrated(entity)) {
            names.add(LEFT_LEG);
        }
        if (available.rightLeg != null || calibrated(entity)) {
            names.add(RIGHT_LEG);
        }
        if ("unsupported".equals(available.coverage)) {
            names.clear();
        }
        return names;
    }

    private static boolean humanoidSupports(LivingEntity entity) {
        return !(entity instanceof Spider) && !(entity instanceof AbstractHorse);
    }

    private static boolean calibrated(LivingEntity entity) {
        return entity instanceof Spider || entity instanceof AbstractHorse;
    }

    /** 1.20.1 {@code SpiderModel} 的层级名。身体用 body1，不用 6×6×6 的 body0。 */
    private static String spiderBone(String partName) {
        return switch (partName) {
            case BODY -> "body1";
            case RIGHT_ARM -> "right_front_leg";
            case LEFT_ARM -> "left_front_leg";
            case RIGHT_LEG -> "right_hind_leg";
            case LEFT_LEG -> "left_hind_leg";
            default -> null;
        };
    }

    /** 1.20.1 {@code HorseModel} 的层级名。前腿对两臂，后腿对两腿。 */
    private static String horseBone(String partName) {
        return switch (partName) {
            case BODY -> "body";
            case RIGHT_ARM -> "right_front_leg";
            case LEFT_ARM -> "left_front_leg";
            case RIGHT_LEG -> "right_hind_leg";
            case LEFT_LEG -> "left_hind_leg";
            default -> null;
        };
    }

    /**
     * 1.20.1 {@code SpiderModel} 的原盒，单位像素，部位 +Y 向下、前 −Z。
     * body0 为 6×6×6，body1 为 10×8×12；右腿 −15..1，左腿 −1..15，厚 2×2。
     * 左右前腿对应两臂，左右后腿对应两腿。Renderer 仍须套该骨当前姿态。
     */
    private static float[] spider(PointData point) {
        return switch (point.part()) {
            case BODY -> new float[] {-5.0F, -4.0F, -6.0F, 5.0F, 4.0F, 6.0F};
            case RIGHT_ARM, RIGHT_LEG -> new float[] {-15.0F, -1.0F, -1.0F, 1.0F, 1.0F, 1.0F};
            case LEFT_ARM, LEFT_LEG -> new float[] {-1.0F, -1.0F, -1.0F, 15.0F, 1.0F, 1.0F};
            default -> null;
        };
    }

    /**
     * 1.20.1 {@code HorseModel} 的原盒。身体 10×10×22，腿 4×11×4。
     * 右前腿 −1..3、Z −1.9..2.1；左前腿 −3..1；后腿 Z −1..3。前腿对应两臂，后腿对应两腿。
     */
    private static float[] horse(PointData point) {
        return switch (point.part()) {
            case BODY -> new float[] {-5.0F, -8.0F, -17.0F, 5.0F, 2.0F, 5.0F};
            case RIGHT_ARM -> new float[] {-1.0F, -1.01F, -1.9F, 3.0F, 9.99F, 2.1F};
            case LEFT_ARM -> new float[] {-3.0F, -1.01F, -1.9F, 1.0F, 9.99F, 2.1F};
            case RIGHT_LEG -> new float[] {-1.0F, -1.01F, -1.0F, 3.0F, 9.99F, 3.0F};
            case LEFT_LEG -> new float[] {-3.0F, -1.01F, -1.0F, 1.0F, 9.99F, 3.0F};
            default -> null;
        };
    }

    private static float[] rigid(float[] rotation, float shiftX, float shiftY, float shiftZ) {
        float[] matrix = new float[16];
        System.arraycopy(rotation, 0, matrix, 0, 3);
        System.arraycopy(rotation, 3, matrix, 4, 3);
        System.arraycopy(rotation, 6, matrix, 8, 3);
        matrix[3] = shiftX;
        matrix[7] = shiftY;
        matrix[11] = shiftZ;
        matrix[15] = 1.0F;
        return matrix;
    }

    /** 盒坐标仍是像素。无效坐标返回 null。 */
    private static float[] surfacePoint(RawBox box, float[] coordinates) {
        if (box == null || coordinates == null || coordinates.length < 3) {
            return null;
        }
        float x = box.minX() + (box.maxX() - box.minX()) * coordinates[0];
        float y = box.minY() + (box.maxY() - box.minY()) * coordinates[1];
        float z = box.minZ() + (box.maxZ() - box.minZ()) * coordinates[2];
        return finite(x) && finite(y) && finite(z) ? new float[] {x, y, z} : null;
    }

    private static float[] rotate(float[] orientation, float[] vector) {
        if (orientation == null || orientation.length < 9 || vector == null || vector.length < 3) {
            return null;
        }
        float x = orientation[0] * vector[0] + orientation[1] * vector[1] + orientation[2] * vector[2];
        float y = orientation[3] * vector[0] + orientation[4] * vector[1] + orientation[5] * vector[2];
        float z = orientation[6] * vector[0] + orientation[7] * vector[1] + orientation[8] * vector[2];
        return finite(x) && finite(y) && finite(z) ? new float[] {x, y, z} : null;
    }

    private static float dot(float[] left, float[] right) {
        return left == null || right == null || left.length < 3 || right.length < 3
                ? Float.NaN : left[0] * right[0] + left[1] * right[1] + left[2] * right[2];
    }

    private static float[] unit(float[] vector) {
        if (vector == null || vector.length < 3) {
            return null;
        }
        float length = (float) Math.sqrt(vector[0] * vector[0] + vector[1] * vector[1] + vector[2] * vector[2]);
        if (!finite(length) || length < 1.0E-6F) {
            return null;
        }
        return new float[] {vector[0] / length, vector[1] / length, vector[2] / length};
    }

    private static float[] multiply(float[] orientation, float[] local) {
        if (orientation == null || orientation.length < 9 || local == null || local.length < 9) {
            return null;
        }
        float[] combined = new float[9];
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                combined[row * 3 + column] = orientation[row * 3] * local[column]
                        + orientation[row * 3 + 1] * local[3 + column]
                        + orientation[row * 3 + 2] * local[6 + column];
            }
        }
        return combined;
    }

    private static boolean finite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }

    public record BodyParts(ModelPart body, ModelPart leftArm, ModelPart rightArm, ModelPart leftLeg,
                            ModelPart rightLeg, String coverage) {
    }

    public record RawBox(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
    }
}
