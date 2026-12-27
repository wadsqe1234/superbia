#version 330

// 暗物质能量护盾（energy_shield）——目标 26.1.2 管线版顶点着色器。

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;

out vec4 vertexColor;
out vec2 uv0;
out vec3 viewPos;
out vec3 normalView;

void main() {
    vec4 vp = ModelViewMat * vec4(Position + ModelOffset, 1.0);
    viewPos = vp.xyz;
    // 椭球以脚底 y=0 为原点、中心 y=0.98；法线用近似球法线（rx≈rz≈1.05、ry=1.16）
    vec3 n = normalize(Position - vec3(0.0, 0.98, 0.0));
    normalView = mat3(ModelViewMat) * n;
    uv0 = UV0;
    vertexColor = Color;
    gl_Position = ProjMat * vp;
}
