#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

layout(std140) uniform TerrainData {
    vec4 OffsetRadius;
    vec4 Sun;
    vec4 LightHaze;
    vec4 HazeColorStart;
    vec4 DepthData;
};

in vec3 Position;
in vec4 Color;

out vec4 vertexColor;
out vec3 toPoint;
out vec3 normal;

void main() {
    float Radius = OffsetRadius.w;
    vec3 point = Position + OffsetRadius.xyz;
    float along = length(point.xz);
    vec2 direction = along > 0.0 ? point.xz / along : vec2(0.0);
    float angle = along / Radius;
    float dip = sin(angle * 0.5);
    normal = vec3(direction.x * sin(angle), 1.0 - 2.0 * dip * dip, direction.y * sin(angle));
    point = vec3(normal.x * Radius, point.y - 2.0 * Radius * dip * dip, normal.z * Radius);
    gl_Position = ProjMat * ModelViewMat * vec4(point, 1.0);
    gl_Position.z = gl_Position.w * DepthData.x + DepthData.y;
    vertexColor = Color;
    toPoint = point;
}
