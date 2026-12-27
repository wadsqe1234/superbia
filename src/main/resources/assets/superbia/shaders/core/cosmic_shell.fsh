#version 330

// 物品星空覆层（cosmic_shell）——与 cosmic_armor（盔甲 / 皮肤罩 / 背翼 / 第一人称手臂）**同一套星场数学与常量**。
//
// 第 64 轮（用户实机反馈“盔甲和第一人称视角的那种一点问题没有，物品为什么调得这么差，不能统一吗”）：
// 物品这层不再维护自己的一套星场/星形/时间参数，直接照搬 cosmic_armor.fsh 的实现：
//   · 同样的 26 层壳层、GRID=12、DENSITY=100、hash3/rotAxis；
//   · 同样的四角星形 starShape（核 0.13 格、臂宽 1/14 格、臂长 0.5 格、光晕 0.42 格 ×0.30、固定 twinkle）；
//   · 世界/手持上下文：逐片元视线方向 → cube 面映射（u0/v0），并按相机 yaw/pitch 反向旋转，
//     星场在屏幕上各向同性、跟随相机世界固定；ds = depth*0.45+2.5，出星率 18/100（与盔甲遮罩层一致）；
//   · GUI（正交投影）上下文：只用物品贴图坐标 local 0..1，4 层（ds = 2.95+i*3.8）、空间频率 GUI_K=5、
//     时间尺度 GUI_TIME=3、半径 GUI_ORBIT=0.055 的圆周漂移、速度 GUI_SPEED=0.20、出星率 16/100——与盔甲 GUI 分支逐项相同；
//   · 亮度：boost=1.6（盔甲遮罩层同款），acc *= shade*1.5*boost，底色 vec3(0.030,0.036,0.090)*boost + acc。
//
// 相对 cosmic_armor.fsh 只允许保留三处差异（物品专属）：
//   1. 取样坐标：物品 quad 的 texCoord0 是 items 图集 UV → 先还原成 sprite 内的 local 0..1，
//      遮罩门 = texture(Sampler0, maskRect.xy + local*maskRect.zw).a（方块图集里的 16×16 物品遮罩）；
//   2. GUI 分支的坐标源是 local（物品 16×16 平面），盔甲是模型 UV（texCoord0）；世界分支完全相同；
//   3. 输出不透明（alpha=mask）：物品底图是 12 帧/每帧 3 tick 的旧动画贴图，若像盔甲那样半透明叠层，
//      底图动画会透出来形成“星空播完一遍又从头开始”的顿挫；不透明后遮罩区只显示程序化星空。
// 修改星场参数时请同步修改 cosmic_armor.fsh，两者必须保持一致。

#moj_import <minecraft:dynamictransforms.glsl>

#define PI_ 3.14159265358979
const int   SHELLS  = 26;   // 层数越高，角度间密度越均匀
const int   GRID    = 12;
const int   DENSITY = 100;

// 物品栏（正交投影）专用换算常数（与 cosmic_armor.fsh 完全一致）
const float GUI_K     = 5.0;    // 空间频率（世界 = 1）
const float GUI_TIME  = 3.0;    // 时间尺度（世界 = 1）
const float GUI_ORBIT = 0.055;
const float GUI_SPEED = 0.20;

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
#define guiMode   Params1.x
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

// 四角星芒：亮核 + 两条交叉光臂 + 光晕（与 cosmic_armor.fsh 逐行一致）
float starShape(vec2 p, float seed) {
    float r = length(p);
    if (r > 0.5) {
        return 0.0;
    }
    float core = smoothstep(0.13, 0.0, r);
    float armX = pow(max(0.0, 1.0 - abs(p.y) * 14.0), 2.0) * smoothstep(0.5, 0.0, abs(p.x));
    float armY = pow(max(0.0, 1.0 - abs(p.x) * 14.0), 2.0) * smoothstep(0.5, 0.0, abs(p.y));
    float halo = smoothstep(0.42, 0.0, r) * 0.30;
    float twinkle = 0.75 + 0.25 * sin(seed * 6.2831 + 3.0);
    return clamp((core + (armX + armY) * 0.55 + halo) * twinkle, 0.0, 1.0);
}

