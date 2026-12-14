#version 150

uniform sampler2D ShadowStatic;
uniform sampler2D ShadowDyn;
uniform vec3 SunDir;
uniform vec3 CamPos;
uniform float FpsTime;
uniform vec3 FogColor2;
uniform vec2 FogRange;
uniform float ShadowOn;
uniform vec4 Tint;
uniform float Emissive;

in vec3 vWorld;
in vec3 vNormal;
in vec3 vColor;
in float vAo;
in float vLamp;
flat in int vMat;
in vec4 vShadow;
in vec4 vShadow2;

out vec4 fragColor;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float vnoise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash(i), b = hash(i + vec2(1, 0)), c = hash(i + vec2(0, 1)), d = hash(i + vec2(1, 1));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(vec2 p) {
    return vnoise(p) * 0.55 + vnoise(p * 2.13) * 0.28 + vnoise(p * 4.37) * 0.17;
}

// Плоские координаты поверхности по нормали (горизонталь — xz, стены — вдоль стены и y)
vec2 surfUV(vec3 p, vec3 n) {
    vec3 a = abs(n);
    if (a.y > 0.7) return p.xz;
    if (a.x > a.z) return vec2(p.z, p.y);
    return vec2(p.x, p.y);
}

float lineMask(float v, float w) {
    float f = abs(fract(v) - 0.5);
    return smoothstep(0.5 - w, 0.5 - w * 0.4, f);
}

vec3 detail(vec3 base, int mat, vec3 p, vec3 n) {
    vec2 uv = surfUV(p, n);
    float aY = abs(n.y);
    if (mat == 1) { // песок: рябь и зерно
        float rip = sin(dot(p.xz, vec2(0.9, 0.42)) * 3.2 + fbm(p.xz * 0.35) * 6.0);
        float big = fbm(p.xz * 0.08);
        base *= 0.94 + 0.05 * rip * aY + 0.08 * (big - 0.5) + 0.04 * (hash(floor(p.xz * 30.0)) - 0.5);
    } else if (mat == 2) { // плитка / мостовая
        vec2 t = uv / vec2(1.0, 1.0);
        vec2 id = floor(t + vec2(floor(t.y) * 0.5, 0.0));
        float g = min(lineMask(t.x + floor(t.y) * 0.5, 0.03), lineMask(t.y, 0.03));
        float v = hash(id);
        base *= (0.9 + v * 0.14) * mix(0.78, 1.0, g);
        base *= 0.95 + 0.08 * fbm(p.xz * 0.6);
    } else if (mat == 3) { // кладка песчаника
        vec2 t = uv / vec2(1.1, 0.48);
        float row = floor(t.y);
        float g = min(lineMask(t.x + row * 0.5, 0.025), lineMask(t.y, 0.035));
        float v = hash(vec2(floor(t.x + row * 0.5), row));
        base *= (0.92 + v * 0.12) * mix(0.82, 1.0, g);
    } else if (mat == 4) { // штукатурка: пятна и подтёки
        float b = fbm(uv * 0.45);
        float st = fbm(vec2(uv.x * 3.0, uv.y * 0.3)) ;
        base *= 0.93 + 0.1 * b - 0.04 * smoothstep(0.6, 0.9, st);
        base *= 1.0 - 0.1 * smoothstep(1.2, 0.0, p.y - floor(p.y / 64.0) * 64.0 < 0.0 ? 0.0 : 1.0) * 0.0;
    } else if (mat == 5) { // дерево: доски
        float plank = aY > 0.7 ? p.x * 4.0 : uv.y * 5.0;
        float g = lineMask(plank, 0.06);
        float grain = vnoise(vec2(plank * 1.3, (aY > 0.7 ? p.z : uv.x) * 6.0));
        base *= (0.88 + 0.1 * hash(vec2(floor(plank), 3.0)) + 0.06 * grain) * mix(0.75, 1.0, g);
    } else if (mat == 7) { // ткань
        base *= 0.96 + 0.04 * sin(uv.x * 60.0) * sin(uv.y * 60.0);
    } else if (mat == 8) { // листва
        base *= 0.9 + 0.2 * vnoise(p.xz * 3.0 + p.y);
    } else if (mat == 9) { // черепица
        vec2 t = uv * vec2(3.0, 4.0);
        base *= mix(0.8, 1.0, lineMask(t.y, 0.08)) * (0.92 + 0.1 * hash(floor(t)));
    } else if (mat == 13) { // скалы
        base *= 0.88 + 0.18 * fbm(vec2(p.x + p.z, p.y) * 0.05);
    }
    return base;
}

