package com.bslx.XueXiMod.client;

import com.bslx.XueXiMod.shu.technique.release.domain.DomainSightStore;
import com.bslx.XueXiMod.shu.technique.release.domain.DomainVisual;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** 每个活跃重压一份 16 纹素/格的水体遮罩。干岸为零，水下按深度带写 1..4。 */
final class DeepPressureV7MaskTexture {
    private static final int FIELD_LIMIT = 8;
    private static final Mask[] MASKS = new Mask[FIELD_LIMIT];

    private DeepPressureV7MaskTexture() {
    }

    static int[] upload(Minecraft minecraft, DomainSightStore.Sight[] sights, int count) {
        int[] textures = new int[FIELD_LIMIT];
        Level level = minecraft.level;
        for (int slot = 0; slot < FIELD_LIMIT; slot++) {
            if (slot >= count || sights[slot] == null || level == null) {
                textures[slot] = 0;
                continue;
            }
            textures[slot] = mask(slot).upload(level, sights[slot].bounds());
        }
        return textures;
    }

    private static Mask mask(int slot) {
        if (MASKS[slot] == null) {
            MASKS[slot] = new Mask();
        }
        return MASKS[slot];
    }

    static boolean accepts(DomainSightStore.Sight sight, long now) {
        return sight.visual() == DomainVisual.PRESSURE && now < sight.visualEnd();
    }

    private static final class Mask {
        private int texture;
        private int width;
        private int height;

        int upload(Level level, AABB box) {
            int nextWidth = Math.max(1, (int) Math.ceil((box.maxX - box.minX + DeepPressureV7Mask.OUTSIDE_MARGIN * 2.0D)
                    * DeepPressureV7Mask.MASK_SCALE));
            int nextHeight = Math.max(1, (int) Math.ceil((box.maxZ - box.minZ + DeepPressureV7Mask.OUTSIDE_MARGIN * 2.0D)
                    * DeepPressureV7Mask.MASK_SCALE));
            ByteBuffer pixels = ByteBuffer.allocateDirect(nextWidth * nextHeight * 4).order(ByteOrder.nativeOrder());
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            int bottom = (int) Math.floor(box.minY);
            int top = (int) Math.floor(box.maxY);
            double originX = box.minX - DeepPressureV7Mask.OUTSIDE_MARGIN;
            double originZ = box.minZ - DeepPressureV7Mask.OUTSIDE_MARGIN;
            double spanX = box.maxX - box.minX + DeepPressureV7Mask.OUTSIDE_MARGIN * 2.0D;
            double spanZ = box.maxZ - box.minZ + DeepPressureV7Mask.OUTSIDE_MARGIN * 2.0D;
            for (int row = 0; row < nextHeight; row++) {
                double worldZ = originZ + (row + 0.5D) / nextHeight * spanZ;
                int cellZ = (int) Math.floor(worldZ);
                for (int column = 0; column < nextWidth; column++) {
                    double worldX = originX + (column + 0.5D) / nextWidth * spanX;
                    int cellX = (int) Math.floor(worldX);
                    int value = 0;
                    if (DeepPressureV7Mask.insideMargin(box, worldX, box.minY, worldZ)) {
                        double surface = box.minY;
                        boolean found = false;
                        for (int cellY = top; cellY >= bottom; cellY--) {
                            FluidState fluid = level.getFluidState(cursor.set(cellX, cellY, cellZ));
                            if (!DeepPressureV7Mask.accepted(fluid)) {
                                continue;
                            }
                            found = true;
                            surface = cellY + fluid.getHeight(level, cursor);
                            break;
                        }
                        if (found) {
                            double sampleY = Math.min(surface - 0.02D, box.maxY - 0.02D);
                            value = DeepPressureV7Mask.band(box, sampleY) + 1;
                        }
                    }
                    pixels.put((byte) value).put((byte) 0).put((byte) 0).put((byte) 255);
                }
            }
            pixels.flip();
            if (texture == 0) {
                texture = TextureUtil.generateTextureId();
            }
            GlStateManager._bindTexture(texture);
            if (width != nextWidth || height != nextHeight) {
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, nextWidth, nextHeight, 0,
                        GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
                width = nextWidth;
                height = nextHeight;
            } else {
                GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, nextWidth, nextHeight,
                        GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            }
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GlStateManager._bindTexture(0);
            return texture;
        }
    }
}
