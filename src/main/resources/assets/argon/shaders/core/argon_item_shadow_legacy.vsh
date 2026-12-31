#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec2 Corner;
in vec4 Bounds;
in vec4 Shadow;
in vec4 Parameters;

layout(std140) uniform ArgonItemDraw {
    vec4 ArgonItemCamera;
    vec4 ArgonItemParams;
    vec4 ArgonItemCenter;
    vec4 ArgonItemHalfSize;
};

out vec2 texCoord0;
out float shadowAlpha;
out float sphericalVertexDistance;
out float cylindricalVertexDistance;

void main() {
    float x = Corner.x == 0.0 ? Bounds.x : Bounds.w;
    float z = Corner.y == 0.0 ? Bounds.z : Shadow.x;
    vec3 rel = vec3(x, Bounds.y, z) - ArgonItemCamera.xyz;
    sphericalVertexDistance = fog_spherical_distance(rel);
    cylindricalVertexDistance = fog_cylindrical_distance(rel);
    vec4 pos = ModelViewMat * vec4(rel, 1.0);
    pos.xyz *= 0.99975586;
    gl_Position = ProjMat * pos;
    texCoord0 = (Shadow.yz - vec2(x, z)) / (2.0 * Parameters.x) + 0.5;
    vec3 itemPos = vec3(Shadow.y, Parameters.z, Shadow.z) - ArgonItemCamera.xyz;
    float distSq = dot(itemPos, itemPos);
    float weight = (1.0 - distSq / 256.0) * 0.75;
    shadowAlpha = floor(clamp((weight - Parameters.y * 0.5) * 0.5 * Shadow.w, 0.0, 1.0) * 255.0) / 255.0;
    if (distSq >= 256.0 || shadowAlpha <= 0.0) {
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
    }
}
