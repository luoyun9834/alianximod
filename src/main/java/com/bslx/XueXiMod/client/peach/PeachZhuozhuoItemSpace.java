package com.bslx.XueXiMod.client.peach;

import org.joml.Matrix4f;

/**
 * 护手花与木剑顶点的纯矩阵。
 * display 已在 Centered Item Space。木剑顶点仍在 [0,1]^3，只有 swordVertices 补一次 -0.5。
 * 插座本身已是居中像素，护手花和游瓣直接乘 display，不再平移半格。
 */
public final class PeachZhuozhuoItemSpace {
    private PeachZhuozhuoItemSpace() {
    }

    /** 与 ItemRenderer 写入剑顶点的那一次居中相同：只右乘一个 -0.5。 */
    public static Matrix4f swordVertices(Matrix4f display) {
        return new Matrix4f(display).translate(-0.5F, -0.5F, -0.5F);
    }

    /** 第三人称和其他非第一人称通道。左手抚剑仍只镜像 Z。 */
    public static Matrix4f thirdPersonArt(Matrix4f display, Matrix4f socketArtToItem, boolean mirrorStroke) {
        Matrix4f placed = new Matrix4f(display);
        if (mirrorStroke) {
            placed.scale(1.0F, 1.0F, -1.0F);
        }
        return placed.mul(socketArtToItem);
    }

    /** 第一人称：插座已在居中物品空间，直接乘 display。 */
    public static Matrix4f firstPersonArt(Matrix4f display, Matrix4f socketArtToItem) {
        return new Matrix4f(display).mul(socketArtToItem);
    }

    public static Matrix4f firstPersonGuard(Matrix4f display, Matrix4f socketArtToItem, Matrix4f guardPivot) {
        return firstPersonArt(display, socketArtToItem).mul(guardPivot);
    }
}
