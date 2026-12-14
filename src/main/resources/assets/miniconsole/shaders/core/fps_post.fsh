#version 150

uniform sampler2D SceneTex;
uniform vec2 TexelSize;
uniform float Flash;
uniform float Damage;
uniform float Vignette;
uniform float Fxaa;
uniform float Desat;

in vec2 vUv;
out vec4 fragColor;

float luma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

vec3 fxaa(vec2 uv) {
    vec3 rgbM = texture(SceneTex, uv).rgb;
    if (Fxaa < 0.5) return rgbM;
    vec3 rgbNW = texture(SceneTex, uv + vec2(-1.0, -1.0) * TexelSize).rgb;
    vec3 rgbNE = texture(SceneTex, uv + vec2(1.0, -1.0) * TexelSize).rgb;
    vec3 rgbSW = texture(SceneTex, uv + vec2(-1.0, 1.0) * TexelSize).rgb;
    vec3 rgbSE = texture(SceneTex, uv + vec2(1.0, 1.0) * TexelSize).rgb;
    float lNW = luma(rgbNW), lNE = luma(rgbNE), lSW = luma(rgbSW), lSE = luma(rgbSE), lM = luma(rgbM);
    float lMin = min(lM, min(min(lNW, lNE), min(lSW, lSE)));
    float lMax = max(lM, max(max(lNW, lNE), max(lSW, lSE)));
    vec2 dir = vec2(-((lNW + lNE) - (lSW + lSE)), ((lNW + lSW) - (lNE + lSE)));
    float reduce = max((lNW + lNE + lSW + lSE) * 0.03125, 1.0 / 128.0);
    float rcp = 1.0 / (min(abs(dir.x), abs(dir.y)) + reduce);
    dir = clamp(dir * rcp, vec2(-8.0), vec2(8.0)) * TexelSize;
    vec3 a = 0.5 * (texture(SceneTex, uv + dir * (1.0 / 3.0 - 0.5)).rgb + texture(SceneTex, uv + dir * (2.0 / 3.0 - 0.5)).rgb);
    vec3 b = a * 0.5 + 0.25 * (texture(SceneTex, uv + dir * -0.5).rgb + texture(SceneTex, uv + dir * 0.5).rgb);
    float lB = luma(b);
    return (lB < lMin || lB > lMax) ? a : b;
}

void main() {
    vec3 c = fxaa(vUv);
    // мягкая плёночная кривая и чуть больше насыщенности
    c = c * (1.0 + c / 6.0) / (1.0 + c * 0.55);
    float l = luma(c);
    c = mix(vec3(l), c, 1.12 - Desat);
    vec2 d = vUv - 0.5;
    float vig = 1.0 - Vignette * dot(d, d) * 1.6;
    c *= vig;
    c = mix(c, vec3(1.0, 0.25, 0.22), Damage * 0.35 * smoothstep(0.15, 0.7, length(d)));
    c = mix(c, vec3(1.0), clamp(Flash, 0.0, 1.0));
    fragColor = vec4(c, 1.0);
}
