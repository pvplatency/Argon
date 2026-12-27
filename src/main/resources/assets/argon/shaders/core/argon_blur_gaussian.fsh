#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform ArgonBlur {
    vec4 TexelDirection;
    vec4 TapMeta;
    vec4 PairOffsets[3];
    vec4 PairWeights[3];
};

uniform sampler2D BlurSource;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    int pairCount = int(TapMeta.y + 0.5);
    vec2 stepDir = TexelDirection.zw * TexelDirection.xy;

    vec4 color = texture(BlurSource, texCoord) * TapMeta.x;
    float weightSum = TapMeta.x;

    for (int i = 0; i < 12; i++) {
        if (i >= pairCount) {
            break;
        }
        int vecIdx = i >> 2;
        int compIdx = i & 3;
        float offsetPx = PairOffsets[vecIdx][compIdx];
        float weight = PairWeights[vecIdx][compIdx];
        vec2 offset = stepDir * offsetPx;
        color += texture(BlurSource, clamp(texCoord + offset, vec2(0.0), vec2(1.0))) * weight;
        color += texture(BlurSource, clamp(texCoord - offset, vec2(0.0), vec2(1.0))) * weight;
        weightSum += weight * 2.0;
    }

    if (TapMeta.w > 0.0) {
        vec2 tailOffset = stepDir * TapMeta.z;
        color += texture(BlurSource, clamp(texCoord + tailOffset, vec2(0.0), vec2(1.0))) * TapMeta.w;
        color += texture(BlurSource, clamp(texCoord - tailOffset, vec2(0.0), vec2(1.0))) * TapMeta.w;
        weightSum += TapMeta.w * 2.0;
    }

    fragColor = color / max(weightSum, 0.000001);
}
