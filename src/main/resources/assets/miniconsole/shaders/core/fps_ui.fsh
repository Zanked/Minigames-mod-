#version 150

uniform sampler2D FontTex;
uniform sampler2D ImageTex;
uniform float PxScale;

in vec2 vUv;
in vec4 vColor;
flat in int vMode;
flat in int vExtra;
flat in int vParam;
flat in vec2 vHalf;

out vec4 fragColor;

float sdRound(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

float cover(float d) {
    float w = max(fwidth(d), 1e-4);
    return clamp(0.5 - d / w, 0.0, 1.0);
}

void main() {
    vec4 c = vColor;
    if (vMode == 0) {
        c.a *= cover(sdRound(vUv, vHalf, float(vParam) * 0.25));
    } else if (vMode == 1) {
        float s = texture(FontTex, vUv).r;
        float w = max(fwidth(s) * 0.75, 1e-4);
        c.a *= smoothstep(0.5 - w, 0.5 + w, s);
    } else if (vMode == 2) {
        float s = texture(FontTex, vUv).r;
        float t = 0.5 - float(vParam) / 1000.0;
        float w = fwidth(s) * 0.75 + float(vExtra) / 100.0;
        c.a *= smoothstep(t - w, t + w, s);
    } else if (vMode == 3) {
        c *= texture(ImageTex, vUv);
    } else if (vMode == 4) {
        float d = sdRound(vUv, vHalf, float(vParam) * 0.25);
        float b = max(float(vExtra) * 0.25, 0.5);
        c.a *= 1.0 - smoothstep(-b, b, d);
    } else if (vMode == 5) {
        float r = length(vUv);
        float th = vHalf.y;
        float d = abs(r - (vHalf.x - th * 0.5)) - th * 0.5;
        float a = cover(d);
        float ang = fract(atan(vUv.x, -vUv.y) / 6.2831853 + 1.0);
        float p = float(vParam) / 1000.0;
        if (p < 0.999) a *= clamp((p - ang) * r * 6.2831853 + 0.5, 0.0, 1.0);
        c.a *= a;
    }
    if (c.a <= 0.002) discard;
    fragColor = c;
}
