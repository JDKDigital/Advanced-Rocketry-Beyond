#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(std140) uniform StarData {
    vec4 StarParams;
};

layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
layout(location = 2) in vec4 Color;

layout(location = 0) out vec2 uv;
layout(location = 1) out vec4 tint;
layout(location = 2) out float phase;

void main() {
    float Time = StarParams.x;
    float Distortion = StarParams.z;
    phase = dot(Color.rgb, vec3(91.7, 173.3, 57.1)) + Color.a * 819.0;
    vec4 p = ModelViewMat * vec4(Position, 1.0);
    p.xy += Distortion * .012 * vec2(sin(Time*2.7+phase), cos(Time*3.1+phase));
    gl_Position = ProjMat * p;
    uv = UV0;
    tint = Color;
}
