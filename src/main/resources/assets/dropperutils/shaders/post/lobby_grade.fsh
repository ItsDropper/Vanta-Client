#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;

layout(std140) uniform LobbyGradeUniforms {
    vec4 GradeParams;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// Soft-knee bright pass: only genuinely bright pixels (lanterns, fire, sunlit leaves) bloom.
vec3 brightPass(vec3 color) {
    float peak = max(color.r, max(color.g, color.b));
    float knee = smoothstep(0.62, 1.0, peak);
    return color * knee;
}

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

void main() {
    vec4 source = texture(InSampler, texCoord);
    float strength = clamp(GradeParams.x, 0.0, 1.0);
    float saturation = max(0.0, GradeParams.y);
    float contrast = max(0.0, 1.0 + GradeParams.z * strength);
    float vignetteStrength = clamp(GradeParams.w * strength, 0.0, 0.5);

    vec3 color = source.rgb;
    float luminance = dot(color, vec3(0.2126, 0.7152, 0.0722));

    // Saturation and contrast around mid grey.
    vec3 graded = mix(vec3(luminance), color, mix(1.0, saturation, strength));
    graded = (graded - 0.5) * contrast + 0.5;

    // Split toning: cool, slightly teal shadows and warm highlights, so the scene reads as lit
    // rather than flat. Weighted by luminance so mid-tones keep their natural colour.
    float shadowWeight = 1.0 - smoothstep(0.0, 0.5, luminance);
    float highlightWeight = smoothstep(0.45, 1.0, luminance);
    graded += vec3(-0.012, 0.004, 0.026) * shadowWeight * strength;
    graded += vec3(0.034, 0.016, -0.012) * highlightWeight * strength;

    // Gentle shoulder so bright sky and foliage roll off instead of clipping.
    vec3 shoulder = graded / (1.0 + max(graded - 0.72, 0.0) * 0.55);
    graded = mix(graded, shoulder, 0.8 * strength);

    // Two-ring bloom: a tight ring for crisp glints and a wide one for the soft halo.
    vec2 texel = 1.0 / vec2(textureSize(InSampler, 0));
    vec3 tight = vec3(0.0);
    vec3 wide = vec3(0.0);
    for (int i = 0; i < 8; i++) {
        float a = 0.785398 * float(i);
        vec2 dir = vec2(cos(a), sin(a));
        tight += brightPass(texture(InSampler, texCoord + dir * texel * 2.5).rgb);
        wide += brightPass(texture(InSampler, texCoord + dir * texel * 7.0).rgb);
    }
    graded += (tight * 0.030 + wide * 0.045) * strength;

    // A faint warm wash from the left, matching the light shafts the interface draws on top.
    float side = smoothstep(0.75, 0.0, texCoord.x);
    graded += vec3(0.050, 0.030, 0.008) * side * 0.5 * strength;

    // Vignette.
    vec2 centered = (texCoord - vec2(0.5)) * vec2(1.0, 0.78);
    float edge = smoothstep(0.30, 0.90, length(centered));
    graded *= 1.0 - edge * vignetteStrength;

    // One level of dither hides banding in the dark gradients the grade creates.
    graded += (hash12(gl_FragCoord.xy) - 0.5) * (1.5 / 255.0);

    fragColor = vec4(clamp(graded, 0.0, 1.0), source.a);
}
