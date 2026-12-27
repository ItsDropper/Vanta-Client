#version 330
#extension GL_ARB_separate_shader_objects : require

// Vanta vector renderer fragment stage. One draw call per shape; U[0].z selects the shape:
// 0 rounded-rect fill (vertical gradient), 1 rounded-rect stroke, 2 capsule/line/disc,
// 3 arc with round caps, 4 polygon (coverage in vUV.x), 5 image, 6 text atlas glyphs,
// 7 point light on a rounded rect (or its border), 8 outer glow of a rounded rect.
layout(std140) uniform VgParams {
    vec4 U[10];
};

uniform sampler2D Sampler0;

layout(location = 0) in vec2 vPix;
layout(location = 1) in vec2 vUV;

layout(location = 0) out vec4 fragColor;

const float TAU = 6.28318530718;

float sdRound(vec2 p, vec4 rect, vec4 r) {
    vec2 half_ = rect.zw * 0.5;
    vec2 q = p - (rect.xy + half_);
    float rad = q.x < 0.0 ? (q.y < 0.0 ? r.x : r.w) : (q.y < 0.0 ? r.y : r.z);
    vec2 d = abs(q) - half_ + rad;
    return min(max(d.x, d.y), 0.0) + length(max(d, 0.0)) - rad;
}

float sdSegment(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a;
    vec2 ba = b - a;
    float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1.0e-6), 0.0, 1.0);
    return length(pa - ba * h);
}

float cover(float d) {
    return clamp(0.5 - d, 0.0, 1.0);
}

void main() {
    vec4 clip = U[1];
    if (vPix.x < clip.x || vPix.y < clip.y || vPix.x >= clip.z || vPix.y >= clip.w) {
        discard;
    }

    float mode = U[0].z;
    vec4 rect = U[2];
    vec4 radii = U[3];
    vec4 c0 = U[4];
    vec4 c1 = U[5];
    vec4 g = U[6];
    vec4 s = U[7];
    vec4 t = U[8];

    vec4 color = c0;
    float coverage = 1.0;

    if (mode < 0.5) {
        coverage = cover(sdRound(vPix, rect, radii));
        float span = g.y - g.x;
        float k = span > 0.0 ? clamp((vPix.y - g.x) / span, 0.0, 1.0) : 0.0;
        color = mix(c0, c1, k);
    } else if (mode < 1.5) {
        float d = sdRound(vPix, rect, radii);
        coverage = cover(abs(d) - g.z * 0.5);
    } else if (mode < 2.5) {
        float w = t.x;
        float scale = 1.0;
        if (w < 1.0) {
            scale = w * w;
            w = 1.0;
        }
        coverage = cover(sdSegment(vPix, s.xy, s.zw) - w * 0.5) * scale;
    } else if (mode < 3.5) {
        vec2 c = s.xy;
        float radius = s.z;
        float w = s.w;
        float from = t.x;
        float sweep = t.y;
        vec2 pc = vPix - c;
        float a = atan(pc.y, pc.x);
        float tt = mod(a - from, TAU);
        vec2 e0 = c + radius * vec2(cos(from), sin(from));
        vec2 e1 = c + radius * vec2(cos(from + sweep), sin(from + sweep));
        float d = min(length(vPix - e0), length(vPix - e1));
        if (tt <= sweep || sweep >= TAU - 1.0e-4) {
            d = min(d, abs(length(pc) - radius));
        }
        coverage = cover(d - w * 0.5);
    } else if (mode < 4.5) {
        coverage = clamp(vUV.x, 0.0, 1.0);
    } else if (mode < 5.5) {
        vec4 tex = texture(Sampler0, vUV);
        fragColor = vec4(tex.rgb * tex.a, tex.a) * U[0].w;
        return;
    } else if (mode < 6.5) {
        coverage = texture(Sampler0, vUV).r;
    } else if (mode < 7.5) {
        float d = sdRound(vPix, rect, radii);
        coverage = s.w > 0.0 ? cover(abs(d + s.w * 0.5) - s.w * 0.5) : cover(d);
        coverage *= clamp(1.0 - length(vPix - s.xy) / s.z, 0.0, 1.0);
    } else {
        float d = sdRound(vPix, rect, radii);
        coverage = (1.0 - smoothstep(-s.x * 0.5, s.x * 0.5, d)) * (1.0 - cover(d));
    }

    fragColor = vec4(color.rgb * color.a, color.a) * coverage;
}
