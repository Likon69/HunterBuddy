#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 Position;
layout(location = 0) out vec2 v_TexCoord;

void main() {
    gl_Position = vec4(Position, 0.0, 1.0);
    v_TexCoord = (Position + 1.0) * 0.5;
}
