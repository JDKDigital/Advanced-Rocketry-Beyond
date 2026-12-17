#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:oit.glsl>

layout(location = 0) in vec4 bandColor;
layout(location = 1) in float bandHeight;

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

void main() {
    float d = abs(bandHeight * 2.0 - 1.0);
    float halo = 0.5 * (1.0 - smoothstep(0.0, 1.0, d));
    float crest = 0.45 * (1.0 - smoothstep(0.015, 0.19, d));
    vec3 tint = mix(bandColor.rgb, vec3(0.66, 0.9, 1.0), crest);
    vec4 color = vec4(tint, (halo + crest) * bandColor.a);
#ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
#else
#ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
#endif
    fragColor = color;
#endif
}
