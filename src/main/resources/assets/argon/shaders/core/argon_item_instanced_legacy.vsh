#version 330

#moj_import <minecraft:light.glsl>
#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#moj_import <minecraft:sample_lightmap.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;
#ifdef GENERIC
in mat4 Instance;
in vec4 Animation;
in vec2 Data;
in mat3 InstanceNormal;
in vec3 CopyOffset;
#else
in vec3 Translation;
in uvec2 Light;
in vec2 Animation;
in vec4 Copy;
#endif

uniform sampler2D Sampler2;

layout(std140) uniform ArgonItemDraw {
    vec4 ArgonItemCamera;
    vec4 ArgonItemParams;
    vec4 ArgonItemCenter;
    vec4 ArgonItemHalfSize;
};

out float sphericalVertexDistance;
out float cylindricalVertexDistance;
out vec4 vertexColor;
out vec4 lightMapColor;
out vec2 texCoord0;
#ifdef GLINT
out vec2 texCoordGlint;
#endif

#ifdef TUMBLE
vec4 qMul(vec4 a, vec4 b) {
    return vec4(a.w * b.xyz + b.w * a.xyz + cross(a.xyz, b.xyz), a.w * b.w - dot(a.xyz, b.xyz));
}

vec3 qRot(vec4 q, vec3 p) {
    return p + 2.0 * cross(q.xyz, cross(q.xyz, p) + q.w * p);
}

vec4 dropQuat(float phase, float roll, float rate) {
    vec4 yaw = vec4(0.0, sin(phase * 0.5), 0.0, cos(phase * 0.5));
    vec4 resting = ArgonItemParams.z != 0.0 ? qMul(yaw, vec4(0.70710678118, 0.0, 0.0, 0.70710678118)) : yaw;
    float angle = roll + rate * fract(ArgonItemCamera.w);
    return normalize(qMul(resting, vec4(0.0, sin(angle * 0.5), 0.0, cos(angle * 0.5))));
}

vec3 dropOffset(vec4 q, vec3 copy) {
    vec3 right = qRot(q, vec3(1.0, 0.0, 0.0));
    vec3 up = qRot(q, vec3(0.0, 1.0, 0.0));
    vec3 forward = qRot(q, vec3(0.0, 0.0, 1.0));
    float h = dot(abs(vec3(right.y, up.y, forward.y)), ArgonItemHalfSize.xyz);
    bool pile = copy.z < 0.0;
    vec3 spread = qRot(q, vec3(copy.xy, pile ? copy.z + 1.0 : 0.0));
    spread.y = h + (pile ? abs(spread.y) : copy.z * (h * 2.0 + 0.002)) + 0.002;
    return spread - qRot(q, ArgonItemCenter.xyz);
}
#else
mat3 spinY(float angle) {
    float s = sin(angle);
    float c = cos(angle);
    return mat3(c, 0.0, -s, 0.0, 1.0, 0.0, s, 0.0, c);
}
#endif

void main() {
    float clock = ArgonItemCamera.w;
#ifdef GENERIC
    vec3 pos = Position + CopyOffset;
    vec3 nrm = Normal;
    if (Animation.z == 1.0) {
        float age = clock + Animation.x;
        mat3 rot = spinY(age * 0.05 + Animation.y);
        pos = rot * pos;
        nrm = rot * nrm;
        pos.y += 0.25 * ArgonItemParams.x;
        if (Animation.w != 0.0) {
            pos.y += sin(age * 0.1 + Animation.y) * 0.1 + 0.1;
        }
    }
    pos = (Instance * vec4(pos, 1.0)).xyz - ArgonItemCamera.xyz;
    nrm = normalize(InstanceNormal * nrm);
    ivec2 light = max(UV2, ivec2(Data));
#elif defined(TUMBLE)
    vec4 q = dropQuat(Animation.y, Animation.x, Copy.w);
    vec3 pos = qRot(q, Position) + Translation + dropOffset(q, Copy.xyz) - ArgonItemCamera.xyz;
    vec3 nrm = normalize(qRot(q, Normal));
    ivec2 light = max(UV2, ivec2(Light));
#else
    float age = clock + Animation.x;
    mat3 rot = spinY(age * 0.05 + Animation.y);
    vec3 pos = rot * (Position + Copy.xyz) + Translation - ArgonItemCamera.xyz;
    pos.y += 0.25 * ArgonItemParams.x;
    if (Copy.w != 0.0) {
        pos.y += sin(age * 0.1 + Animation.y) * 0.1 + 0.1;
    }
    vec3 nrm = normalize(rot * Normal);
    ivec2 light = max(UV2, ivec2(Light));
#endif
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
    sphericalVertexDistance = fog_spherical_distance(pos);
    cylindricalVertexDistance = fog_cylindrical_distance(pos);
    vertexColor = UV1.x == 0 ? Color : minecraft_mix_light(Light0_Direction, Light1_Direction, nrm, Color);
    lightMapColor = UV1.y == 0 ? vec4(1.0) : sample_lightmap(Sampler2, light);
    texCoord0 = UV0;
#ifdef GLINT
    texCoordGlint = (TextureMat * vec4(UV0, 0.0, 1.0)).xy;
#endif
}
