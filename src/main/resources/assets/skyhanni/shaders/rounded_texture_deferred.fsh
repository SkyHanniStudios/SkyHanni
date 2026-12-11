#version 330

#ifdef NO_LAYOUT
in vec2 texCoord;
flat in int shapeIndex;

out vec4 outColor;
#else
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 texCoord;
layout(location = 1) flat in int shapeIndex;

layout(location = 0) out vec4 outColor;
#endif

#include <skyhanni:shape_data.glsl>

uniform sampler2D Sampler0;

float roundedRectSDF(vec2 center, vec2 halfSize, float radius) {
    return length(max(abs(center) - halfSize + radius, 0.0)) - radius;
}

void main() {
    vec4 roundedParams0 = shapeData(shapeIndex);
    vec4 roundedParams1 = shapeData(shapeIndex + 1);
    float radius = roundedParams0.x;
    float smoothness = roundedParams0.y;
    vec2 halfSize = roundedParams0.zw;
    vec2 centerPos = roundedParams1.xy;
    float alpha = roundedParams1.z;

    float distance = roundedRectSDF(gl_FragCoord.xy - centerPos, halfSize, radius);
    float smoothed = 1.0 - smoothstep(0.0, smoothness, distance);
    outColor = texture(Sampler0, texCoord) * vec4(1.0, 1.0, 1.0, smoothed * alpha);
}
