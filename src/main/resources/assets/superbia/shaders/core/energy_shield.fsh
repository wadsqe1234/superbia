#version 330

// 暗物质能量护盾：椭球薄膜 + 菲涅尔边缘辉光 + 实时六边形晶格 + 上行能量扫波 + 晶格闪烁/星点火花。
// 顶点色 alpha = 当前显形强度（0..1，由举盾/收盾渐变驱动）。
// 目标 26.1.2：time 改从 std140 UBO `SuperbiaParams` 读取。

#moj_import <minecraft:dynamictransforms.glsl>

layout(std140) uniform SuperbiaParams {
    vec4 Params0;    // x=time y=yaw z=pitch w=opacity
    vec4 Params1;
    vec4 SpriteRect;
    vec4 MaskRect;
};

#define time Params0.x

in vec4 vertexColor;
in vec2 uv0;
in vec3 viewPos;
in vec3 normalView;
out vec4 fragColor;

const vec2 HEXS = vec2(1.0, 1.7320508);

vec4 hexCell(vec2 p) {
    vec4 hC = floor(vec4(p, p - vec2(0.5, 1.0)) / HEXS.xyxy) + 0.5;
    vec4 h = vec4(p - hC.xy * HEXS, p - (hC.zw + 0.5) * HEXS);
    return dot(h.xy, h.xy) < dot(h.zw, h.zw) ? vec4(h.xy, hC.xy) : vec4(h.zw, hC.zw + 0.5);
}

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 345.45));
    p += dot(p, p + 34.345);
    return fract(p.x * p.y);
}

void main() {
    vec3 N = normalize(normalView);
    vec3 V = normalize(-viewPos);
    float ndv = abs(dot(N, V));
    float S = vertexColor.a;
    float fres = pow(1.0 - ndv, 2.4);       // 掠射边缘强度
    float core = pow(ndv, 2.0);             // 正对镜头中心

    // 六边形晶格：绕身约 26 格、竖向 15 带；边缘附近线更粗
    vec2 p = vec2(uv0.x * 26.0, uv0.y * 15.0);
    vec4 h = hexCell(p);
    float hd = max(abs(h.x), dot(abs(h.xy), vec2(0.5, 0.8660254)));
    float edge = 0.5 - hd;                  // 到最近晶格边的距离（边框处=0）
    float line = 1.0 - smoothstep(0.015, 0.070 + 0.045 * fres, edge);
    float cellRand = hash21(h.zw * 1.7 + 9.3);
    float flick = 0.74 + 0.26 * sin(time * (1.2 + cellRand * 2.4) + cellRand * 40.0);

    // 上行能量扫波（带方位扭曲）与缓慢旋转的第二波纹
    float wA = 0.5 + 0.5 * sin(uv0.y * 22.0 - time * 2.8 + sin(uv0.x * 18.8496 + time * 0.5) * 0.8);
    float wB = 0.5 + 0.5 * sin(uv0.y * 9.0 + uv0.x * 12.566 - time * 1.3);
    float ring = smoothstep(0.72, 1.0, wA);
    float ring2 = smoothstep(0.80, 1.0, wB) * 0.45;

    vec3 deep = vec3(0.15, 0.05, 0.38);
    vec3 violet = vec3(0.74, 0.44, 1.0);
    vec3 cyan = vec3(0.42, 0.86, 1.0);
    vec3 gold = vec3(1.0, 0.76, 0.38);

    vec3 col = deep * (0.5 + 0.5 * core);
    col += violet * (core * 0.15 + 0.055 * wB);

    vec3 lineCol = mix(violet, cyan, clamp(ring * 0.72 + fres * 0.32, 0.0, 1.0));
    lineCol = mix(lineCol, gold, clamp(ring * ring2 * 1.25 + ring * 0.20, 0.0, 0.75));
    float lineAmt = line * (0.35 + 0.65 * fres) * flick * (0.72 + 0.95 * ring + 0.5 * ring2);
    col += lineCol * lineAmt;

    // 扫波前沿的胞内微光
    col += mix(cyan, violet, 0.35) * ring * (1.0 - line) * 0.11 * flick;

    // 边缘：淡紫白热边 + 最外圈细亮线 + 偶发星点火花
    float rimHot = pow(fres, 1.35);
    col += vec3(0.86, 0.72, 1.0) * rimHot * (0.95 + 0.25 * sin(time * 3.0));
    float rimLine = smoothstep(0.78, 0.985, 1.0 - ndv);
    col += vec3(0.95, 0.88, 1.0) * rimLine * 0.55;
    float sparkle = pow(max(0.0, sin(time * 5.0 + cellRand * 63.0) * wA), 14.0) * fres;
    col += vec3(1.0, 0.95, 1.0) * sparkle * 1.1;

    // 透明度：中心近乎清澈、边缘与晶格线更实；整体再乘显形强度 S
    float alpha = 0.04 + 0.09 * core + 0.11 * fres + rimHot * 0.40 + rimLine * 0.26 + lineAmt * 0.72 + ring * (1.0 - line) * 0.045;
    fragColor = vec4(clamp(col, 0.0, 1.0), clamp(alpha * S, 0.0, 1.0));
}
