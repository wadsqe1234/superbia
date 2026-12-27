#version 330

// 物品星空覆层（cosmic_shell）——纯物品局部空间的旋转星场（第 64 轮，用户实机反馈后重写）。
//
// 旧实现把「视线方向球面采样」（u0/v0）与「物品局部坐标偏移」(local*1.25) 混在一起：
//  · GUI 内视线恒定 → 只剩局部偏移，星点是各向同性的；
//  · 手持/掉落/展示框里物品相对相机有张角，逐片元视线方向变化经 scale*0.42*GRID（最高约 72 格/单位）
//    放大后，各壳层的星场沿不同方向被剪切/拉伸 → 星芒被拉成沿物品的斜向长条（实机反馈“星星都被拉长了”）。
// 现在彻底去掉逐片元视线项：每层星场都在物品 UV 平面内用局部坐标采样，
//    格点在各层自己的坐标系里作刚性旋转（R(θ_i(t))·p）和微小圆周平移，不改变格子形状 →
//    星芒永远是正方形格子里的各向同性四角星，物品被斜着拿/展示时只会随贴图一起透视，不再出现条纹。
//
// 连续性（实机反馈“物品栏内星星特效循环极其不流畅、播完一遍从头开始”）：
//  1. 每颗星严格位于自己的格子内（星心抖动 ≤0.10 格、臂长 ≤0.40 格，格边界上星形恒为 0）；
//     时间只驱动「整层刚性旋转 + 整层刚性平移 + 单颗星亮度呼吸」，不驱动格子索引重哈希、不驱动缩放 →
//     星点沿圆弧连续流动，没有任何跳变，也不需要“循环重播”。
//  2. 遮罩区域输出不透明度 = mask（完全不透明）：旧贴图是 12 帧、每帧 3 tick（约 6.7fps、1.8 秒一轮）的
//     循环动画，此前透过 28% 左右不透明的星光底色显出明暗脉冲，被看成“星空播完一遍又从头开始”；
//     现在遮罩区域只显示程序化星空，底图动画只在未被遮罩的剑柄/柄部保留。

#moj_import <minecraft:dynamictransforms.glsl>

const int   SHELLS  = 26;   // 壳层数（每层一套独立星场，叠出纵深）
const float CELLS   = 15.0;  // 横跨物品 16×16 平面（local 0..1）的星格数：每格约 1.07 贴图像素
const float DENSITY = 100.0;

uniform sampler2D Sampler0;

layout(std140) uniform SuperbiaParams {
    vec4 Params0;    // x=time y=yaw z=pitch w=opacity
    vec4 Params1;    // x=guiMode y=useMask z=glow w=reserved
    vec4 SpriteRect; // 物品 sprite 在 items 图集里的矩形（u0, v0, du, dv）
    vec4 MaskRect;   // 该物品遮罩在方块图集里的矩形
};

#define time      Params0.x
#define opacity   Params0.w
#define spriteRect SpriteRect
#define maskRect  MaskRect

in vec4 vertexColor;
in vec2 texCoord0;
in vec3 viewPos;

out vec4 fragColor;

uint mix32(uint x) {
    x ^= x >> 16; x *= 0x7feb352du;
    x ^= x >> 15; x *= 0x846ca68bu;
    x ^= x >> 16;
    return x;
}

uint hash3(int a, int b, int c) {
    return mix32(uint(a) * 0x9e3779b1u ^ uint(b) * 0x85ebca6bu ^ uint(c) * 0xc2b2ae35u);
}

// 四角星芒：亮核 + 两条交叉光臂 + 光晕。星体完全位于以格子中心为原点、半径 0.5 格的圆内，
// 格边界（|p| = 0.5）上函数值为 0 → 相邻格子的随机星场在边界处连续衔接（刚性旋转时不会突兀跳变）。
float starShape(vec2 p) {
    float r = length(p);
    if (r >= 0.5) {
        return 0.0;
    }
    float core = smoothstep(0.20, 0.0, r);
    float armX = pow(max(0.0, 1.0 - abs(p.y) * 11.0), 2.0) * smoothstep(0.40, 0.0, abs(p.x));
    float armY = pow(max(0.0, 1.0 - abs(p.x) * 11.0), 2.0) * smoothstep(0.40, 0.0, abs(p.y));
    float halo = smoothstep(0.34, 0.0, r) * 0.35;
    return clamp(core + (armX + armY) * 0.55 + halo, 0.0, 1.0);
}

