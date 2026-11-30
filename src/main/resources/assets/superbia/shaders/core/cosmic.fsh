#version 150

// 视差星空（程序化 + 解析式刀身遮罩）
//
// 为什么把形状写在着色器里：
//   之前用 44 个小四边形表达刀身，只画出一丝；而**单个四边形**完全正常。
//   刀身是规则图形（16x16 网格里的一段斜带），可以在着色器里精确判定，
//   于是只需要一个四边形、不需要再采样 mask 贴图。
//
// 视差原理（同 Avaritia）：
//   fPos 为视空间位置 → 射线 = normalize(-fPos)，再按相机 yaw/pitch 旋转，
//   转成球面 UV 取程序化星点；视角一变，星点坐标就跟着变。

uniform float time;
uniform float yaw;
uniform float pitch;
uniform vec3 tint;
uniform float density;

in vec3 fPos;
in vec2 texCoord0;

out vec4 fragColor;

const float PI = 3.14159265358979323846;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
}

mat3 rotateAxis(vec3 axis, float angle) {
    axis = normalize(axis);
    float s = sin(angle), c = cos(angle), oc = 1.0 - c;
    return mat3(
        oc * axis.x * axis.x + c,          oc * axis.x * axis.y - axis.z * s, oc * axis.z * axis.x + axis.y * s,
        oc * axis.x * axis.y + axis.z * s, oc * axis.y * axis.y + c,          oc * axis.y * axis.z - axis.x * s,
        oc * axis.z * axis.x - axis.y * s, oc * axis.y * axis.z + axis.x * s, oc * axis.z * axis.z + c);
}

/** 刀身解析遮罩：16x16 网格里第 row 行的列范围（与 SWORD_PARTS 的 B 区一致）。 */
bool isBlade(float u, float v) {
    // v 轴与贴图一致：v=0 在贴图顶行
    int col = int(floor(clamp(u, 0.0, 0.9999) * 16.0));
    int row = int(floor(clamp(v, 0.0, 0.9999) * 16.0));

    if (row > 9) {
        return false;
    }
    int colMin = max(6, 13 - row);
    int colMax = 15 - max(0, row - 2);
    return col >= colMin && col <= colMax;
}

void main() {
    // 1) 相机 → 片元的射线（视空间）
    vec3 dir = normalize(-fPos);

    // 2) 按相机朝向旋转 → 视差
    float sp = sin(radians(pitch)), cp = cos(radians(pitch));
    dir = vec3(dir.x, dir.y * cp - dir.z * sp, dir.y * sp + dir.z * cp);
    float sy = sin(radians(-yaw)), cy = cos(radians(-yaw));
    dir = vec3(dir.z * sy + dir.x * cy, dir.y, dir.z * cy - dir.x * sy);
    dir = normalize(dir);

    // 3) 四层球面采样
    vec3 col = vec3(0.02, 0.03, 0.07);

    for (int i = 0; i < 4; i++) {
        float fi = float(i);

        vec3 axis = normalize(vec3(sin(fi * 3.7 + 1.0), cos(fi * 2.9 + 2.0), sin(fi * 1.3 + 3.0)));
        vec3 ray = rotateAxis(axis, fi * 0.9) * dir;

        float u = 0.5 + atan(ray.z, ray.x) / (2.0 * PI);
        float v = 0.5 + asin(clamp(ray.y, -1.0, 1.0)) / PI;

        float scale = 10.0 + fi * 9.0;
        vec2 uv = vec2(u, v) * scale + vec2(fi * 7.3, time * (0.03 + 0.02 * fi));
        vec2 cell = floor(uv);
        vec2 f = fract(uv) - 0.5;

        float h = hash(cell + fi * 37.0);
        float star = step(0.90 - density * 0.25, h) * smoothstep(0.45, 0.02, length(f));

        vec3 starColor = mix(tint, vec3(1.0), step(0.995, h) * 0.75);
        col += star * starColor * (1.0 - fi * 0.18);
    }

    // 不用 discard（之前 discard 后整片消失，说明判定恒假）；先输出遮罩形状：
    // 刀身内 = 星空，刀身外 = 黑
    float m = isBlade(texCoord0.x, texCoord0.y) ? 1.0 : 0.0;
    fragColor = vec4(col * m, 1.0);
}
