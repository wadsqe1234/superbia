#version 330

// 26 层球面采样的程序化星空（立方体贴图采样）——物品星空覆层。
//
// 为什么用 cube 映射而不是经纬等距投影：
//   经纬投影在两级附近 du/dθ 发散，格子会被压成横条，星芒看起来像被拉长；
//   按方向选立方体的面再投影，六个面上的格子面积近似相等，不存在极点畸变。
//
// 目标 26.1.2：参数改从 std140 UBO `SuperbiaParams` 读取（由 SuperbiaShaderUniforms 每帧写入切片），
// 不再使用 #version 150 的裸 uniform。星场数学与原 1.21.1 版本逐行一致（仅按实机观感调过星芒尺寸/底色浓度）。

#moj_import <minecraft:dynamictransforms.glsl>

#define PI_ 3.14159265358979
const int   SHELLS  = 26;   // 层数越高，角度间密度越均匀
const int   GRID    = 12;
const int   DENSITY = 100;

uniform sampler2D Sampler0;

layout(std140) uniform SuperbiaParams {
    vec4 Params0;    // x=time y=yaw z=pitch w=opacity
    vec4 Params1;    // x=guiMode y=useMask z=glow w=reserved
    vec4 SpriteRect; // 物品 sprite 在 items 图集里的矩形（u0, v0, du, dv）
    vec4 MaskRect;   // 该物品遮罩在方块图集里的矩形
};

#define time      Params0.x
#define yaw       Params0.y
#define pitch     Params0.z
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

mat3 rotAxis(vec3 axis, float ang) {
    float s = sin(ang), c = cos(ang), t = 1.0 - c;
    axis = normalize(axis);
    return mat3(
        t*axis.x*axis.x + c,          t*axis.x*axis.y - axis.z*s, t*axis.x*axis.z + axis.y*s,
        t*axis.x*axis.y + axis.z*s,   t*axis.y*axis.y + c,        t*axis.y*axis.z - axis.x*s,
        t*axis.x*axis.z - axis.y*s,   t*axis.y*axis.z + axis.x*s, t*axis.z*axis.z + c);
}

// 四角星芒：亮核 + 两条交叉光臂 + 光晕
float starShape(vec2 p, float seed) {
    float r = length(p);
    if (r > 0.5) {
        return 0.0;
    }
    // 旧线核半径 0.13 格、臂宽 1/14 格：在 16px 物品图标上星核不到 0.3px，被采样稀释成不可见的噪点。
    // 放宽到核 0.20 格、臂宽 1/9 格、光晕 0.46 格，使 GUI 图标与手持/展示两种尺度下都看得到完整四角星。
    float core = smoothstep(0.20, 0.0, r);
    float armX = pow(max(0.0, 1.0 - abs(p.y) * 9.0), 2.0) * smoothstep(0.5, 0.0, abs(p.x));
    float armY = pow(max(0.0, 1.0 - abs(p.x) * 9.0), 2.0) * smoothstep(0.5, 0.0, abs(p.y));
    float halo = smoothstep(0.46, 0.0, r) * 0.35;
    float twinkle = 0.75 + 0.25 * sin(seed * 6.2831 + 3.0);
    return clamp((core + (armX + armY) * 0.55 + halo) * twinkle, 0.0, 1.0);
}

