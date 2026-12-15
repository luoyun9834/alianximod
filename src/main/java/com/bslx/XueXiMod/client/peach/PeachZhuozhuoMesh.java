package com.bslx.XueXiMod.client.peach;

import com.bslx.XueXiMod.XueXiMod;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.MeshData;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.NodeData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * 展开确认版子网格。顶点已是网格自身原点上的局部坐标，只补父到子的枢轴差。
 * drawNode 的外部 PoseStack 是绑定根空间；drawNodeLocal 的外部矩阵已是指定节点空间。
 * 默认姿态隐藏全部 BLOOM，显式局部绘制的那个节点除外。
 */
public final class PeachZhuozhuoMesh {
    public static final ResourceLocation HUSHOU = texture("hushou");
    public static final ResourceLocation TAOZHI = texture("taozhi");
    public static final ResourceLocation LIUBAN = texture("liuban");
    public static final ResourceLocation SANZHI = texture("sanzhi");
    public static final ResourceLocation FANGMU = texture("fangmu");
    private static final ResourceLocation[] TEXTURES = {HUSHOU, TAOZHI, LIUBAN, SANZHI, FANGMU};
    private static PeachZhuozhuoMesh current;
    private static PeachZhuozhuoPackage source;
    private final PeachZhuozhuoPackage pack;
    private final Map<String, Piece> pieces = new HashMap<>();

    private PeachZhuozhuoMesh(PeachZhuozhuoPackage pack) {
        this.pack = pack;
        for (MeshData mesh : pack.meshes().values()) {
            pieces.put(mesh.meshId(), new Piece(mesh));
        }
    }

    public static void invalidate() {
        current = null;
        source = null;
    }

    public static boolean available() {
        return current() != null;
    }

    public static PeachZhuozhuoMesh current() {
        PeachZhuozhuoPackage pack = PeachZhuozhuoPackage.current();
        if (pack == null) {
            invalidate();
            return null;
        }
        if (current != null && source == pack) {
            return current;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) {
            return null;
        }
        ResourceManager resources = minecraft.getResourceManager();
        for (ResourceLocation texture : TEXTURES) {
            if (!resources.getResource(texture).isPresent()) {
                return null;
            }
        }
        current = new PeachZhuozhuoMesh(pack);
        source = pack;
        return current;
    }

    public static ResourceLocation texture(int material) {
        int index = switch (material) {
            case 0 -> 0;
            case 1 -> 1;
            case 2 -> 2;
            case 7 -> 3;
            case 8 -> 4;
            default -> -1;
        };
        return index < 0 ? null : TEXTURES[index];
    }

    public PeachZhuozhuoPackage pack() {
        return this.pack;
    }

    /** 兼容入口：按默认姿态画该节点子树。组 UUID 会展开到实际网格。 */
    public void draw(PoseStack pose, VertexConsumer consumer, int light, String nodeId) {
        drawNode(pose, consumer, light, nodeId, this.pack.restPose());
    }

    /**
     * 按各子网格实际材质递归画局部子树。调用方根坐标放在外部矩阵里；
     * 这里补该节点全部祖先相对绑定根的变换，外部矩阵不要重复乘这些祖先。
     */
    public void drawNode(PoseStack pose, MultiBufferSource buffers, int packedLight, String nodeId) {
        drawNode(pose, buffers, packedLight, nodeId, this.pack.restPose());
    }

    /**
     * 与无姿态重载同一空间。姿态只替换命中节点的局部旋转、缩放和平移；
     * 不可见节点及其子节点不提交，因此不会给透明空区写深度。
     */
    public void drawNode(PoseStack pose, MultiBufferSource buffers, int packedLight, String nodeId,
                         PeachZhuozhuoNodePose nodePose) {
        if (buffers == null || this.pack.node(nodeId) == null) {
            return;
        }
        PeachZhuozhuoNodePose poseFilter = nodePose == null ? this.pack.restPose() : nodePose;
        pose.pushPose();
        if (ancestors(pose, nodeId)) {
            drawTree(pose, buffers, null, packedLight, nodeId, poseFilter, true, true);
        }
        pose.popPose();
    }

