#version 330

#ifdef NO_LAYOUT
flat in int shapeIndex;
out vec4 fragColor;
#else
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) flat in int shapeIndex;
layout(location = 0) out vec4 fragColor;
#endif

#include <skyhanni:shape_data.glsl>

const float tau = 6.2831853;

void main() {
    vec4 roundedParams0 = ShapeData[shapeIndex];
    vec4 roundedParams1 = ShapeData[shapeIndex + 1];
    vec4 segmentParams = ShapeData[shapeIndex + 2];

    float smoothness = roundedParams0.y;
    vec2 halfSize = roundedParams0.zw;
    vec2 centerPos = roundedParams1.xy;

    float startAngle = segmentParams.x;
    int colorCount = int(segmentParams.y);

    float radius = min(halfSize.x, halfSize.y);

    vec2 adjusted = gl_FragCoord.xy - centerPos;

    float smoothed = 1.0 - smoothstep(
        pow(radius - smoothness, 2.0),
        pow(radius, 2.0),
        dot(adjusted, adjusted)
    );

    if (smoothed <= 0.0) discard;

    float angle = atan(adjusted.y, adjusted.x);
    angle = mod(angle + tau, tau);

    float angleOffset = mod(angle - startAngle + tau, tau);

    float segmentSize = tau / float(colorCount);

    int colorIndex = int(floor(angleOffset / segmentSize));
    colorIndex = clamp(colorIndex, 0, colorCount - 1);

    vec4 color = ShapeData[shapeIndex + 3 + colorIndex];

    fragColor = vec4(color.rgb, color.a * smoothed);
}
