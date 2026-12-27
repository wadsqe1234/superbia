#version 330

// 背翼底面 / 亮边（wing）——目标 26.1.2 管线版顶点着色器。

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;

out vec4 vertexColor;
out vec2 texCoord0;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position + ModelOffset, 1.0);
    vertexColor = Color;
    texCoord0 = UV0;
}