void main() {
    // 1) 物品 sprite 内归一化坐标 0..1 + 遮罩门（物品 16×16 遮罩在方块图集）
    vec2 local = (texCoord0 - spriteRect.xy) / max(spriteRect.zw, vec2(1e-6));
    vec2 maskUV = maskRect.xy + local * maskRect.zw;
    float gate = texture(Sampler0, maskUV).a;
    float mask = gate * opacity;
    if (mask <= 0.004) { discard; }

    // 2) 视线方向（与 cosmic_armor.fsh 相同：GUI 跳过相机 yaw/pitch 旋转，世界反向旋转保持星场世界固定）
    vec3 dir;
    if (guiMode > 0.5) {
        dir = normalize(-viewPos);
    } else {
        dir = normalize(-viewPos);
        float sp = sin(radians(pitch)), cp = cos(radians(pitch));
        dir = vec3(dir.x, dir.y * cp - dir.z * sp, dir.y * sp + dir.z * cp);
        float sy = sin(radians(-yaw)), cy = cos(radians(-yaw));
        dir = vec3(dir.z * sy + dir.x * cy, dir.y, dir.z * cy - dir.x * sy);
        dir = normalize(dir);
    }

    vec3 acc = vec3(0.0);

    for (int i = 0; i < SHELLS; i++) {
        // GUI：只跑 4 层（世界跑满 26 层），与盔甲 GUI 分支一致
        if (guiMode > 0.5 && i > 3) {
            break;
        }
        uint hs = hash3(i, 17, 41);
        float a1 = float(hs & 0xffffu) / 65535.0;
        float a2 = float((hs >> 16) & 0xffffu) / 65535.0;

        vec3 axis = normalize(vec3(sin(a1 * 6.2831), cos(a2 * 6.2831), sin((a1 + a2) * 6.2831)));
        vec3 ray  = rotAxis(axis, a1 * 6.2831) * dir;

        // ---- 坐标来源 ----
        vec2 cuv;
        int face;
        vec3 ad = abs(ray);
        if (guiMode > 0.5) {
            cuv = vec2(0.0);
            face = 3;
        } else if (ad.x >= ad.y && ad.x >= ad.z) {
            cuv = ray.zy / max(ad.x, 1e-6);
            face = ray.x > 0.0 ? 0 : 1;
        } else if (ad.y >= ad.z) {
            cuv = ray.xz / max(ad.y, 1e-6);
            face = ray.y > 0.0 ? 2 : 3;
        } else {
            cuv = ray.xy / max(ad.z, 1e-6);
            face = ray.z > 0.0 ? 4 : 5;
        }
        // 差异 2：GUI 用物品平面 local 坐标；世界/手持与盔甲一样用视线方向的 cube 面坐标
        float u0 = (guiMode > 0.5) ? local.x : cuv.x * 0.5 + 0.5;
        float v0 = (guiMode > 0.5) ? local.y : cuv.y * 0.5 + 0.5;

        float depth = float(SHELLS - i);
        float ds = (guiMode > 0.5) ? (2.95 + float(i) * 3.8) : (depth * 0.45 + 2.5);
        float freq = (guiMode > 0.5) ? GUI_K : 1.0;
        float dt   = (guiMode > 0.5) ? GUI_TIME : 1.0;
        float orbR = (guiMode > 0.5) ? GUI_ORBIT : 0.0;
        float gs   = (guiMode > 0.5) ? GUI_SPEED : 1.0;
        float orbS = (0.55 + 0.35 * a1) * gs;
        float orbP = a2 * 6.2831;
        vec2  orb  = vec2(cos(time * orbS + orbP), sin(time * orbS + orbP)) * orbR;
        float u = (u0 + orb.x) * ds * 0.42 * freq;
        float v = (v0 + time * 0.02 * dt * gs + orb.y) * ds * 0.42 * freq;

        ivec2 cell = ivec2(floor(vec2(u, v) * float(GRID)));
        uint h = hash3(cell.x * 7 + face, cell.y, i);
        // 出星率与盔甲遮罩层/盔甲 GUI 分支一致
        int starCut = guiMode > 0.5 ? 16 : 18;
        if (int(h % uint(DENSITY)) >= starCut) continue;

        float seed = float(h % 1000u) / 1000.0;
        vec2 f = fract(vec2(u, v) * float(GRID)) - 0.5;
        float ox = float((h >> 5) & 0xffu) / 255.0 - 0.5;
        float oy = float((h >> 13) & 0xffu) / 255.0 - 0.5;
        f += vec2(ox, oy) * 0.45;
        float star = starShape(f, seed);

        float alpha = star * (0.40 + 1.0 / depth) * 0.85;

        float warm = step(0.86, seed);
        vec3 tint = mix(vec3(0.62, 0.78, 1.0), vec3(1.0, 0.95, 0.85), warm);
        acc += tint * alpha;
    }

    vec3 shade = vertexColor.rgb * 0.2 + 0.8;
    // 与 cosmic_armor.fsh 遮罩层相同的 boost=1.6
    float boost = 1.6;
    acc *= shade * 1.5 * boost;

    vec3 col = vec3(0.030, 0.036, 0.090) * boost + acc;
    // 差异 3：遮罩区域完全不透明（alpha = mask），只显示程序化星空，盖住底图 12 帧循环动画。
    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0) * mask;
}
