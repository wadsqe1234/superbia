#version 330

// 物品星空覆层（cosmic_shell）——复刻 1.21.1 旧线 superbia:shaders/core/cosmic_shell.fsh 的参数与数学。
// 旧线是唯一金标准（§216/§217）：本文件不引入任何自创参数（无 boost、无不透明遮罩、无局部旋转、无盔甲参数搬运）。
//
// 26.1.2 唯一适配层：旧线裸 uniform（time/yaw/pitch/opacity/guiMode/spriteRect/maskRect）在目标只有
// std140 UBO 通道，改为从 `SuperbiaParams` 读取（SuperbiaShaderUniforms 在渲染前写入切片）：
//   time/yaw/pitch/opacity = Params0.xyzw；guiMode = Params1.x；
//   spriteRect = SpriteRect（物品 sprite 在 items 图集里的矩形）；
//   maskRect   = MaskRect（该物品遮罩在方块图集里的矩形）。
// 其余逐行与旧线一致：SHELLS=26、GRID=12、DENSITY=100、出星率 7/100、星形核 0.13/臂宽 1/14/光晕 0.42×0.30、
//   scale=depth*0.45+2.5、u=u0*scale*0.42、v=(v0+time*0.02)*scale*0.42、
//   local 偏移 6.0 仅 guiMode=1 生效、acc*=shade*1.5、底色 (0.030,0.036,0.090)、
//   最终 alpha=clamp(max(col)*1.6,0,1)*mask（半透明叠加，不遮住底图材质颜色）。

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

    // GUI（正交投影）下所有片元视线几乎一致，用局部坐标扰动出星场分布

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
        // GUI（正交投影）下所有片元视线几乎相同，用局部坐标平移采样位置：
        // 只改变"取哪一片星场"，不改变形状映射，所以星芒不会被拉长
        u += (local.x - 0.5) * 6.0 * guiMode;
        v += (local.y - 0.5) * 6.0 * guiMode;

        ivec2 cell = ivec2(floor(vec2(u, v) * float(GRID)));
        uint h = hash3(cell.x * 7 + face, cell.y, i);
        if (int(h % uint(DENSITY)) >= 7) continue;

        vec2 f = fract(vec2(u, v) * float(GRID)) - 0.5;
        float ox = float((h >> 5) & 0xffu) / 255.0 - 0.5;
        float oy = float((h >> 13) & 0xffu) / 255.0 - 0.5;
        f += vec2(ox, oy) * 0.45;

        float seed = float(h % 1000u) / 1000.0;
        float star = starShape(f, seed);

        float alpha = star * (0.40 + 1.0 / depth) * 0.85;

        float warm = step(0.86, seed);
        vec3 tint = mix(vec3(0.62, 0.78, 1.0), vec3(1.0, 0.95, 0.85), warm);
        acc += tint * alpha;
    }

    vec3 shade = vertexColor.rgb * 0.2 + 0.8;
    acc *= shade * 1.5;

    vec3 col = vec3(0.030, 0.036, 0.090) + acc;
    float alpha = clamp(max(max(col.r, col.g), col.b) * 1.6, 0.0, 1.0) * mask;
    fragColor = vec4(clamp(col, 0.0, 1.0), alpha);
}
