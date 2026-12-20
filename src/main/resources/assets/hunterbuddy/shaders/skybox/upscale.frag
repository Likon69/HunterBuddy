#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D SkyTexture;

layout(location = 0) in vec2 v_Ndc;

layout(location = 0) out vec4 fragColor;

void main() {
    fragColor = texture(SkyTexture, v_Ndc * 0.5 + 0.5);
}
