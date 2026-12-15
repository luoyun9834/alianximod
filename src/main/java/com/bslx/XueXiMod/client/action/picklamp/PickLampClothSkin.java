package com.bslx.XueXiMod.client.action.picklamp;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

/** 241 帧八骨蒙皮矩阵。每帧按确认版顺序存放列主序世界矩阵乘逆绑定。 */
public final class PickLampClothSkin {
    public static final ResourceLocation LOCATION = ResourceLocation.fromNamespaceAndPath(
            "xueximod", "models/effect/fire_pick_lamp_cloth_v1r3_matrices.f32");
    public static final int FRAME_COUNT = 241;
    public static final float FRAME_STEP_SECONDS = 0.005F;

    private final float[] matrices;

    private PickLampClothSkin(float[] matrices) {
        this.matrices = matrices;
    }

    public static PickLampClothSkin load() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) {
            return null;
        }
        try {
            Resource resource = minecraft.getResourceManager().getResourceOrThrow(LOCATION);
            try (InputStream input = resource.open()) {
                return decode(input.readAllBytes());
            }
        } catch (RuntimeException | IOException failure) {
            return null;
        }
    }

    static PickLampClothSkin decode(byte[] encoded) {
        int expected = FRAME_COUNT * PickLampClothMesh.BONE_COUNT * 16;
        if (encoded == null || encoded.length != expected * 4) {
            return null;
        }
        ByteBuffer buffer = ByteBuffer.wrap(encoded).order(ByteOrder.LITTLE_ENDIAN);
        float[] matrices = new float[expected];
        for (int index = 0; index < expected; index++) {
            matrices[index] = buffer.getFloat();
            if (!Float.isFinite(matrices[index])) {
                return null;
            }
        }
        return new PickLampClothSkin(matrices);
    }

    public void sample(float elapsedSeconds, float[] destination) {
        if (destination == null || destination.length < PickLampClothMesh.BONE_COUNT * 16) {
            return;
        }
        float elapsed = Float.isFinite(elapsedSeconds) ? elapsedSeconds : 0.0F;
        float frame = elapsed / FRAME_STEP_SECONDS;
        int first = (int) Math.floor(frame);
        if (first < 0) {
            first = 0;
        }
        if (first >= FRAME_COUNT - 1) {
            copyFrame(FRAME_COUNT - 1, destination);
            return;
        }
        float weight = frame - first;
        if (!Float.isFinite(weight) || weight <= 0.0F) {
            copyFrame(first, destination);
            return;
        }
        if (weight >= 1.0F) {
            copyFrame(first + 1, destination);
            return;
        }
        int firstOffset = first * PickLampClothMesh.BONE_COUNT * 16;
        int secondOffset = firstOffset + PickLampClothMesh.BONE_COUNT * 16;
        for (int element = 0; element < PickLampClothMesh.BONE_COUNT * 16; element++) {
            float from = this.matrices[firstOffset + element];
            destination[element] = from + (this.matrices[secondOffset + element] - from) * weight;
        }
    }

    private void copyFrame(int frameIndex, float[] destination) {
        int offset = frameIndex * PickLampClothMesh.BONE_COUNT * 16;
        System.arraycopy(this.matrices, offset, destination, 0, PickLampClothMesh.BONE_COUNT * 16);
    }
}
