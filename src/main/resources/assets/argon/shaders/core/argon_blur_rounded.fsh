#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform ArgonEffect {
    vec4 ScreenSize;
    vec4 BoxRect;
    vec4 Params;
};

uniform sampler2D BlurTexture;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

float roundedBoxSdf(vec2 point, vec2 halfSize, float radius) {
    vec2 q = abs(point) - halfSize + vec2(radius);
    return length(max(q, vec2(0.0))) + min(max(q.x, q.y), 0.0) - radius;
}

void main() {
    vec2 uv = clamp(texCoord, vec2(0.0), vec2(1.0));
    vec3 blurred = texture(BlurTexture, uv).rgb;
    float dimAlpha = clamp(Params.z, 0.0, 1.0);
    vec3 dimmed = mix(blurred, vec3(0.0), dimAlpha);

    if (Params.w < 0.5) {
        fragColor = vec4(dimmed, clamp(Params.y, 0.0, 1.0));
        return;
    }

    vec2 pixelPos = vec2(texCoord.x, 1.0 - texCoord.y) * ScreenSize.xy;
    vec2 center = BoxRect.xy + BoxRect.zw * 0.5;
    vec2 halfSize = max(BoxRect.zw * 0.5, vec2(0.5));
    float radius = min(max(Params.x, 0.0), min(halfSize.x, halfSize.y));
    float dist = roundedBoxSdf(pixelPos - center, halfSize, radius);
    float mask = 1.0 - smoothstep(-1.0, 1.0, dist);
    fragColor = vec4(blurred, mask * clamp(Params.y, 0.0, 1.0));
}
