#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;

in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

uint mix32(uint x) {
    x ^= x >> 16; x *= 0x7feb352du;
    x ^= x >> 15; x *= 0x846ca68bu;
    x ^= x >> 16;
    return x;
}

// 每个 64x64 贴图像素格一个固定阈值 [0,1)；与 cosmic_armor.fsh 的公式必须一致
float wingDissolveThreshold(vec2 uv) {
    ivec2 cell = ivec2(floor(uv * 64.0));
    uint h = mix32((uint(cell.x) * 374761393u) ^ (uint(cell.y) * 668265263u));
    return float(h & 0xffffu) / 65535.0;
}

void main() {
    vec4 tex = texture(Sampler0, texCoord0);
    if (tex.a < 0.01) {
        discard;
    }
    // 顶点 alpha = 像素溶解进度（0 全隐藏 / 1 全显示）
    if (vertexColor.a < 1.0 && wingDissolveThreshold(texCoord0) >= vertexColor.a) {
        discard;
    }
    fragColor = vec4(tex.rgb * vertexColor.rgb, tex.a) * ColorModulator;
}
