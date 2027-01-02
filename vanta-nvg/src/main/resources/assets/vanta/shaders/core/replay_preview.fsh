#version 330

uniform sampler2D InSampler;

in vec2 texCoord;
out vec4 fragColor;

// The world leaves parts of the sky transparent; as a picture it has to be solid.
void main() {
    fragColor = vec4(texture(InSampler, texCoord).rgb, 1.0);
}
