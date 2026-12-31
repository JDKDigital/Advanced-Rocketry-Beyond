#version 330

#moj_import <minecraft:dynamictransforms.glsl>

layout(std140) uniform TerrainData {
    vec4 OffsetRadius;
    vec4 Sun;
    vec4 LightHaze;
    vec4 HazeColorStart;
    vec4 DepthData;
};

in vec4 vertexColor;
in vec3 toPoint;
in vec3 normal;

out vec4 fragColor;

void main() {
    float haze = 1.0 - exp(-max(0.0, length(toPoint) - HazeColorStart.w) * LightHaze.w);
    float day = smoothstep(-0.05, 0.28, dot(normalize(normal), Sun.xyz));
    vec3 light = mix(LightHaze.rgb, vec3(day), Sun.w);
    fragColor = vec4(mix(vertexColor.rgb * light, HazeColorStart.rgb, haze), ColorModulator.a);
}
