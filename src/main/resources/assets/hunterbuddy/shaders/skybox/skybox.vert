#version 330
#extension GL_ARB_separate_shader_objects : require

layout (location = 0) in vec4 pos;

layout(location = 0) out vec2 v_Ndc;

void main() {
    gl_Position = pos;
    v_Ndc = pos.xy;
}
