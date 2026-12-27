#version 330

// 湮灭弹特效（方案B · 性能优化版）：贴图公告板 + 单次 2 层值噪声 fbm；第二层细节直接来自图集自身明暗/alpha。
// 目标 26.1.2：time / glow 改从 std140 UBO `SuperbiaParams` 读取。

#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

layout(std140) uniform SuperbiaParams {
    vec4 Params0;    // x=time y=yaw z=pitch w=opacity
    vec4 Params1;    // x=guiMode y=useMask z=glow w=reserved
    vec4 SpriteRect;
    vec4 MaskRect;
};

#define time Params0.x
#define glow Params1.z

in vec4 vertexColor;
in vec2 texCoord0;
out vec4 fragColor;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 345.45));
    p += dot(p, p + 34.345);
    return fract(p.x * p.y);
}

float vnoise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash(i), b = hash(i + vec2(1.0, 0.0)), c = hash(i + vec2(0.0, 1.0)), d = hash(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm3(vec2 p) {
    // 性能版：只保留两层值噪声（辉光层专用，烟雾层已交回原版带纹理 shader）
    return 0.64 * vnoise(p) + 0.36 * vnoise(p * 2.07 + vec2(17.3, 9.1));
}

void main() {
    vec4 tex = texture(Sampler0, texCoord0);
    if (tex.a < 0.002) discard;
    vec2 tile = floor(texCoord0 * 4.0);
    vec2 luv = fract(texCoord0 * 4.0);
    float seed = hash(tile + vec2(3.7, 1.9));
    // 唯一一次 fbm：位置随 puff 图块种子错开，时间缓慢滚动
    float n = fbm3(luv * 4.0 + vec2(seed * 7.0 + time * 0.24, seed * 3.0 - time * 0.17));
    float d = tex.r * 0.62 + tex.a * 0.38;   // 图集自身的云絮/丝状细节（无额外噪声开销）
    float a;
    vec3 rgb;
    if (glow < 0.5) {
        float e = smoothstep(0.10, 0.62, tex.a * (0.70 + 0.66 * n));
        a = tex.a * e * mix(0.66, 1.0, d) * vertexColor.a;
        float vein = smoothstep(0.55, 0.9, n * 0.74 + d * 0.30);
        rgb = vertexColor.rgb * (0.48 + 0.52 * tex.r) + vertexColor.rgb * vein * 0.34;
    } else {
        float fil = smoothstep(0.46, 0.88, n * 0.62 + d * 0.46);
        float b = tex.a * (0.55 + 0.55 * n + 0.36 * fil);
        a = clamp(b * vertexColor.a, 0.0, 1.0);
        float hot = smoothstep(0.62, 1.0, b * tex.r);
        rgb = vertexColor.rgb * (0.92 + 0.42 * b) + vec3(0.32, 0.24, 0.42) * hot * 0.30;
    }
    fragColor = vec4(clamp(rgb, 0.0, 1.0), clamp(a, 0.0, 1.0));
}
