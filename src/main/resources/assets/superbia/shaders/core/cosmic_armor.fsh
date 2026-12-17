#version 150

// 16 层球面采样的程序化星空（立方体贴图采样）。
//
// 为什么用 cube 映射而不是经纬等距投影：
//   经纬投影在两级附近 du/dθ 发散，格子会被压成横条，星芒看起来像被拉长；
//   按方向选立方体的面再投影，六个面上的格子面积近似相等，不存在极点畸变。

#define PI_ 3.14159265358979
const int   SHELLS  = 26;   // 层数越高，角度间密度越均匀
const int   GRID    = 12;
const int   DENSITY = 100;

// 物品栏（正交投影）专用的两个换算常数：运动模型与世界相同，只把"空间频率"与"时间尺度"
// 换算到物品栏的显示尺寸。标定：1 texel ≈ 4 px 时，格宽 3.4/1.5/1.0/0.7 px、漂移约 15 px/s。
const float GUI_K    = 5.0;    // 空间频率（世界 = 1）
const float GUI_TIME = 3.0;    // 时间尺度（世界 = 1），使 px/s 与第三人称观感接近
// 每层的圆周轨迹半径（UV 单位；0.055 UV = 3.5 texel ≈ 14 px）。这是给静态预览
// "合成"的视角运动，用来复现世界里由相机移动造成的多向视差。
const float GUI_ORBIT = 0.055;
// 物品栏运动的**总速度倍率**：同时缩放圆周角速度与线性漂移。
//   1.0  = 之前的观感（约 8~12 px/s）
//   0.20 = 当前值（约 3.5~4 px/s，对齐物品图标的观感档位）
//   参考：物品图标在 GUI 里的星场是"亚像素级"（72 格铺满 16x16 图标，每格 0.2~0.7 px），
//        漂移只有 0.2~0.9 px/s —— 即 GUI_SPEED ≈ 0.05 才与图标严格同速（那基本等于不动）。
const float GUI_SPEED = 0.20;

uniform sampler2D Sampler0;

uniform float time;
uniform float yaw;
uniform float pitch;
uniform float opacity;
uniform float guiMode;   // 1 = 物品栏（正交投影），0 = 世界/手持
uniform vec4  spriteRect;
uniform vec4  maskRect;   // 本层遮罩在图集里的矩形
uniform float useMask;   // 1 = 采样遮罩，0 = 整片覆盖（第一人称手臂用）

in vec4 vertexColor;
in vec2 texCoord0;
in vec3 viewPos;
in vec3 modelPos;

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

// 背翼像素溶解：每个 64x64 贴图像素格一个固定阈值 [0,1)；与 wing.fsh 的公式必须一致
float wingDissolveThreshold(vec2 uv) {
    ivec2 cell = ivec2(floor(uv * 64.0));
    uint h = mix32((uint(cell.x) * 374761393u) ^ (uint(cell.y) * 668265263u));
    return float(h & 0xffffu) / 65535.0;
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
    float core = smoothstep(0.13, 0.0, r);
    float armX = pow(max(0.0, 1.0 - abs(p.y) * 14.0), 2.0) * smoothstep(0.5, 0.0, abs(p.x));
    float armY = pow(max(0.0, 1.0 - abs(p.x) * 14.0), 2.0) * smoothstep(0.5, 0.0, abs(p.y));
    float halo = smoothstep(0.42, 0.0, r) * 0.30;
    float twinkle = 0.75 + 0.25 * sin(seed * 6.2831 + 3.0);
    return clamp((core + (armX + armY) * 0.55 + halo) * twinkle, 0.0, 1.0);
}

