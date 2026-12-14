#version 150

in vec3 Position;
in vec4 Color;
in ivec2 UV1;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float FpsTime;
uniform vec3 ModelOffset;

void main() {
    vec3 p = Position + ModelOffset;
    float wind = Color.a;
    if (wind > 0.01) {
        float t = FpsTime * 1.7 + p.x * 0.35 + p.z * 0.27;
        p.x += sin(t) * 0.06 * wind;
        p.z += cos(t * 0.8 + 1.3) * 0.05 * wind;
    }
    gl_Position = ProjMat * ModelViewMat * vec4(p, 1.0);
}
