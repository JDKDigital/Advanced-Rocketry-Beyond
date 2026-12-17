#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

layout(std140) uniform PlanetLighting {
    vec4 LightData;
    vec4 MoonData;
};

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

layout(location = 0) in vec4 vertexColor;
layout(location = 1) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec3 LightDirection = LightData.xyz;
    float DiscScale = LightData.w;
    vec2 ObserverMoon = MoonData.xy;
    float Atmosphere = MoonData.z;
    float surface = texture(Sampler0, texCoord).a;
    if (surface == 0.0) discard;

    vec2 xy = (2.0 * texCoord - 1.0) / DiscScale;
    vec3 normal = normalize(vec3(xy, sqrt(max(0.0, 1.0 - dot(xy, xy)))));
    float daylight = smoothstep(-0.05, 0.28, dot(normal, LightDirection));

    // From a moon, project its silhouette along the sunlight onto the parent's visible hemisphere.
    vec3 toMoon = vec3(0.0, 0.0, ObserverMoon.x) - normal;
    float alongRay = dot(toMoon, LightDirection);
    if (ObserverMoon.y > 0.0 && alongRay > 0.0) {
        float separation = length(toMoon - alongRay * LightDirection);
        daylight *= smoothstep(0.75 * ObserverMoon.y, 1.25 * ObserverMoon.y, separation);
    }

    vec4 haze = texture(Sampler1, texCoord);
    float hazeAlpha = Atmosphere * haze.a;
    // Composite the atmosphere followed by the night shadow in one silhouette-masked draw.
    float opacity = 1.0 - daylight * (1.0 - hazeAlpha);
    if (opacity <= 0.0) discard;
    vec3 color = haze.rgb * ColorModulator.rgb * (daylight * hazeAlpha / opacity);
    fragColor = vec4(color, surface * ColorModulator.a * opacity);
}
