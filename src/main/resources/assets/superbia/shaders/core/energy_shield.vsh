#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in vec2 UV2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec4 vertexColor;
out vec2 uv0;
out vec3 viewPos;
out vec3 normalView;

void main() {
    vec4 vp = ModelViewMat * vec4(Position, 1.0);
    viewPos = vp.xyz;
    // 椭球以脚底 y=0 为原点、中心 y=0.98；法线用近似球法线（rx≈rz≈1.05、ry=1.16）
    vec3 n = normalize(Position - vec3(0.0, 0.98, 0.0));
    normalView = mat3(ModelViewMat) * n;
    uv0 = UV0;
    vertexColor = Color;
    gl_Position = ProjMat * vp;
}
