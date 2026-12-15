package com.bslx.XueXiMod.client.action.picklamp;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

/** 挑灯确认版六个衣裤网格。顶点、权重和三角都只从这一份资源读取。 */
public final class PickLampClothMesh {
    public static final ResourceLocation LOCATION = ResourceLocation.fromNamespaceAndPath(
            "xueximod", "models/effect/fire_pick_lamp_cloth_v1r3.bin");
    public static final int BONE_COUNT = 8;
    public static final int MESH_COUNT = 6;
    private static final int EXPECTED_POSITIONS = 264;

    private final float[] positions;
    private final float[] textureCoordinates;
    private final int[] influenceCounts;
    private final int[] influenceBones;
    private final float[] influenceWeights;
    private final int[] cornerPositions;
    private final int[] cornerCoordinates;
    private final int[] meshCornerStarts;
    private final int[] meshCornerCounts;

    private PickLampClothMesh(
            float[] positions,
            float[] textureCoordinates,
            int[] influenceCounts,
            int[] influenceBones,
            float[] influenceWeights,
            int[] cornerPositions,
            int[] cornerCoordinates,
            int[] meshCornerStarts,
            int[] meshCornerCounts) {
        this.positions = positions;
        this.textureCoordinates = textureCoordinates;
        this.influenceCounts = influenceCounts;
        this.influenceBones = influenceBones;
        this.influenceWeights = influenceWeights;
        this.cornerPositions = cornerPositions;
        this.cornerCoordinates = cornerCoordinates;
        this.meshCornerStarts = meshCornerStarts;
        this.meshCornerCounts = meshCornerCounts;
    }

    public static PickLampClothMesh load() {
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

    static PickLampClothMesh decode(byte[] encoded) {
        if (encoded == null || encoded.length < 20) {
            return null;
        }
        ByteBuffer buffer = ByteBuffer.wrap(encoded).order(ByteOrder.LITTLE_ENDIAN);
        if (buffer.getInt() != 0x4C434C50 || buffer.getInt() != 1) {
            return null;
        }
        int positionCount = buffer.getInt();
        int coordinateCount = buffer.getInt();
        int meshCount = buffer.getInt();
        if (positionCount != EXPECTED_POSITIONS || coordinateCount < 1 || meshCount != MESH_COUNT) {
            return null;
        }
        if (buffer.remaining() < positionCount * 12 + coordinateCount * 8) {
            return null;
        }
        float[] positions = readFloats(buffer, positionCount * 3);
        float[] coordinates = readFloats(buffer, coordinateCount * 2);
        if (positions.length != positionCount * 3 || coordinates.length != coordinateCount * 2) {
            return null;
        }
        int[] influenceCounts = new int[positionCount];
        int[] influenceBones = new int[positionCount * 2];
        float[] influenceWeights = new float[positionCount * 2];
        int packedIndex = 0;
        for (int positionIndex = 0; positionIndex < positionCount; positionIndex++) {
            if (!buffer.hasRemaining()) {
                return null;
            }
            int influenceCount = buffer.get() & 0xFF;
            if (influenceCount < 1 || influenceCount > 2 || buffer.remaining() < influenceCount * 5) {
                return null;
            }
            influenceCounts[positionIndex] = influenceCount;
            float weightTotal = 0.0F;
            for (int influenceSlot = 0; influenceSlot < influenceCount; influenceSlot++) {
                int boneIndex = buffer.get() & 0xFF;
                float weight = buffer.getFloat();
                if (boneIndex >= BONE_COUNT || !Float.isFinite(weight) || weight <= 0.0F) {
                    return null;
                }
                influenceBones[packedIndex] = boneIndex;
                influenceWeights[packedIndex] = weight;
                weightTotal += weight;
                packedIndex++;
            }
            if (!Float.isFinite(weightTotal) || Math.abs(weightTotal - 1.0F) > 0.002F) {
                return null;
            }
        }
        if (packedIndex != positionCount * 2) {
            influenceBones = java.util.Arrays.copyOf(influenceBones, packedIndex);
            influenceWeights = java.util.Arrays.copyOf(influenceWeights, packedIndex);
        }
        int cornerCount = (buffer.remaining() - meshCount * 8) / 8;
        if (cornerCount < MESH_COUNT * 3 || cornerCount % 3 != 0) {
            return null;
        }
        int[] cornerPositions = readInts(buffer, cornerCount);
        int[] cornerCoordinates = readInts(buffer, cornerCount);
        int[] meshStarts = new int[meshCount];
        int[] meshCounts = new int[meshCount];
        int consumed = 0;
        for (int meshIndex = 0; meshIndex < meshCount; meshIndex++) {
            meshStarts[meshIndex] = buffer.getInt();
            meshCounts[meshIndex] = buffer.getInt();
            if (meshStarts[meshIndex] != consumed || meshCounts[meshIndex] < 3 || meshCounts[meshIndex] % 3 != 0) {
                return null;
            }
            consumed += meshCounts[meshIndex];
        }
        if (consumed != cornerCount || buffer.hasRemaining()) {
            return null;
        }
        for (int cornerIndex = 0; cornerIndex < cornerCount; cornerIndex++) {
            if (cornerPositions[cornerIndex] < 0 || cornerPositions[cornerIndex] >= positionCount
                    || cornerCoordinates[cornerIndex] < 0 || cornerCoordinates[cornerIndex] >= coordinateCount) {
                return null;
            }
        }
        return new PickLampClothMesh(
                positions, coordinates, influenceCounts, influenceBones, influenceWeights,
                cornerPositions, cornerCoordinates, meshStarts, meshCounts);
    }

    public int positionCount() {
        return this.influenceCounts.length;
    }

    public float position(int positionIndex, int axis) {
        return this.positions[positionIndex * 3 + axis];
    }

    public int influenceCount(int positionIndex) {
        return this.influenceCounts[positionIndex];
    }

    public int influenceStart(int positionIndex) {
        int start = 0;
        for (int earlier = 0; earlier < positionIndex; earlier++) {
            start += this.influenceCounts[earlier];
        }
        return start;
    }

    public int boneAt(int packedIndex) {
        return this.influenceBones[packedIndex];
    }

    public float weightAt(int packedIndex) {
        return this.influenceWeights[packedIndex];
    }

    public int meshCornerStart(int meshIndex) {
        return this.meshCornerStarts[meshIndex];
    }

    public int meshCornerCount(int meshIndex) {
        return this.meshCornerCounts[meshIndex];
    }

    public int cornerPosition(int cornerIndex) {
        return this.cornerPositions[cornerIndex];
    }

    public float cornerU(int cornerIndex) {
        return this.textureCoordinates[this.cornerCoordinates[cornerIndex] * 2];
    }

    public float cornerV(int cornerIndex) {
        return this.textureCoordinates[this.cornerCoordinates[cornerIndex] * 2 + 1];
    }

    private static float[] readFloats(ByteBuffer buffer, int count) {
        if (count < 0 || buffer.remaining() < count * 4) {
            return new float[0];
        }
        float[] values = new float[count];
        for (int index = 0; index < count; index++) {
            values[index] = buffer.getFloat();
            if (!Float.isFinite(values[index])) {
                return new float[0];
            }
        }
        return values;
    }

    private static int[] readInts(ByteBuffer buffer, int count) {
        if (buffer.remaining() < count * 4) {
            return new int[0];
        }
        int[] values = new int[count];
        for (int index = 0; index < count; index++) {
            values[index] = buffer.getInt();
        }
        return values;
    }
}