void main() {
    vec2 local = (texCoord0 - spriteRect.xy) / max(spriteRect.zw, vec2(1e-6));

    // 形状门：遮罩 = 该物品"泛白"的部分（每件物品一张 16x16 遮罩）
    vec2 maskUV = maskRect.xy + local * maskRect.zw;
    float gate  = texture(Sampler0, maskUV).a;
    float mask  = gate * opacity;
    if (mask <= 0.004) { discard; }

    vec3 dir = normalize(-viewPos);
    float sp = sin(radians(pitch)), cp = cos(radians(pitch));
    dir = vec3(dir.x, dir.y * cp - dir.z * sp, dir.y * sp + dir.z * cp);
    float sy = sin(radians(-yaw)), cy = cos(radians(-yaw));
    dir = vec3(dir.z * sy + dir.x * cy, dir.y, dir.z * cy - dir.x * sy);
    dir = normalize(dir);

    vec3 acc = vec3(0.0);

    for (int i = 0; i < SHELLS; i++) {
        uint hs = hash3(i, 17, 41);
        float a1 = float(hs & 0xffffu) / 65535.0;
        float a2 = float((hs >> 16) & 0xffffu) / 65535.0;

        vec3 axis = normalize(vec3(sin(a1 * 6.2831), cos(a2 * 6.2831), sin((a1 + a2) * 6.2831)));
        vec3 ray  = rotAxis(axis, a1 * 6.2831) * dir;

        // ---- 立方体贴图映射：按最大轴选面，投到该面 ----
        vec3 ad = abs(ray);
        vec2 cuv;
        int face;
        if (ad.x >= ad.y && ad.x >= ad.z) {
            cuv = ray.zy / max(ad.x, 1e-6);
            face = ray.x > 0.0 ? 0 : 1;
        } else if (ad.y >= ad.z) {
            cuv = ray.xz / max(ad.y, 1e-6);
            face = ray.y > 0.0 ? 2 : 3;
        } else {
            cuv = ray.xy / max(ad.z, 1e-6);
            face = ray.z > 0.0 ? 4 : 5;
        }
        float u0 = cuv.x * 0.5 + 0.5;
        float v0 = cuv.y * 0.5 + 0.5;

        float depth = float(SHELLS - i);
        float scale = depth * 0.45 + 2.5;
        // 面上 u、v 同倍率，格子保持正方形；时间只作用于 v 做缓慢漂移
        float u = u0 * scale * 0.42;
        float v = (v0 + time * 0.02) * scale * 0.42;
        // 星场必须铺满整个物品表面：按物品局部坐标(local 0..1)平移采样位置，固定 1.25×12 = 15 格横跨整个物品。
        //  · 只靠视线方向(cube 映射)时，手持/掉落/展示框里的物品在视角里只占很小一块 → 整个物品每层只落进 1~5 格，
        //    多数遮罩区域没有星（用户实机：物品上只有零星效果、没覆盖到该有的位置）。
        //  · 旧的 GUI 专用 6.0 倍率把 72 格塞进一个 16px 图标（每格 0.2~0.7 屏幕像素）→ 星形全部小于一个像素，
        //    只剩一层灰白噪点，看上去像"没有星空"。
        // 取 1.25：16px 图标在 2~3 倍 GUI 缩放下每格 2~4 px、手持/展示时每格 ~15~25 px，星芒在两种尺度下都可辨认；
        // 密度 7% × 26 层足以让星点铺满遮罩形状（与盔甲 cosmic_armor 的星场密度同档）。
        // 世界分支的 u0/v0 仍随视线方向变化，提供随相机/物品移动的视差；local 偏移不再乘 guiMode。
        u += (local.x - 0.5) * 1.25;
        v += (local.y - 0.5) * 1.25;

        ivec2 cell = ivec2(floor(vec2(u, v) * float(GRID)));
        uint h = hash3(cell.x * 7 + face, cell.y, i);
        if (int(h % uint(DENSITY)) >= 7) continue;

        vec2 f = fract(vec2(u, v) * float(GRID)) - 0.5;
        float ox = float((h >> 5) & 0xffu) / 255.0 - 0.5;
        float oy = float((h >> 13) & 0xffu) / 255.0 - 0.5;
        f += vec2(ox, oy) * 0.45;

        float seed = float(h % 1000u) / 1000.0;
        float star = starShape(f, seed);

        float alpha = star * (0.45 + 1.0 / depth) * 0.95;

        float warm = step(0.86, seed);
        vec3 tint = mix(vec3(0.62, 0.78, 1.0), vec3(1.0, 0.95, 0.85), warm);
        acc += tint * alpha;
    }

    vec3 shade = vertexColor.rgb * 0.2 + 0.8;
    acc *= shade * 1.5;

    // 深空底色（旧线 0.030/0.036/0.090）略提亮、不透明度 1.6→2.0：让遮罩区域整体被暗蓝星空"盖住"，
    // 而不是只在原贴图上叠一层几乎看不见的灰。星点峰值仍会推到 1。
    vec3 col = vec3(0.045, 0.055, 0.140) + acc;
    float alpha = clamp(max(max(col.r, col.g), col.b) * 2.0, 0.0, 1.0) * mask;
    fragColor = vec4(clamp(col, 0.0, 1.0), alpha) * ColorModulator;
}
