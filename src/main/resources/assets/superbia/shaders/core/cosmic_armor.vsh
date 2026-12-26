#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec4 vertexColor;
out vec2 texCoord0;
out vec3 viewPos;
out vec3 modelPos;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    viewPos = (ModelViewMat * vec4(Position, 1.0)).xyz;
    // 模型局部坐标（正交投影下用它伪造采样方向，见 fsh 的 guiMode 分支）
    modelPos = Position;
    vertexColor = Color;
    texCoord0 = UV0;
}
