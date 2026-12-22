#version 330

// Vanta vector renderer vertex stage: Position is in framebuffer pixels (origin top-left).
layout(std140) uniform VgParams {
    vec4 U[10];
};

in vec3 Position;
in vec2 UV0;

out vec2 vPix;
out vec2 vUV;

void main() {
    vec2 size = U[0].xy;
    gl_Position = vec4(Position.x / size.x * 2.0 - 1.0, 1.0 - Position.y / size.y * 2.0, 0.0, 1.0);
    vPix = Position.xy;
    vUV = UV0;
}