void main() {
    vec2 local = (texCoord0 - spriteRect.xy) / max(spriteRect.zw, vec2(1e-6));

    // 形状门：遮罩 = 该物品"泛白"的部分（每件物品一张 16x16 遮罩）
    vec2 maskUV = maskRect.xy + local * maskRect.zw;
    float gate  = texture(Sampler0, maskUV).a;
    float mask  = gate * opacity;
    if (mask <= 0.004) { discard; }

    vec2 p = local - 0.5;
    vec3 acc = vec3(0.0);

    for (int i = 0; i < SHELLS; i++) {
        uint hs = hash3(i, 17, 41);
        float a1 = float(hs & 0xffffu) / 65535.0;
        float a2 = float((hs >> 16) & 0xffffu) / 65535.0;
        float depth = float(SHELLS - i);
        float near = 1.0 - depth / float(SHELLS);   // 0 = 最远层 → 1 = 最近层

        // 每层绕物品中心刚性旋转：相邻层方向交替，越靠近观察者的层转得略快。
        // 角速度约 0.03~0.34 rad/s（最慢一层约 3 分钟转一圈，最快约 18 秒一圈）。
        float dirSign = ((i & 1) == 0) ? 1.0 : -1.0;
        float spin = dirSign * (0.05 + 0.20 * near) * (0.55 + 0.90 * a2);
        float ang = a1 * 6.2831 + time * spin;
        float cs = cos(ang), sn = sin(ang);
        vec2 q = vec2(cs * p.x - sn * p.y, sn * p.x + cs * p.y);

        // 整层星点图案的格点：各层独立相位 + 小半径圆周漂移（只是刚性平移，不重哈希）。
        vec2 phase = vec2(a1, a2) * 37.0 + float(i) * vec2(5.3, 9.1);
        float orbitSpeed = 0.10 + 0.25 * a1;
        float orbitPhase = a2 * 6.2831;
        vec2 orbit = vec2(cos(time * orbitSpeed + orbitPhase), sin(time * orbitSpeed + orbitPhase)) * 0.22;
        vec2 g = q * CELLS + phase + orbit;

        ivec2 cell = ivec2(floor(g));
        uint h = hash3(cell.x, cell.y, i);
        if (int(h % uint(DENSITY)) >= 7) continue;

        vec2 f = fract(g) - 0.5;
        float ox = float((h >> 5) & 0xffu) / 255.0 - 0.5;
        float oy = float((h >> 13) & 0xffu) / 255.0 - 0.5;
        f += vec2(ox, oy) * 0.20;   // 星心偏移 ≤0.10 格 → 最远 0.10+0.40=0.50 格，严格留在本格内

        float seed = float(h % 1000u) / 1000.0;
        // 每颗星的大小/亮度各不相同（都由哈希导出）：大部分是细碎小星，少数是更大的亮星，层次更接近真实星野。
        // size ≤ 1 → 星体最远 0.10 + 0.40*1 = 0.50 格，仍然严格留在本格内（旋转时不跨越边界）。
        float size = 0.55 + 0.45 * fract(seed * 7.31);
        float bright = 0.45 + 0.55 * fract(seed * 13.7);
        float star = starShape(f / size) * bright;
        // 单颗星的亮度呼吸：相位取自哈希、速度各不相同 → 各自平滑闪烁，不是整幅图同步循环。
        float speed = 0.8 + 2.2 * (float((h >> 21) & 0x3fu) / 63.0);
        float twinkle = 0.70 + 0.30 * sin(time * speed + seed * 6.2831);
        float alpha = star * twinkle * (0.45 + 1.0 / depth) * 0.95;

        float warm = step(0.86, seed);
        vec3 tint = mix(vec3(0.62, 0.78, 1.0), vec3(1.0, 0.95, 0.85), warm);
        acc += tint * alpha;
    }

    vec3 shade = vertexColor.rgb * 0.2 + 0.8;
    acc *= shade * 1.5;

    // 深空底色 + 星点；遮罩区域完全不透明（alpha = mask），盖住底图的旧 12 帧循环动画。
    vec3 col = vec3(0.045, 0.055, 0.140) + acc;
    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0) * mask * ColorModulator;
}
