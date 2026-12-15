#version 150

uniform sampler2D SceneColor;
uniform sampler2D SceneDepth;
uniform sampler2D Mask0;
uniform sampler2D Mask1;
uniform sampler2D Mask2;
uniform sampler2D Mask3;
uniform sampler2D Mask4;
uniform sampler2D Mask5;
uniform sampler2D Mask6;
uniform sampler2D Mask7;
uniform mat4 InverseProjection;
uniform mat4 ViewToWorld;
uniform vec3 Camera;
uniform vec2 Screen;
uniform vec2 NearFar;
uniform int FieldCount;
uniform float Fields[96];

out vec4 fragColor;

float field(int slot, int part) {
    return Fields[slot * 12 + part];
}

float sceneDepth(ivec2 pixel) {
    ivec2 size = textureSize(SceneDepth, 0);
    ivec2 clamped = clamp(pixel, ivec2(0), size - ivec2(1));
    return texelFetch(SceneDepth, clamped, 0).r;
}

vec3 worldAt(vec2 pixel, float depth) {
    vec2 normalized = pixel / Screen;
    vec4 clip = vec4(normalized * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 view = InverseProjection * clip;
    vec3 eye = view.xyz / view.w;
    vec3 forward = mat3(ViewToWorld) * vec3(eye.x, eye.y, -eye.z);
    return Camera + forward;
}

float linearize(float depth) {
    float nearPlane = NearFar.x;
    float farPlane = NearFar.y;
    return 2.0 * nearPlane * farPlane / (farPlane + nearPlane - (depth * 2.0 - 1.0) * (farPlane - nearPlane));
}

bool insideBox(vec3 world, int slot) {
    return world.x >= field(slot, 0) && world.x <= field(slot, 3)
        && world.z >= field(slot, 2) && world.z <= field(slot, 5);
}

bool insideMargin(vec3 world, int slot) {
    return world.x >= field(slot, 0) - 0.25 && world.x <= field(slot, 3) + 0.25
        && world.z >= field(slot, 2) - 0.25 && world.z <= field(slot, 5) + 0.25;
}

int bandOf(vec3 world, int slot) {
    float span = max(0.001, field(slot, 4) - field(slot, 1));
    float depth = clamp((field(slot, 4) - world.y) / span, 0.0, 1.0);
    if (depth < 0.22) return 0;
    if (depth < 0.45) return 1;
    if (depth < 0.72) return 2;
    return 3;
}

int maskAt(int slot, vec3 world) {
    vec2 origin = vec2(field(slot, 0), field(slot, 2)) - vec2(0.25);
    vec2 span = vec2(field(slot, 3) - field(slot, 0), field(slot, 5) - field(slot, 2)) + vec2(0.5);
    vec2 uv = (vec2(world.x, world.z) - origin) / max(span, vec2(0.001));
    vec4 sampleColor;
    if (slot == 0) sampleColor = texture(Mask0, uv);
    else if (slot == 1) sampleColor = texture(Mask1, uv);
    else if (slot == 2) sampleColor = texture(Mask2, uv);
    else if (slot == 3) sampleColor = texture(Mask3, uv);
    else if (slot == 4) sampleColor = texture(Mask4, uv);
    else if (slot == 5) sampleColor = texture(Mask5, uv);
    else if (slot == 6) sampleColor = texture(Mask6, uv);
    else sampleColor = texture(Mask7, uv);
    return int(sampleColor.r * 255.0 + 0.5);
}

ivec2 shiftFor(vec3 world, int slot) {
    int covered = maskAt(slot, world);
    if (covered <= 0) return ivec2(0);
    int band = bandOf(world, slot);
    int amount = int(field(slot, 6 + band) + 0.5);
    if (world.y > field(slot, 4) - 0.08) amount = min(amount, 1);
    float toe = field(slot, 10);
    vec2 center = vec2((field(slot, 0) + field(slot, 3)) * 0.5, (field(slot, 2) + field(slot, 5)) * 0.5);
    vec2 outward = vec2(world.x, world.z) - center;
    float outside = max(max(field(slot, 0) - world.x, world.x - field(slot, 3)),
                        max(field(slot, 2) - world.z, world.z - field(slot, 5)));
    if (outside > 0.0) {
        amount = clamp(amount, 0, 2);
        if (abs(outward.x) > abs(outward.y)) {
            return ivec2(outward.x < 0.0 ? amount : -amount, 0);
        }
        return ivec2(0, outward.y < 0.0 ? amount : -amount);
    }
    if (band >= 3) {
        amount = max(0, amount + int(sign(toe)));
    }
    bool flip = mod(floor(world.x + world.z), 2.0) < 1.0;
    int signedAmount = flip ? amount : -amount;
    if (abs(outward.x) >= abs(outward.y)) {
        return ivec2(outward.x >= 0.0 ? signedAmount : -signedAmount, 0);
    }
    return ivec2(0, outward.y >= 0.0 ? signedAmount : -signedAmount);
}

bool foregroundBreak(ivec2 pixel, ivec2 source) {
    float here = sceneDepth(pixel);
    float there = sceneDepth(source);
    float gap = abs(linearize(here) - linearize(there));
    return gap > 0.45 && linearize(here) + 0.20 < linearize(there);
}

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    vec4 original = texelFetch(SceneColor, pixel, 0);
    float depth = sceneDepth(pixel);
    if (depth >= 1.0 || FieldCount <= 0) {
        fragColor = original;
        return;
    }
    vec3 world = worldAt(gl_FragCoord.xy, depth);
    ivec2 chosen = ivec2(0);
    bool hit = false;
    for (int slot = 0; slot < 8; slot++) {
        if (slot >= FieldCount) break;
        if (!insideMargin(world, slot)) continue;
        chosen = shiftFor(world, slot);
        hit = chosen.x != 0 || chosen.y != 0;
        if (hit) break;
    }
    if (!hit) {
        fragColor = original;
        return;
    }
    ivec2 source = pixel - chosen;
    ivec2 size = textureSize(SceneColor, 0);
    if (source.x < 0 || source.y < 0 || source.x >= size.x || source.y >= size.y || foregroundBreak(pixel, source)) {
        fragColor = original;
        return;
    }
    fragColor = texelFetch(SceneColor, source, 0);
}