float shadowAt(sampler2D tex, vec3 sc, float bias) {
    if (sc.x < 0.0 || sc.x > 1.0 || sc.y < 0.0 || sc.y > 1.0 || sc.z > 1.0) return 1.0;
    vec2 ts = 1.0 / vec2(textureSize(tex, 0));
    float lit = 0.0;
    vec2 o[8] = vec2[](vec2(-0.94, -0.4), vec2(0.95, -0.77), vec2(-0.09, -0.93), vec2(0.34, 0.29),
                       vec2(-0.82, 0.54), vec2(0.54, 0.89), vec2(-0.26, 0.11), vec2(0.73, -0.11));
    for (int i = 0; i < 8; i++) {
        float d = texture(tex, sc.xy + o[i] * ts * 1.6).r;
        lit += sc.z - bias <= d ? 1.0 : 0.0;
    }
    return lit / 8.0;
}

void main() {
    vec3 n = normalize(vNormal);
    vec3 albedo = detail(vColor, vMat, vWorld, n) * Tint.rgb;
    vec3 L = normalize(SunDir);
    float ndl = max(dot(n, L), 0.0);
    float sh = 1.0;
    if (ShadowOn > 0.5 && ndl > 0.0) {
        vec3 sc = vShadow.xyz / vShadow.w * 0.5 + 0.5;
        vec3 sc2 = vShadow2.xyz / vShadow2.w * 0.5 + 0.5;
        float bias = 0.0004 + 0.0010 * (1.0 - ndl);
        sh = min(shadowAt(ShadowStatic, sc, bias), shadowAt(ShadowDyn, sc2, bias * 1.5));
    }
    vec3 sunCol = vec3(1.08, 0.98, 0.84);
    vec3 skyAmb = vec3(0.50, 0.58, 0.72);
    vec3 bounce = vec3(0.58, 0.48, 0.38);
    vec3 amb = mix(bounce, skyAmb, n.y * 0.5 + 0.5) * 0.62;
    float ao = vAo;
    vec3 col = albedo * (amb * ao + sunCol * ndl * sh * 0.95);
    // тёплый свет фонарей
    col += albedo * vec3(1.0, 0.68, 0.36) * vLamp * 0.75;
    // блики для металла, стекла, воды
    vec3 V = normalize(CamPos - vWorld);
    if (vMat == 6 || vMat == 10 || vMat == 11) {
        vec3 H = normalize(L + V);
        float spec = pow(max(dot(n, H), 0.0), vMat == 6 ? 24.0 : 64.0) * sh;
        col += sunCol * spec * (vMat == 6 ? 0.25 : 0.6);
        if (vMat == 11) col = mix(col, vec3(0.55, 0.68, 0.8) * (0.5 + 0.5 * ao), 0.25 * (1.0 - abs(dot(n, V))));
    }
    if (vMat == 10) {
        float w = sin(vWorld.x * 3.0 + FpsTime * 2.0) * sin(vWorld.z * 2.7 - FpsTime * 1.6);
        col *= 0.92 + 0.12 * w;
    }
    if (vMat == 12) col = vColor * (1.25 + 0.1 * sin(FpsTime * 3.0));
    col += albedo * Emissive;
    // атмосферная дымка
    float dist = length(CamPos - vWorld);
    float fog = clamp((dist - FogRange.x) / (FogRange.y - FogRange.x), 0.0, 1.0);
    fog = fog * fog * (3.0 - 2.0 * fog);
    col = mix(col, FogColor2, fog * 0.9);
    fragColor = vec4(col, Tint.a);
}
