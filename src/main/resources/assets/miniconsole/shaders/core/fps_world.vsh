#version 150

in vec3 Position;
in vec4 Color;
in ivec2 UV1;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat4 ShadowMat;
uniform mat4 ShadowMat2;
uniform float FpsTime;
uniform vec3 ModelOffset;

out vec3 vWorld;
out vec3 vNormal;
out vec3 vColor;
out float vAo;
out float vLamp;
flat out int vMat;
out vec4 vShadow;
out vec4 vShadow2;

void main() {
    vec3 p = Position + ModelOffset;
    float wind = Color.a;
    if (wind > 0.01) {
        float t = FpsTime * 1.7 + p.x * 0.35 + p.z * 0.27;
        p.x += sin(t) * 0.06 * wind;
        p.z += cos(t * 0.8 + 1.3) * 0.05 * wind;
        p.y += sin(t * 1.3) * 0.025 * wind;
    }
    vWorld = p;
    vNormal = Normal;
    vColor = Color.rgb;
    int packed = UV1.x;
    vMat = packed & 63;
    vAo = float((packed >> 6) & 255) / 255.0;
    vLamp = float(UV1.y) / 16000.0;
    vShadow = ShadowMat * vec4(p + Normal * 0.05, 1.0);
    vShadow2 = ShadowMat2 * vec4(p + Normal * 0.03, 1.0);
    gl_Position = ProjMat * ModelViewMat * vec4(p, 1.0);
}
