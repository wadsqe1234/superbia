#version 330

// 本源核心专属的“群星万象”覆层：与 cosmic_shell（球面采样星海）同一套实现原理——
// 物品模型烘出与底图完全重合的覆层网格，本着色器逐片元程序化生成图案，
// 用方块图集里的 16x16 遮罩（maskRect）控制出现范围，用 spriteRect 把 UV 归一化到
// 0..1 的珠面局部坐标。图案为：
//   * 不同颜色、不同大小的恒星：红巨星、金色星、蓝白星、青星、紫星、翠绿星；
//   * 两枚黑洞：一枚较大的琥珀金吸积盘黑洞、一枚较小的紫青吸积盘黑洞，
//     都有事件视界暗盘、旋转条纹吸积盘与贴边光子环；
//   * 若干闪烁的冰蓝/白色小星点。
//
// 动画（v2）：
//   * 所有时间项都是 ANIM 的整数倍（ANIM = 2π/6.4s），整个图案严格 6.4 秒循环；
//   * 恒星：亮度呼吸更强，并沿小圆轨道公转（每颗速度/相位不同）；
//   * 黑洞：吸积盘条纹更快旋转、亮度对比更强，中心轻微漂移；光子环呼吸；
//   * 视角：yaw/pitch 驱动两层差速旋转 + 视差平移（黑洞近层转得更快、移得更多，
//     恒星远层更慢），所以举在手里/展示框里转动视角时，珠内星体会跟着流动。
//     GUI（正交投影、guiMode=1）下不使用相机 yaw/pitch，只保留时间动画。

#moj_import <minecraft:dynamictransforms.glsl>

const float TAU = 6.28318530718;
// 2π / 6.4s：整套动画的基频（所有时间系数均为它的整数倍 → 6.4 秒无缝循环）
const float ANIM = 0.9817477;

uniform sampler2D Sampler0;

layout(std140) uniform SuperbiaParams {
    vec4 Params0;    // x=time y=yaw z=pitch w=opacity
    vec4 Params1;    // x=guiMode y=useMask z=glow w=reserved
    vec4 SpriteRect; // 物品 sprite 在 items 图集里的矩形（u0, v0, du, dv）
    vec4 MaskRect;   // 本源核心遮罩（珠面内圈）在方块图集里的矩形
};

#define time      Params0.x
#define yaw       Params0.y
#define pitch     Params0.z
#define opacity   Params0.w
#define guiMode   Params1.x
#define spriteRect SpriteRect
#define maskRect  MaskRect

in vec4 vertexColor;
in vec2 texCoord0;
in vec3 viewPos;

out vec4 fragColor;

vec2 rotate2(vec2 p, float a) {
    float s = sin(a), c = cos(a);
    return vec2(c * p.x - s * p.y, s * p.x + c * p.y);
}

// 预乘 alpha 的 over 合成：prem 为预乘颜色，alpha 为当前累计不透明度
void over(inout vec3 prem, inout float alpha, vec3 col, float cov) {
    cov = clamp(cov, 0.0, 1.0);
    prem = col * cov + prem * (1.0 - cov);
    alpha = cov + alpha * (1.0 - cov);
}

// 一颗彩色恒星：柔和光晕 + 炽热亮核 + 四向星芒
// speedK: 时间系数（ANIM 的整数倍），phase: 相位
void drawStar(inout vec3 prem, inout float alpha, vec2 p, vec2 c, float size,
              vec3 cool, vec3 hot, float haloGain, float rayGain,
              float phase, float speedK) {
    float w = time * speedK * ANIM;
    float tw = 0.55 + 0.45 * sin(w + phase);
    // 沿小圆轨道公转（半径约 0.010 局部坐标 ≈ 0.16 texel）
    vec2 cA = c + vec2(cos(w + phase), sin(w + phase)) * 0.010;
    vec2 d = p - cA;
    float r = length(d);
    float hr = r / (size * 1.85);
    float halo = exp(-hr * hr) * haloGain * tw;
    float core = (1.0 - smoothstep(size * 0.22, size, r)) * (0.78 + 0.22 * tw);
    vec2 ad = abs(d);
    float rayX = exp(-ad.y / (size * 0.16)) * (1.0 - smoothstep(0.0, size * 2.6, ad.x));
    float rayY = exp(-ad.x / (size * 0.16)) * (1.0 - smoothstep(0.0, size * 2.6, ad.y));
    float rays = (rayX + rayY) * rayGain * tw;
    float cov = halo + core * 0.9 + rays * 0.72;
    vec3 col = mix(cool, hot, clamp(core + rays * 0.45, 0.0, 1.0));
    over(prem, alpha, col, cov);
}