    /** 同一 consumer 入口。节点跨材质时仍按遍历到的第一张贴图提交，跨材质子树用缓冲区重载。 */
    public void drawNode(PoseStack pose, VertexConsumer consumer, int packedLight, String nodeId,
                         PeachZhuozhuoNodePose nodePose) {
        if (consumer == null || this.pack.node(nodeId) == null) {
            return;
        }
        PeachZhuozhuoNodePose poseFilter = nodePose == null ? this.pack.restPose() : nodePose;
        pose.pushPose();
        if (ancestors(pose, nodeId)) {
            drawTree(pose, null, consumer, packedLight, nodeId, poseFilter, true, true);
        }
        pose.popPose();
    }

    /**
     * 外部矩阵已经是该节点的解析空间：原点在节点枢轴，轴向为节点局部轴。
     * 不再乘绑定根到此节点的目录祖先，也不再乘此节点自己的枢轴和绑定旋转。
     */
    public void drawNodeLocal(PoseStack pose, MultiBufferSource buffers, int packedLight, String nodeId) {
        drawNodeLocal(pose, buffers, packedLight, nodeId, null);
    }

    /**
     * 与无姿态的局部重载同一根空间。显式姿态若隐藏该节点则整棵不画；
     * 不传姿态时仍画该节点，后代继续按默认姿态过滤。
     */
    public void drawNodeLocal(PoseStack pose, MultiBufferSource buffers, int packedLight, String nodeId,
                             PeachZhuozhuoNodePose nodePose) {
        drawLocal(pose, buffers, null, packedLight, nodeId, nodePose);
    }

    /** 单材质局部入口。跨材质子树仍应使用缓冲区重载。 */
    public void drawNodeLocal(PoseStack pose, VertexConsumer consumer, int packedLight, String nodeId,
                             PeachZhuozhuoNodePose nodePose) {
        drawLocal(pose, null, consumer, packedLight, nodeId, nodePose);
    }

    private void drawLocal(PoseStack pose, MultiBufferSource buffers, VertexConsumer consumer, int packedLight,
                           String nodeId, PeachZhuozhuoNodePose nodePose) {
        if ((buffers == null && consumer == null) || this.pack.node(nodeId) == null) {
            return;
        }
        PeachZhuozhuoNodePose poseFilter = nodePose == null ? this.pack.restPose() : nodePose;
        if (nodePose != null && !poseFilter.visible(nodeId)) {
            return;
        }
        pose.pushPose();
        drawTree(pose, buffers, consumer, packedLight, nodeId, poseFilter, false, false);
        pose.popPose();
    }

    private boolean ancestors(PoseStack pose, String nodeId) {
        NodeData node = this.pack.node(nodeId);
        if (node == null) {
            return false;
        }
        if (!node.parent().isEmpty() && !ancestors(pose, node.parent())) {
            return false;
        }
        if (!node.parent().isEmpty()) {
            applyNode(pose, node.parent(), null);
        }
        return true;
    }

    private void drawTree(PoseStack pose, MultiBufferSource buffers, VertexConsumer consumer, int packedLight,
                          String nodeId, PeachZhuozhuoNodePose nodePose, boolean applySelf, boolean honorVisibility) {
        NodeData node = this.pack.node(nodeId);
        if (node == null || (honorVisibility && !nodePose.visible(nodeId))) {
            return;
        }
        pose.pushPose();
        if (applySelf) {
            applyNode(pose, nodeId, nodePose);
        }
        Piece piece = this.pieces.get(nodeId);
        if (piece != null) {
            VertexConsumer target = consumer;
            if (target == null && buffers != null) {
                ResourceLocation texture = texture(piece.texture);
                RenderType type = texture == null ? null : PeachZhuozhuoMaterial.cached(texture);
                target = type == null ? null : buffers.getBuffer(type);
            }
            if (target != null) {
                emit(pose, target, packedLight, piece);
            }
        }
        for (String child : node.children()) {
            drawTree(pose, buffers, consumer, packedLight, child, nodePose, true, true);
        }
        pose.popPose();
    }

