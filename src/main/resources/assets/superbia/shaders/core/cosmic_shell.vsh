#version 330

// 物品星空覆层（cosmic_shell）——目标 26.1.2 管线版顶点着色器。
// 旧线是 #version 150 + 裸 uniform mat4 ModelViewMat/ProjMat；
// 目标矩阵只存在于 std140 UBO 中，通过 moj_import 引入 DynamicTransforms / Projection。

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;

out vec4 vertexColor;
out vec2 texCoord0;
out vec3 viewPos;

void main() {
    vec4 vp = ModelViewMat * vec4(Position + ModelOffset, 1.0);
    viewPos = vp.xyz;
    gl_Position = ProjMat * vp;
    vertexColor = Color;
    texCoord0 = UV0;
}
