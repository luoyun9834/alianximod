package com.bslx.XueXiMod.client.peach;

import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.Channel;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.ClipData;
import com.bslx.XueXiMod.client.peach.PeachZhuozhuoPackage.NodeData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 按节点覆盖绑定姿态。旋转是局部欧拉替换，不是再叠一层；平移单位是格。
 * 一个实例只表示一个时刻。要叠多段剪辑时自行实现本接口，不要把父级变换再乘进外部矩阵。
 */
public interface PeachZhuozhuoNodePose {
    /** 包内用 0.0001 作为隐藏哨兵；不高于此值的缩放不画，也不写深度。 */
    float HIDDEN_SCALE = 0.001F;

    boolean visible(String nodeId);

    /** @return XYZ 度；null 用绑定旋转 */
    float[] rotationDegrees(String nodeId);

    /** @return null 表示不另做缩放 */
    float[] scale(String nodeId);

    /** @return 父级空间里的额外平移，单位格；null 表示零 */
    default float[] translationBlocks(String nodeId) {
        return null;
    }

    static PeachZhuozhuoNodePose rest(PeachZhuozhuoPackage pack) {
        Set<String> hidden = new HashSet<>();
        if (pack != null) {
            for (NodeData node : pack.nodes().values()) {
                if (node.name().startsWith("BLOOM_")) {
                    hideTree(pack, node.id(), hidden);
                }
            }
        }
        return new PeachZhuozhuoSample(hidden, Map.of(), Map.of(), Map.of());
    }

    /** 未知剪辑返回 null。时间按剪辑长度夹紧，旋转取最短弧后再线性插值。 */
    static PeachZhuozhuoNodePose clip(PeachZhuozhuoPackage pack, String name, float seconds) {
        ClipData clip = pack == null ? null : pack.clip(name);
        if (clip == null) {
            return null;
        }
        float time = Math.max(0.0F, Math.min(seconds, clip.length()));
        Set<String> hidden = new HashSet<>();
        for (NodeData node : pack.nodes().values()) {
            if (node.name().startsWith("BLOOM_")) {
                hideTree(pack, node.id(), hidden);
            }
        }
        Map<String, float[]> rotation = new HashMap<>();
        Map<String, float[]> scale = new HashMap<>();
        Map<String, float[]> translation = new HashMap<>();
        for (Map.Entry<String, Channel> entry : clip.channels().entrySet()) {
            Channel channel = entry.getValue();
            float[] sampledRotation = sample(time, channel.rotationTimes(), channel.rotation(), true);
            float[] sampledScale = sample(time, channel.scaleTimes(), channel.scale(), false);
            float[] sampledPosition = sample(time, channel.positionTimes(), channel.position(), false);
            if (sampledRotation != null) {
                rotation.put(entry.getKey(), sampledRotation);
            }
            if (sampledScale != null) {
                scale.put(entry.getKey(), sampledScale);
                if (hiddenScale(sampledScale)) {
                    hidden.add(entry.getKey());
                }
            }
            if (sampledPosition != null) {
                translation.put(entry.getKey(), new float[]{
                        sampledPosition[0] / 16.0F, sampledPosition[1] / 16.0F, sampledPosition[2] / 16.0F});
            }
            NodeData node = pack.node(entry.getKey());
            if (node != null && node.name().startsWith("BLOOM_") && !hiddenScale(sampledScale)) {
                revealTree(pack, node.id(), hidden);
            }
        }
        return new PeachZhuozhuoSample(hidden, rotation, scale, translation);
    }

    private static void hideTree(PeachZhuozhuoPackage pack, String nodeId, Set<String> hidden) {
        hidden.add(nodeId);
        NodeData node = pack.node(nodeId);
        if (node == null) {
            return;
        }
        for (String child : node.children()) {
            hideTree(pack, child, hidden);
        }
    }

    private static void revealTree(PeachZhuozhuoPackage pack, String nodeId, Set<String> hidden) {
        hidden.remove(nodeId);
        NodeData node = pack.node(nodeId);
        if (node == null) {
            return;
        }
        for (String child : node.children()) {
            revealTree(pack, child, hidden);
        }
    }

    private static boolean hiddenScale(float[] scale) {
        return scale != null && Math.abs(scale[0]) <= HIDDEN_SCALE && Math.abs(scale[1]) <= HIDDEN_SCALE
                && Math.abs(scale[2]) <= HIDDEN_SCALE;
    }

    private static float[] sample(float time, float[] times, float[] values, boolean angles) {
        if (times == null || times.length == 0 || values == null) {
            return null;
        }
        if (time <= times[0]) {
            return copy(values, 0);
        }
        int last = times.length - 1;
        if (time >= times[last]) {
            return copy(values, last * 3);
        }
        int lower = 0;
        while (lower + 1 < times.length && times[lower + 1] <= time) {
            lower++;
        }
        int upper = Math.min(lower + 1, last);
        float span = times[upper] - times[lower];
        float weight = span <= 1.0E-6F ? 0.0F : (time - times[lower]) / span;
        float[] sampled = new float[3];
        for (int channel = 0; channel < 3; channel++) {
            float start = values[lower * 3 + channel];
            float end = values[upper * 3 + channel];
            if (angles) {
                float delta = end - start;
                if (delta > 180.0F) {
                    end -= 360.0F;
                } else if (delta < -180.0F) {
                    end += 360.0F;
                }
            }
            sampled[channel] = start + (end - start) * weight;
        }
        return sampled;
    }

    private static float[] copy(float[] values, int offset) {
        return new float[]{values[offset], values[offset + 1], values[offset + 2]};
    }
}

final class PeachZhuozhuoSample implements PeachZhuozhuoNodePose {
    private final Set<String> hidden;
    private final Map<String, float[]> rotation;
    private final Map<String, float[]> scale;
    private final Map<String, float[]> translation;

    PeachZhuozhuoSample(Set<String> hidden, Map<String, float[]> rotation, Map<String, float[]> scale,
                        Map<String, float[]> translation) {
        this.hidden = hidden;
        this.rotation = rotation;
        this.scale = scale;
        this.translation = translation;
    }

    @Override
    public boolean visible(String nodeId) {
        return !this.hidden.contains(nodeId);
    }

    @Override
    public float[] rotationDegrees(String nodeId) {
        return copy(this.rotation.get(nodeId));
    }

    @Override
    public float[] scale(String nodeId) {
        return copy(this.scale.get(nodeId));
    }

    @Override
    public float[] translationBlocks(String nodeId) {
        return copy(this.translation.get(nodeId));
    }

    private static float[] copy(float[] values) {
        return values == null ? null : values.clone();
    }
}
