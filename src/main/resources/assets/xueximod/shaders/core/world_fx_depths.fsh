#version 150
uniform sampler2D Opaque;
uniform sampler2D Items;
uniform sampler2D Weather;
out vec4 fragColor;
void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    fragColor = vec4(texelFetch(Opaque, pixel, 0).r, texelFetch(Items, pixel, 0).r, texelFetch(Weather, pixel, 0).r, 1.0);
}
