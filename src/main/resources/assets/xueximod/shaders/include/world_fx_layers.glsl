// Source-over insertion into an already composed world. For a foreground stack N
// the RGB of the source must be N.rgb + (1 - N.a) * fx.rgb. The usual FX
// alpha blend then leaves foreground coverage intact at every fragment depth.
uniform sampler2D SceneDepths;
uniform sampler2D WaterColor;
uniform sampler2D WaterDepth;
uniform sampler2D ParticlesColor;
uniform sampler2D ParticlesDepth;
uniform sampler2D CloudsColor;
uniform sampler2D CloudsDepth;
uniform sampler2D ItemsColor;
uniform sampler2D WeatherColor;
uniform ivec4 Layers;

void addForeground(inout int count, inout vec4 colors[5], inout float depths[5],
                   vec4 color, float depth) {
    if (color.a <= 0.0 || depth >= gl_FragCoord.z) return;
    int i = count++;
    while (i > 0 && depth > depths[i - 1]) {
        colors[i] = colors[i - 1];
        depths[i] = depths[i - 1];
        --i;
    }
    depths[i] = depth;
    colors[i] = color;
}

vec4 worldFx(vec4 fx) {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    vec3 scene = texelFetch(SceneDepths, pixel, 0).rgb;
    if (fx.a <= 0.0 || gl_FragCoord.z > scene.r) discard;
    vec4 colors[5];
    float depths[5];
    int count = 0;
    if (Layers.x != 0) addForeground(count, colors, depths, texelFetch(WaterColor, pixel, 0), texelFetch(WaterDepth, pixel, 0).r);
    if (Layers.w != 0) addForeground(count, colors, depths, texelFetch(ItemsColor, pixel, 0), scene.g);
    if (Layers.y != 0) addForeground(count, colors, depths, texelFetch(ParticlesColor, pixel, 0), texelFetch(ParticlesDepth, pixel, 0).r);
    if (Layers.w != 0) addForeground(count, colors, depths, texelFetch(WeatherColor, pixel, 0), scene.b);
    if (Layers.z != 0) addForeground(count, colors, depths, texelFetch(CloudsColor, pixel, 0), texelFetch(CloudsDepth, pixel, 0).r);
    for (int i = 0; i < count; ++i) fx.rgb = colors[i].rgb + (1.0 - colors[i].a) * fx.rgb;
    return fx;
}