// 一枚黑洞：倾斜椭圆吸积盘（旋转条纹）+ 事件视界暗盘 + 贴边光子环
// spinK: 条纹旋转速度系数（ANIM 的整数倍，可为负=反向旋转）
void drawBlackHole(inout vec3 prem, inout float alpha, vec2 p, vec2 c, float tilt,
                   float rx, float ry, float rh, vec3 hotCol, vec3 midCol, vec3 outerCol,
                   float spinK, float phase) {
    vec2 d = p - c;
    vec2 q = rotate2(d, tilt);

    // 吸积盘：椭圆环 + 随时间旋转的明暗条纹（对比更强，旋转明显）
    vec2 e = vec2(q.x / rx, q.y / ry);
    float rd = length(e);
    float ang = atan(e.y, e.x + 1e-6);
    float swirl = 0.50 + 0.50 * sin(ang * 3.0 + rd * 4.5 - time * spinK * ANIM + phase);
    float dr1 = (rd - 1.0) / 0.30;
    float dr2 = (rd - 0.82) / 0.22;
    float ring = exp(-dr1 * dr1);
    float inner = exp(-dr2 * dr2);
    float disk = clamp(ring * 0.85 + inner * 0.55, 0.0, 1.0) * swirl;
    vec3 dcol = mix(hotCol, midCol, smoothstep(0.62, 1.02, rd));
    dcol = mix(dcol, outerCol, smoothstep(1.00, 1.42, rd));
    over(prem, alpha, dcol * (0.70 + 0.45 * swirl), disk * 0.92);

    // 事件视界：近黑色的圆盘，盖住后面的星体与盘面
    float rr = length(d);
    float horizon = 1.0 - smoothstep(rh * 0.86, rh * 1.06, rr);
    over(prem, alpha, vec3(0.012, 0.010, 0.030), horizon * 0.95);

    // 光子环：紧贴视界外缘的一圈细亮环（呼吸脉冲）
    float pr = (rr - rh * 1.13) / (rh * 0.14);
    float photon = exp(-pr * pr);
    vec3 prcol = mix(hotCol, vec3(1.0), 0.45);
    over(prem, alpha, prcol, photon * 0.85 * (0.66 + 0.34 * sin(time * 2.0 * ANIM + phase)));
}