    private static void applyNode(PoseStack pose, String nodeId, PeachZhuozhuoNodePose nodePose) {
        NodeData node = source.node(nodeId);
        NodeData parent = node.parent().isEmpty() ? null : source.node(node.parent());
        float originX = node.origin()[0];
        float originY = node.origin()[1];
        float originZ = node.origin()[2];
        float parentX = parent == null ? 0.0F : parent.origin()[0];
        float parentY = parent == null ? 0.0F : parent.origin()[1];
        float parentZ = parent == null ? 0.0F : parent.origin()[2];
        pose.translate((originX - parentX) / 16.0F, (originY - parentY) / 16.0F, (originZ - parentZ) / 16.0F);
        float[] translation = nodePose == null ? null : nodePose.translationBlocks(nodeId);
        if (translation != null && translation.length >= 3) {
            pose.translate(translation[0], translation[1], translation[2]);
        }
        float[] rotation = nodePose == null ? null : nodePose.rotationDegrees(nodeId);
        if (rotation == null || rotation.length < 3) {
            rotation = node.rotation();
        }
        pose.mulPose(new Quaternionf().rotateZ((float) Math.toRadians(rotation[2]))
                .rotateY((float) Math.toRadians(rotation[1]))
                .rotateX((float) Math.toRadians(rotation[0])));
        float[] scale = nodePose == null ? null : nodePose.scale(nodeId);
        if (scale != null && scale.length >= 3) {
            pose.scale(scale[0], scale[1], scale[2]);
        }
    }

    private static void emit(PoseStack pose, VertexConsumer consumer, int light, Piece piece) {
        Matrix4f matrix = pose.last().pose();
        Matrix3f normalMatrix = pose.last().normal();
        Vector3f point = new Vector3f();
        Vector3f normal = new Vector3f();
        for (int corner = 0; corner + 2 < piece.indices.length; corner += 3) {
            write(consumer, matrix, normalMatrix, point, normal, piece, piece.indices[corner], light);
            write(consumer, matrix, normalMatrix, point, normal, piece, piece.indices[corner + 1], light);
            write(consumer, matrix, normalMatrix, point, normal, piece, piece.indices[corner + 2], light);
        }
    }

    private static void write(VertexConsumer consumer, Matrix4f matrix, Matrix3f normalMatrix, Vector3f point,
                              Vector3f normal, Piece piece, int vertex, int light) {
        point.set(piece.positions[vertex * 3], piece.positions[vertex * 3 + 1], piece.positions[vertex * 3 + 2])
                .mulPosition(matrix);
        normal.set(piece.normals[vertex * 3], piece.normals[vertex * 3 + 1], piece.normals[vertex * 3 + 2])
                .mul(normalMatrix);
        if (normal.lengthSquared() > 1.0E-8F) {
            normal.normalize();
        }
        consumer.vertex(point.x, point.y, point.z).color(255, 255, 255, 255)
                .uv(piece.uvs[vertex * 2], piece.uvs[vertex * 2 + 1]).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(normal.x, normal.y, normal.z).endVertex();
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(XueXiMod.MOD_ID, "textures/effect/peach_zhuozhuo/" + name + ".png");
    }

    private static final class Piece {
        private final int texture;
        private final int[] indices;
        private final float[] positions;
        private final float[] uvs;
        private final float[] normals;

        private Piece(MeshData mesh) {
            this.texture = mesh.faceTextures().length == 0 ? -1 : mesh.faceTextures()[0];
            this.indices = mesh.indices();
            this.positions = mesh.positions();
            this.uvs = mesh.uvs();
            this.normals = mesh.normals();
        }
    }
}
