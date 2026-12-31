#version 330

uniform sampler2D PictureSampler;

layout(std140) uniform ArrivalData {
    vec4 Cover;
};

in vec2 texCoord;
out vec4 fragColor;

void main() {
    fragColor = vec4(texture(PictureSampler, texCoord).rgb, Cover.x);
}