void main() {
    vec2 local = (texCoord0 - spriteRect.xy) / max(spriteRect.zw, vec2(1e-6));
    vec2 maskUV = maskRect.xy + local * maskRect.zw;
    float gate = texture(Sampler0, maskUV).a;
    float mask = gate * opacity;
    if (mask <= 0.004) discard;

    // ---- 视角联动：世界/手持/展示框里随 yaw/pitch 差速旋转 + 视差平移；GUI 下不随相机转 ----
    float viewFactor = 1.0 - step(0.5, guiMode);
    float yawR = radians(yaw) * viewFactor;
    float pitchR = radians(pitch) * viewFactor;
    vec2 sway = vec2(sin(yawR), sin(pitchR));
    float spinFar = yawR * 0.75 + pitchR * 0.22;
    float spinNear = yawR * 1.25 + pitchR * 0.40;
    vec2 pFar = rotate2(local - 0.5, spinFar) + 0.5 + sway * 0.025;
    vec2 pNear = rotate2(local - 0.5, spinNear) + 0.5 + sway * 0.060;

    // 整体呼吸漂移（周期 6.4s），近层黑洞漂移略大
    vec2 drift = vec2(cos(time * ANIM), sin(time * 2.0 * ANIM)) * 0.011;

    vec3 prem = vec3(0.0);
    float alpha = 0.0;

    // ---- 彩色恒星（远层，不同色温/大小/闪烁频率）----
    // 红巨星：左上
    drawStar(prem, alpha, pFar, vec2(0.300, 0.300) + drift, 0.050,
             vec3(1.00, 0.30, 0.18), vec3(1.00, 0.70, 0.46), 0.72, 0.20, 0.3, 2.0);
    // 翠绿星：下方
    drawStar(prem, alpha, pFar, vec2(0.425, 0.800) - drift, 0.030,
             vec3(0.28, 0.95, 0.55), vec3(0.86, 1.00, 0.90), 0.46, 0.55, 1.7, 4.0);
    // 蓝白星：左侧
    drawStar(prem, alpha, pFar, vec2(0.235, 0.480) + drift * 0.6, 0.036,
             vec3(0.42, 0.68, 1.00), vec3(0.94, 0.98, 1.00), 0.52, 0.80, 2.9, 3.0);
    // 青星：右下
    drawStar(prem, alpha, pFar, vec2(0.760, 0.600) - drift * 0.5, 0.033,
             vec3(0.18, 0.95, 0.92), vec3(0.86, 1.00, 0.98), 0.46, 0.70, 4.1, 5.0);
    // 紫星：顶部中间
    drawStar(prem, alpha, pFar, vec2(0.495, 0.205) + drift * 0.8, 0.035,
             vec3(0.80, 0.36, 1.00), vec3(1.00, 0.86, 1.00), 0.50, 0.65, 5.2, 3.0);
    // 金色星：右下角
    drawStar(prem, alpha, pFar, vec2(0.700, 0.740) - drift * 0.7, 0.040,
             vec3(1.00, 0.78, 0.26), vec3(1.00, 0.96, 0.78), 0.58, 0.50, 0.9, 2.0);

    // ---- 两枚黑洞（近层，随视角转得更快、漂移更多）----
    // 较小的紫青吸积盘黑洞：左下
    drawBlackHole(prem, alpha, pNear, vec2(0.320, 0.650) + drift * 1.3, 0.58,
                  0.150, 0.052, 0.056,
                  vec3(0.82, 1.00, 1.00), vec3(0.40, 0.78, 1.00), vec3(0.72, 0.30, 1.00),
                  -3.0, 1.3);
    // 较大的琥珀金吸积盘黑洞：右上
    drawBlackHole(prem, alpha, pNear, vec2(0.590, 0.420) - drift * 1.6, -0.36,
                  0.200, 0.070, 0.080,
                  vec3(1.00, 0.95, 0.78), vec3(1.00, 0.66, 0.24), vec3(0.95, 0.24, 0.08),
                  2.0, 0.4);

    // ---- 冰蓝 / 白色小星点（闪烁更快、频率各不相同）----
    drawStar(prem, alpha, pFar, vec2(0.435, 0.575), 0.014,
             vec3(0.80, 0.92, 1.00), vec3(1.00, 1.00, 1.00), 0.38, 0.55, 0.5, 5.0);
    drawStar(prem, alpha, pFar, vec2(0.565, 0.665), 0.013,
             vec3(0.72, 0.88, 1.00), vec3(1.00, 1.00, 1.00), 0.36, 0.50, 2.1, 4.0);
    drawStar(prem, alpha, pFar, vec2(0.805, 0.420), 0.012,
             vec3(0.82, 0.94, 1.00), vec3(1.00, 1.00, 1.00), 0.34, 0.45, 3.7, 6.0);
    drawStar(prem, alpha, pFar, vec2(0.380, 0.385), 0.013,
             vec3(0.78, 0.90, 1.00), vec3(1.00, 1.00, 1.00), 0.34, 0.50, 4.6, 5.0);
    drawStar(prem, alpha, pFar, vec2(0.690, 0.300), 0.012,
             vec3(0.88, 0.95, 1.00), vec3(1.00, 1.00, 1.00), 0.32, 0.45, 5.5, 4.0);

    vec3 shade = vertexColor.rgb * 0.2 + 0.8;
    prem *= shade;

    float outAlpha = clamp(alpha, 0.0, 1.0) * mask;
    vec3 outCol = prem / max(alpha, 1e-4);
    fragColor = vec4(clamp(outCol, 0.0, 1.0), outAlpha);
}
