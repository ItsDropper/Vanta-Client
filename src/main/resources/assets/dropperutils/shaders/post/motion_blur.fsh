#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sample0Sampler;
uniform sampler2D DepthSampler;

layout(std140) uniform MotionBlurUniforms {
    mat4 InvCurrent;
    mat4 Previous;
    // x: longest blur as a share of screen height, y: 1 when clip depth is 0..1
    vec4 Params;
    // xyz: centre of the player relative to the camera, w: radius kept sharp (0 = none)
    vec4 Mask;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// The point of the world behind a pixel, relative to the camera, in homogeneous coordinates.
vec4 worldPoint(vec2 uv) {
    float depth = texture(DepthSampler, uv).r;
    float z = Params.y > 0.5 ? depth : depth * 2.0 - 1.0;
    return InvCurrent * vec4(uv * 2.0 - 1.0, z, 1.0);
}

bool isPlayer(vec2 uv) {
    if (Mask.w <= 0.0) return false;
    vec4 point = worldPoint(uv);
    return abs(point.w) > 1e-6 && distance(point.xyz / point.w, Mask.xyz) < Mask.w;
}

// Interleaved gradient noise: turns the banding of a few samples into fine, even grain.
float noise(vec2 pixel) {
    return fract(52.9829189 * fract(dot(pixel, vec2(0.06711056, 0.00583715))));
}

void main() {
    vec4 color = texture(Sample0Sampler, texCoord);
    fragColor = color;

    vec4 point = worldPoint(texCoord);
    if (point.w < -1e-6) point = -point;
    else point.w = max(point.w, 0.0);
    vec4 before = Previous * point;
    if (before.w <= 1e-6 || isPlayer(texCoord)) return;

    vec2 size = vec2(textureSize(Sample0Sampler, 0));
    vec2 path = (texCoord - (before.xy / before.w * 0.5 + 0.5)) * size;
    float len = length(path);
    float longest = Params.x * size.y;
    if (len > longest) {
        path *= longest / len;
        len = longest;
    }
    if (len < 0.75) return;

    int samples = int(clamp(len * 0.5 + 3.0, 4.0, 16.0));
    float jitter = noise(gl_FragCoord.xy);
    vec3 sum = vec3(0.0);
    float count = 0.0;
    for (int i = 0; i < samples; i++) {
        // Centred on the pixel, so edges spread evenly instead of dragging behind.
        float t = (float(i) + jitter) / float(samples) - 0.5;
        vec2 uv = clamp(texCoord + path * t / size, vec2(0.0), vec2(1.0));
        if (isPlayer(uv)) continue;
        sum += texture(Sample0Sampler, uv).rgb;
        count += 1.0;
    }
    if (count > 0.0) fragColor = vec4(sum / count, color.a);
}
