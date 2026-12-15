#version 150
uniform sampler2D LayerColor;
out vec4 fragColor;
void main() {
    fragColor = texelFetch(LayerColor, ivec2(gl_FragCoord.xy), 0);
}
