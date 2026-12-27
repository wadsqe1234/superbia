#version 330

// 盔甲 / 皮肤罩 / 背翼 / 第一人称手臂星空（cosmic_armor）——目标 26.1.2 管线版顶点着色器。

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;

out vec4 vertexColor;
out vec2 texCoord0;
out vec3 viewPos;
out vec3 modelPos;
out float guiModeProj;

void main() {
    vec4 vp = ModelViewMat * vec4(Position + ModelOffset, 1.0);
    viewPos = vp.xyz;
    // 模型局部坐标（正交投影下用它伪造采样方向，见 fsh 的 guiMode 分支）
    modelPos = Position;
    gl_Position = ProjMat * vp;
    vertexColor = Color;
    texCoord0 = UV0;
    // 正交投影（GUI / 物品栏里的盔甲娃娃与图标）→ 1；透视投影（世界/手持）→ 0。与旧线 flush 时读投影矩阵等价。
    guiModeProj = ProjMat[3][3] > 0.5 ? 1.0 : 0.0;
}
