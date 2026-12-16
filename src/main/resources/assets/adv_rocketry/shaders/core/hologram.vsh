#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in vec3 Normal;

out vec4 vertexColor;
out vec2 texCoord;
out vec3 viewNormal;
out vec3 viewPosition;
out float motion;

void main() {
    vec4 view = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * view;
    vertexColor = Color;
    texCoord = UV0;
    viewPosition = view.xyz;
    viewNormal = mat3(ModelViewMat) * Normal;
    motion = float(UV1.x) / 256.0;
}
