#ifndef ARGON_ITEM_DRAW_GLSL
#define ARGON_ITEM_DRAW_GLSL

layout(std140) uniform ArgonItemDraw {
    vec4 ArgonItemCamera;
    vec4 ArgonItemParams;
    vec4 ArgonItemCenter;
    vec4 ArgonItemHalfSize;
};

#endif
