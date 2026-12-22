#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sample0Sampler;
uniform sampler2D Sample1Sampler;

layout(std140) uniform MotionBlurUniforms {
    vec4 BlendParams;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec4 currentFrame = texture(Sample0Sampler, texCoord);
    vec4 previousFrame = texture(Sample1Sampler, texCoord);
    float retention = clamp(BlendParams.x, 0.0, 0.95);
    fragColor = vec4(mix(currentFrame.rgb, previousFrame.rgb, retention), currentFrame.a);
}
