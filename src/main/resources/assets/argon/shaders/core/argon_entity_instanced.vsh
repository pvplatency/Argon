#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:light.glsl>
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec3 Normal;
layout(location = 2) in vec2 UV0;
layout(location = 3) in float BoneIndex;

uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

layout(std140) uniform ArgonEntityData {
    ivec4 ChunkInfo;
    vec4 Data[4095];
};

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
#ifdef PER_FACE_LIGHTING
layout(location = 2) out vec4 vertexPerFaceColorBack;
layout(location = 3) out vec4 vertexPerFaceColorFront;
#else
layout(location = 2) out vec4 vertexColor;
#endif
layout(location = 4) out vec4 lightMapColor;
layout(location = 5) out vec4 overlayColor;
layout(location = 6) out vec2 texCoord0;

ivec2 unpack10x2(float encoded) {
    int v = int(encoded);
    return ivec2(v & 0x3FF, (v >> 10) & 0x3FF);
}

vec4 unpackTint(float rgbEncoded, float aEncoded) {
    int rgb = int(rgbEncoded);
    float r = float((rgb >> 16) & 0xFF) * (1.0 / 255.0);
    float g = float((rgb >> 8) & 0xFF) * (1.0 / 255.0);
    float b = float(rgb & 0xFF) * (1.0 / 255.0);
    float a = aEncoded * (1.0 / 255.0);
    return vec4(r, g, b, a);
}

void main() {
    int instBase = gl_InstanceIndex * ChunkInfo.y;
    vec4 meta = Data[instBase];

    int boneBase = instBase + 1 + int(BoneIndex + 0.5) * 3;
    vec4 r0 = Data[boneBase];
    vec4 r1 = Data[boneBase + 1];
    vec4 r2 = Data[boneBase + 2];

    vec3 viewPos = vec3(
        dot(r0.xyz, Position) + r0.w,
        dot(r1.xyz, Position) + r1.w,
        dot(r2.xyz, Position) + r2.w
    );

    vec3 c0 = cross(r1.xyz, r2.xyz);
    vec3 c1 = cross(r2.xyz, r0.xyz);
    vec3 c2 = cross(r0.xyz, r1.xyz);
    float det = dot(r0.xyz, c0);
    vec3 n = vec3(dot(c0, Normal), dot(c1, Normal), dot(c2, Normal));
    if (det < 0.0) {
        n = -n;
    }
    float lenSq = dot(n, n);
    vec3 worldNormal = lenSq > 1e-10 ? n * inversesqrt(lenSq) : vec3(0.0, 1.0, 0.0);

    gl_Position = ProjMat * ModelViewMat * vec4(viewPos, 1.0);

    sphericalVertexDistance = fog_spherical_distance(viewPos);
    cylindricalVertexDistance = fog_cylindrical_distance(viewPos);

    vec4 tint = unpackTint(meta.x, meta.y);
#ifdef PER_FACE_LIGHTING
    vec2 light = minecraft_compute_light(Light0_Direction, Light1_Direction, worldNormal);
    vertexPerFaceColorBack = minecraft_mix_light_separate(-light, tint);
    vertexPerFaceColorFront = minecraft_mix_light_separate(light, tint);
#else
    vertexColor = minecraft_mix_light(Light0_Direction, Light1_Direction, worldNormal, tint);
#endif

    lightMapColor = sample_lightmap(Sampler2, unpack10x2(meta.z));
    overlayColor = texelFetch(Sampler1, unpack10x2(meta.w), 0);
    texCoord0 = UV0;
}