void main() {
    // 盔甲版：整身覆盖（后续按标注的像素格再加遮罩）
    // 遮罩：穿戴盔甲的两遍绘制各自采样 layer_1 / layer_2 的遮罩；
    // 第一人称手臂用的是玩家皮肤 UV，不适用盔甲遮罩，故用 useMask 关闭。
    float mask = 1.0;
    if (useMask > 1.5) {
        // 2 = 绑定贴图即盔甲材质：只有材质像素才发光
        mask = texture(Sampler0, texCoord0).a;
    } else if (useMask > 0.5 && maskRect.z > 0.0) {
        // 盔甲模型的 UV 已归一化到 64x32 贴图本身（v 覆盖 0~1），
        // 与 64x32 遮罩一一对应，不需要任何缩放。
        vec2 maskUV = maskRect.xy + texCoord0 * maskRect.zw;
        mask = texture(Sampler0, maskUV).a;
    }
    mask *= opacity;

    // 顶点 alpha = 像素溶解进度（其它调用方都传 1.0，不触发）
    if (vertexColor.a < 1.0 && wingDissolveThreshold(texCoord0) >= vertexColor.a) { discard; }



    if (mask <= 0.004) { discard; }

    vec3 dir;
    if (guiMode > 0.5) {
        // GUI：方向照常取视线（不用 modelPos 伪造 —— 它 /16 后的量级会让方向几乎恒定），
        // 只跳过下面那段相机 yaw/pitch 旋转（GUI 里相机的朝向与娃娃无关）。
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
        // GUI：只跑 4 层（世界跑满 26 层）。物品栏面积太小，层数一多会把整块宝石点亮糊成一片；
        // 各层尺度 ds 在全量程拉开，层间速度差仍然明显。
        if (guiMode > 0.5 && i > 3) {
            break;
        }
        uint hs = hash3(i, 17, 41);
        float a1 = float(hs & 0xffffu) / 65535.0;
        float a2 = float((hs >> 16) & 0xffffu) / 65535.0;

        vec3 axis = normalize(vec3(sin(a1 * 6.2831), cos(a2 * 6.2831), sin((a1 + a2) * 6.2831)));
        vec3 ray  = rotAxis(axis, a1 * 6.2831) * dir;

        // ---- 坐标来源 ----
        // 世界：立方体贴图（按最大轴选面，投到该面）。
        // GUI：直接用 UV —— 各向同性、正交下不会退化、也不会在面上翻转；
        //      运动模型与世界完全一致（见下面 u/v 的 time 漂移）。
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
        float u0 = (guiMode > 0.5) ? texCoord0.x : cuv.x * 0.5 + 0.5;
        float v0 = (guiMode > 0.5) ? texCoord0.y : cuv.y * 0.5 + 0.5;

        float depth = float(SHELLS - i);
        // 每层的尺度：世界用 depth*0.45+2.5（2.95~14.2）；GUI 只有 4 层，
        // 把 ds 在全量程上拉开，层间速度差才够（层与层相对错动）
        float ds = (guiMode > 0.5) ? (2.95 + float(i) * 3.8) : (depth * 0.45 + 2.5);
        float freq = (guiMode > 0.5) ? GUI_K : 1.0;
        float dt   = (guiMode > 0.5) ? GUI_TIME : 1.0;
        // 世界里"星场彼此相对移动"来自**相机/实体在动**产生的视差，不是时间项本身
        // （世界的时间项只做竖直单向漂移）。物品栏是静态预览，没有相机运动，
        // 所以这里给每层合成一条自己的圆周轨迹：瞬时方向逐层不同、并随时间转向，
        // 不会出现"整体朝一个方向"的观感。
        float orbR = (guiMode > 0.5) ? GUI_ORBIT : 0.0;
        float gs   = (guiMode > 0.5) ? GUI_SPEED : 1.0;
        float orbS = (0.55 + 0.35 * a1) * gs;   // 角速度乘以总倍率 → 线速度同比
        float orbP = a2 * 6.2831;               // 初相：逐层不同
        vec2  orb  = vec2(cos(time * orbS + orbP), sin(time * orbS + orbP)) * orbR;
        float u = (u0 + orb.x) * ds * 0.42 * freq;
        float v = (v0 + time * 0.02 * dt * gs + orb.y) * ds * 0.42 * freq;

        ivec2 cell = ivec2(floor(vec2(u, v) * float(GRID)));
        uint h = hash3(cell.x * 7 + face, cell.y, i);
        // 盔甲遮罩层的可见面积很小，沿用物品的出星率会几乎看不见，
        // 因此 useMask=1 时提高出星率（7/100 → 18/100）
        int starCut = guiMode > 0.5 ? 16 : (useMask > 0.5 ? 18 : 7);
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
    // 盔甲层覆盖面积大，过亮会盖掉盔甲本身材质 → 亮度压回来
    float boost = useMask > 0.5 ? 1.6 : 1.0;
    acc *= shade * 1.5 * boost;

    vec3 col = vec3(0.030, 0.036, 0.090) * boost + acc;
    float alpha = clamp(max(max(col.r, col.g), col.b) * 1.6, 0.0, 1.0) * mask;
    // 盔甲层半透明：只叠一层光，不遮住底下材质。
    // 物品栏预览里遮罩只覆盖 1~3 个 texel，给满亮度就是一个白块（"光斑"），所以同样压暗。
    if (useMask > 0.5) {
        // 世界上覆盖面大、必须压暗才不糊住甲板；物品栏是小尺寸预览，
        // 参考实现的 opacity 是 1.25（不压暗），这里取 0.85 折中。
        alpha *= (guiMode > 0.5 ? 0.85 : 0.45);
    }
    fragColor = vec4(clamp(col, 0.0, 1.0), alpha);
}
