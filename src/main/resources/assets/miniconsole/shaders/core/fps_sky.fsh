#version 150

uniform mat4 InvViewProj;
uniform vec3 SunDir;
uniform vec3 FogColor2;

in vec2 vNdc;
out vec4 fragColor;

void main() {
    vec4 a = InvViewProj * vec4(vNdc, -1.0, 1.0);
    vec4 b = InvViewProj * vec4(vNdc, 1.0, 1.0);
    vec3 dir = normalize(b.xyz / b.w - a.xyz / a.w);
    float h = dir.y;
    vec3 zenith = vec3(0.36, 0.62, 0.88);
    vec3 horizon = vec3(0.86, 0.84, 0.8);
    vec3 col = mix(horizon, zenith, pow(clamp(h * 1.3 + 0.05, 0.0, 1.0), 0.65));
    col = mix(col, FogColor2, smoothstep(0.12, -0.05, h));
    vec3 L = normalize(SunDir);
    float s = max(dot(dir, L), 0.0);
    col += vec3(1.0, 0.85, 0.6) * pow(s, 8.0) * 0.25;
    col += vec3(1.0, 0.95, 0.85) * smoothstep(0.9993, 0.9997, s) * 2.0;
    fragColor = vec4(col, 1.0);
}
