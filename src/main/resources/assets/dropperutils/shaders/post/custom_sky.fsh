#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sample0Sampler;
uniform sampler2D SkySampler;

layout(std140) uniform CustomSkyUniforms {
    mat4 InvViewProjection;
    // x: opacity, y: height of the horizon fade, z: turn (0..1), w: 1 to add instead of cover
    vec4 Params;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const float PI = 3.14159265359;

void main() {
    vec4 game = texture(Sample0Sampler, texCoord);
    // The view ray runs from the camera's centre through a point behind this pixel.
    vec4 point = InvViewProjection * vec4(texCoord * 2.0 - 1.0, 0.5, 1.0);
    vec4 eye = InvViewProjection * vec4(0.0, 0.0, 1.0, 0.0);
    vec3 origin = abs(eye.w) > 1e-6 ? eye.xyz / eye.w : vec3(0.0);
    vec3 ray = normalize(point.xyz / point.w - origin);

    vec2 uv = vec2(fract(0.5 + atan(ray.x, -ray.z) / (2.0 * PI) + Params.z),
                   acos(clamp(ray.y, -1.0, 1.0)) / PI);
    vec4 sky = textureLod(SkySampler, uv, 0.0);

    float fade = Params.y > 0.0 ? smoothstep(-0.04, Params.y, ray.y) : 1.0;
    float amount = sky.a * Params.x * fade;
    vec3 color = Params.w > 0.5 ? game.rgb + sky.rgb * amount : mix(game.rgb, sky.rgb, amount);
    fragColor = vec4(color, game.a);
}
