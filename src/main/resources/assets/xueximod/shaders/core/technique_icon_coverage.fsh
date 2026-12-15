#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;

in vec2 texCoord0;

out vec4 fragColor;

void main() {
    ivec2 size = textureSize(Sampler0, 0);
    vec2 deriv = vec2(
            length(vec2(dFdx(texCoord0.x), dFdy(texCoord0.x))),
            length(vec2(dFdx(texCoord0.y), dFdy(texCoord0.y))));
    vec2 span = max(deriv * vec2(size), vec2(1.0 / 1024.0));
    if (span.x <= 1.001 && span.y <= 1.001) {
        ivec2 pixel = clamp(ivec2(texCoord0 * vec2(size)), ivec2(0), size - 1);
        vec4 color = texelFetch(Sampler0, pixel, 0);
        if (color.a == 0.0) {
            discard;
        }
        fragColor = color * ColorModulator;
        return;
    }

    vec2 center = texCoord0 * vec2(size);
    vec2 minTexel = center - span * 0.5;
    vec2 maxTexel = center + span * 0.5;
    ivec2 start = clamp(ivec2(floor(minTexel)), ivec2(0), size - 1);
    ivec2 finish = clamp(ivec2(ceil(maxTexel)) - 1, ivec2(0), size - 1);
    vec3 color = vec3(0.0);
    float weight = 0.0;
    float area = max(span.x * span.y, 0.0001);
    for (int y = 0; y < 6; y++) {
        int sourceY = start.y + y;
        if (sourceY > finish.y) {
            break;
        }
        float y0 = max(minTexel.y, float(sourceY));
        float y1 = min(maxTexel.y, float(sourceY + 1));
        float height = y1 - y0;
        if (height <= 0.0) {
            continue;
        }
        for (int x = 0; x < 6; x++) {
            int sourceX = start.x + x;
            if (sourceX > finish.x) {
                break;
            }
            float x0 = max(minTexel.x, float(sourceX));
            float x1 = min(maxTexel.x, float(sourceX + 1));
            float width = x1 - x0;
            if (width <= 0.0) {
                continue;
            }
            vec4 texel = texelFetch(Sampler0, ivec2(sourceX, sourceY), 0);
            float covered = width * height * texel.a;
            color += texel.rgb * covered;
            weight += covered;
        }
    }
    if (weight <= 0.0) {
        discard;
    }
    fragColor = vec4(color / weight, weight / area) * ColorModulator;
}
