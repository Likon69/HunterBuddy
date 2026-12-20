#version 330
#extension GL_ARB_separate_shader_objects : require

layout (location = 0) in vec4 pos;

layout (std140) uniform PostData {
    vec2 u_Size;
    float u_Time;
};

layout(location = 0) out vec2 v_TexCoord;
layout(location = 1) out vec2 v_OneTexel;

void main() {
    gl_Position = pos;

    v_TexCoord = (pos.xy + 1.0) / 2.0;
    v_OneTexel = 1.0 / u_Size;
}
