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
out float guiModeProj;

void main() {
    vec4 vp = ModelViewMat * vec4(Position + ModelOffset, 1.0);
    viewPos = vp.xyz;
    gl_Position = ProjMat * vp;
    vertexColor = Color;
    texCoord0 = UV0;
    // guiMode 在绘制时按真实投影矩阵现算（旧线 OutputStateShard 在 flush 时读 RenderSystem.getProjectionMatrix().m33() > 0.5）。
    // 正交投影（GUI / 物品栏图集槽位）的 m33 = 1；透视投影约 -1。放入顶点插值常量，避免提交阶段猜投影类型。
    guiModeProj = ProjMat[3][3] > 0.5 ? 1.0 : 0.0;
}
