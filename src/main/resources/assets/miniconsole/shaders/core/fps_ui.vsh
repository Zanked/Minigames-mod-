#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in ivec2 UV1;
in ivec2 UV2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 vUv;
out vec4 vColor;
flat out int vMode;
flat out int vExtra;
flat out int vParam;
flat out vec2 vHalf;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vUv = UV0;
    vColor = Color;
    vMode = UV1.x & 7;
    vExtra = UV1.x >> 3;
    vParam = UV1.y;
    vHalf = vec2(UV2) * 0.25;
}
