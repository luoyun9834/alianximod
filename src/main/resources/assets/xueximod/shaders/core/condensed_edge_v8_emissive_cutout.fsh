#version 150

#moj_import <light.glsl>
#moj_import <fog.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler3;

uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;

in float vertexDistance;
in vec4 vertexColor;
in vec4 lightMapColor;
in vec4 overlayColor;
in vec2 texCoord0;
in vec3 surfaceNormal;

out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord0);
    if (color.a < 0.1) {
        discard;
    }
    float sceneWeight = texture(Sampler3, texCoord0).a;
    vec3 lit = minecraft_mix_light(Light0_Direction, Light1_Direction, normalize(surfaceNormal), color).rgb;
    lit = mix(overlayColor.rgb, lit, overlayColor.a) * lightMapColor.rgb;
    color.rgb = mix(color.rgb, lit, sceneWeight) * vertexColor.rgb * ColorModulator.rgb;
    color.a = vertexColor.a * ColorModulator.a;
    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
